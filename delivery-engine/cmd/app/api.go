package main

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"log"
	"net/http"
	"os"
	"os/signal"
	"sync"
	"syscall"
	"time"

	"github.com/redis/go-redis/v9"

	"github.com/tyler-katsha/pulse-relay/internals/broker"
	"github.com/tyler-katsha/pulse-relay/internals/config"
	"github.com/tyler-katsha/pulse-relay/internals/gateway"
	"github.com/tyler-katsha/pulse-relay/internals/repository"
	"github.com/tyler-katsha/pulse-relay/internals/worker"
	"github.com/tyler-katsha/pulse-relay/internals/ws"
)

type Application struct {
	cfg       *config.Config
	db        *sql.DB
	rdb       *redis.Client
	rmq       *broker.RabbitMQ
	publisher *broker.Publisher
	consumer  *broker.Consumer
	hub       *ws.Hub
	pool      *worker.Pool
	server    *http.Server
}

func NewApplication(ctx context.Context, cfg *config.Config) (*Application, error) {

	db, err := repository.NewPostgresPool(ctx, cfg.PostgresDSN)
	if err != nil {
		return nil, fmt.Errorf("connect postgres: %w", err)
	}
	log.Println("connected to PostgreSQL")

	// 2. Redis (supports Upstash rediss:// TLS URLs and standard redis:// URLs)
	redisOpts, err := redis.ParseURL(cfg.RedisURL)
	if err != nil {
		_ = db.Close()
		return nil, fmt.Errorf("parse REDIS_URL: %w", err)
	}
	rdb := redis.NewClient(redisOpts)
	if err := rdb.Ping(ctx).Err(); err != nil {
		_ = rdb.Close()
		_ = db.Close()
		return nil, fmt.Errorf("connect redis: %w", err)
	}
	log.Println("connected to Redis")

	// 3. RabbitMQ & Topology
	rmq, err := broker.NewRabbitMQ(cfg.RabbitMQURL)
	if err != nil {
		_ = rdb.Close()
		_ = db.Close()
		return nil, fmt.Errorf("connect rabbitmq: %w", err)
	}
	if err := rmq.DeclareTopology(); err != nil {
		_ = rmq.Close()
		_ = rdb.Close()
		_ = db.Close()
		return nil, fmt.Errorf("declare rabbitmq topology: %w", err)
	}
	log.Println("connected to RabbitMQ and verified topology")

	publisher, err := broker.NewPublisher(rmq)
	if err != nil {
		_ = rmq.Close()
		_ = rdb.Close()
		_ = db.Close()
		return nil, fmt.Errorf("create rabbitmq publisher: %w", err)
	}

	consumer := broker.NewConsumer(rmq)

	// 4. Repositories, Auth, WebSockets, and Handlers
	endpointRepo := repository.NewEndpointRepository(db)
	eventRepo := repository.NewEventRepository(db)

	jwtValidator, err := gateway.NewJwtValidator(cfg.JWTSecretKey)
	if err != nil {
		_ = publisher.Close()
		_ = rmq.Close()
		_ = rdb.Close()
		_ = db.Close()
		return nil, fmt.Errorf("init jwt validator: %w", err)
	}

	hub := ws.NewHub()
	wsHandler := ws.NewHandler(hub, jwtValidator.ValidateToken, cfg.WSOriginPatterns())
	idempotency := gateway.NewIdempotencyMiddleware(rdb)
	eventHandler := gateway.NewEventHandler(eventRepo, publisher)
	chaosHandler := gateway.NewChaosHandler(eventRepo, publisher)



	pool := worker.NewPool(
		worker.PoolConfig{
			WorkerCount: cfg.WorkerCount,
			MaxRetries:  cfg.MaxRetries,
			HTTPTimeout: cfg.HTTPTimeout,
			BaseBackoff: cfg.BaseBackoff,
			MaxBackoff:  cfg.MaxBackoff,
		},
		endpointRepo,
		eventRepo,
		publisher,
		hub,
	)

	app := &Application{
		cfg:       cfg,
		db:        db,
		rdb:       rdb,
		rmq:       rmq,
		publisher: publisher,
		consumer:  consumer,
		hub:       hub,
		pool:      pool,
	}

	router := gateway.NewRouter(gateway.RouterDeps{
    	JwtValidator:   jwtValidator,
    	Idempotency:    idempotency,
    	WsHandler:      wsHandler,
    	IngestEvent:    eventHandler.HandleIngestEvent,
    	ChaosSink:      chaosHandler.HandleChaosSink,
    	ChaosConfig:    chaosHandler.HandleChaosConfig,
    	ChaosBurst:     chaosHandler.HandleChaosBurst,
    	AllowedOrigins: cfg.AllowedOrigins,
    	HealthCheck:    app.healthCheck,
    })

	app.server = &http.Server{
		Addr:              ":" + cfg.Port,
		Handler:           router,
		ReadHeaderTimeout: 10 * time.Second,
	}

	return app, nil
}

func (a *Application) Run() error {
	workerCtx, workerCancel := context.WithCancel(context.Background())
	defer workerCancel()

	deliveries, err := a.consumer.StartDeliveryConsumer(workerCtx, a.cfg.WorkerCount)
	if err != nil {
		return fmt.Errorf("start delivery consumer: %w", err)
	}

	if err := a.consumer.StartIncidentConsumer(workerCtx, a.hub); err != nil {
		return fmt.Errorf("start incident consumer: %w", err)
	}

	var workerWG sync.WaitGroup
	workerWG.Add(1)
	go func() {
		defer workerWG.Done()
		a.pool.Start(workerCtx, deliveries)
	}()

	serverErrCh := make(chan error, 1)
	go func() {
		log.Printf("PulseRelay Delivery Engine listening on :%s", a.cfg.Port)
		if err := a.server.ListenAndServe(); err != nil && !errors.Is(err, http.ErrServerClosed) {
			serverErrCh <- err
		}
	}()

	sigCh := make(chan os.Signal, 1)
	signal.Notify(sigCh, syscall.SIGINT, syscall.SIGTERM)
	defer signal.Stop(sigCh)

	select {
	case sig := <-sigCh:
		log.Printf("received signal %s, initiating graceful shutdown...", sig)
	case err := <-serverErrCh:
		workerCancel()
		workerWG.Wait()
		return fmt.Errorf("http server error: %w", err)
	}

	shutdownCtx, shutdownCancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer shutdownCancel()

	if err := a.server.Shutdown(shutdownCtx); err != nil {
		log.Printf("http server shutdown error: %v", err)
	}

	workerCancel()
	workerWG.Wait()

	log.Println("PulseRelay Delivery Engine stopped cleanly")
	return nil
}

func (a *Application) Close() {
	if a.publisher != nil {
		_ = a.publisher.Close()
	}
	if a.rmq != nil {
		_ = a.rmq.Close()
	}
	if a.rdb != nil {
		_ = a.rdb.Close()
	}
	if a.db != nil {
		_ = a.db.Close()
	}
}

func (a *Application) healthCheck(ctx context.Context) error {
	if err := a.db.PingContext(ctx); err != nil {
		return fmt.Errorf("postgres: %w", err)
	}
	if err := a.rdb.Ping(ctx).Err(); err != nil {
		return fmt.Errorf("redis: %w", err)
	}
	if err := a.rmq.HealthCheck(); err != nil {
		return fmt.Errorf("rabbitmq: %w", err)
	}
	return nil
}