package worker

import (
	"bytes"
	"context"
	"encoding/json"
	"io"
	"log"
	"math/rand/v2"
	"net/http"
	"strconv"
	"sync"
	"time"

	amqp "github.com/rabbitmq/amqp091-go"

	"github.com/tyler-katsha/pulse-relay/internals/model"
)

const (
	defaultWorkerCount = 10
	defaultMaxRetries  = 5
	defaultHTTPTimeout = 10 * time.Second
	defaultBaseBackoff = 2 * time.Second
	defaultMaxBackoff  = 60 * time.Second
	maxResponseRead    = 4096
)

type DeliveryJob struct {
	EventID      string          `json:"event_id"`
	TenantID     string          `json:"tenant_id"`
	EndpointID   string          `json:"endpoint_id"`
	EventType    string          `json:"event_type"`
	Payload      json.RawMessage `json:"payload"`
	AttemptCount int             `json:"attempt_count"`
}

type EndpointTarget struct {
	TargetURL     string
	SigningSecret string
	Active        bool
}

type TelemetryEvent struct {
	EventID    string    `json:"event_id"`
	TenantID   string    `json:"tenant_id"`
	EndpointID string    `json:"endpoint_id"`
	StatusCode int       `json:"status_code"`
	LatencyMs  int64     `json:"latency_ms"`
	Success    bool      `json:"success"`
	Attempt    int       `json:"attempt"`
	Timestamp  time.Time `json:"timestamp"`
}

type EndpointStore interface {
	GetActiveByPublicID(ctx context.Context, publicID, tenantID string) (*EndpointTarget, error)
}

type EventStore interface {
	UpdateDeliveryResult(ctx context.Context, eventID, status string, attemptCount, httpStatus int) error
}

type BrokerPublisher interface {
	PublishRetry(ctx context.Context, job DeliveryJob, delayMs int64) error
	PublishTelemetry(ctx context.Context, metric TelemetryEvent) error
}

type TenantBroadcaster interface {
	BroadcastToTenant(tenantID string, message any) error
}

type PoolConfig struct {
	WorkerCount int
	MaxRetries  int
	HTTPTimeout time.Duration
	BaseBackoff time.Duration
	MaxBackoff  time.Duration
}

type Pool struct {
	workerCount int
	maxRetries  int
	baseBackoff time.Duration
	maxBackoff  time.Duration

	httpClient *http.Client
	endpoints  EndpointStore
	events     EventStore
	publisher  BrokerPublisher
	hub        TenantBroadcaster
}

func NewPool(cfg PoolConfig, endpoints EndpointStore, events EventStore, publisher BrokerPublisher, hub TenantBroadcaster) *Pool {
	if cfg.WorkerCount <= 0 {
		cfg.WorkerCount = defaultWorkerCount
	}
	if cfg.MaxRetries <= 0 {
		cfg.MaxRetries = defaultMaxRetries
	}
	if cfg.HTTPTimeout <= 0 {
		cfg.HTTPTimeout = defaultHTTPTimeout
	}
	if cfg.BaseBackoff <= 0 {
		cfg.BaseBackoff = defaultBaseBackoff
	}
	if cfg.MaxBackoff <= 0 {
		cfg.MaxBackoff = defaultMaxBackoff
	}

	transport := &http.Transport{
		MaxIdleConns:        100,
		MaxIdleConnsPerHost: 20,
		IdleConnTimeout:     90 * time.Second,
	}

	return &Pool{
		workerCount: cfg.WorkerCount,
		maxRetries:  cfg.MaxRetries,
		baseBackoff: cfg.BaseBackoff,
		maxBackoff:  cfg.MaxBackoff,
		httpClient: &http.Client{
			Timeout:   cfg.HTTPTimeout,
			Transport: transport,
		},
		endpoints: endpoints,
		events:    events,
		publisher: publisher,
		hub:       hub,
	}
}

func (p *Pool) Start(ctx context.Context, deliveries <-chan amqp.Delivery) {
	var wg sync.WaitGroup
	wg.Add(p.workerCount)

	for i := range p.workerCount {
		go func(workerID int) {
			defer wg.Done()
			log.Printf("worker-%d: started", workerID)

			for {
				select {
				case <-ctx.Done():
					log.Printf("worker-%d: shutting down", workerID)
					return
				case d, ok := <-deliveries:
					if !ok {
						log.Printf("worker-%d: delivery channel closed", workerID)
						return
					}
					p.processMessage(ctx, d)
				}
			}
		}(i + 1)
	}

	wg.Wait()
}

func (p *Pool) processMessage(ctx context.Context, d amqp.Delivery) {
	var job DeliveryJob
	if err := json.Unmarshal(d.Body, &job); err != nil {
		log.Printf("worker: malformed delivery message, routing to DLQ: %v", err)
		_ = d.Nack(false, false)
		return
	}

	endpoint, err := p.endpoints.GetActiveByPublicID(ctx, job.EndpointID, job.TenantID)
	if err != nil || endpoint == nil || !endpoint.Active {
		log.Printf("worker: endpoint %s unavailable/inactive for event %s: %v", job.EndpointID, job.EventID, err)
		errMsg := "endpoint unavailable or inactive"
		if err != nil {
			errMsg = err.Error()
		}
		_ = p.events.UpdateDeliveryResult(ctx, job.EventID, "FAILED", job.AttemptCount, 0)
		p.broadcastStatus(job, "FAILED", job.AttemptCount, 0, 0, errMsg)
		_ = d.Nack(false, false)
		return
	}

	attempt := job.AttemptCount + 1
	timestamp := strconv.FormatInt(time.Now().Unix(), 10)
	signature := SignPayload(endpoint.SigningSecret, timestamp, job.Payload)

	req, err := http.NewRequestWithContext(ctx, http.MethodPost, endpoint.TargetURL, bytes.NewReader(job.Payload))
	if err != nil {
		log.Printf("worker: invalid target URL %q for event %s: %v", endpoint.TargetURL, job.EventID, err)
		_ = p.events.UpdateDeliveryResult(ctx, job.EventID, "FAILED", attempt, 0)
		p.broadcastStatus(job, "FAILED", attempt, 0, 0, err.Error())
		_ = d.Nack(false, false)
		return
	}

	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("User-Agent", "PulseRelay-DeliveryEngine/1.0")
	req.Header.Set("X-PulseRelay-Event-ID", job.EventID)
	req.Header.Set("X-PulseRelay-Event-Type", job.EventType)
	req.Header.Set("X-PulseRelay-Timestamp", timestamp)
	req.Header.Set("X-PulseRelay-Signature", signature)

	start := time.Now()
	resp, reqErr := p.httpClient.Do(req)
	latencyMs := time.Since(start).Milliseconds()

	statusCode := 0
	if resp != nil {
		statusCode = resp.StatusCode
		_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, maxResponseRead))
		_ = resp.Body.Close()
	}

	errMsg := ""
	if reqErr != nil {
		errMsg = reqErr.Error()
	}

	success := reqErr == nil && statusCode >= 200 && statusCode < 300
	p.emitTelemetry(ctx, job, statusCode, latencyMs, success, attempt)

	if success {
		if err := p.events.UpdateDeliveryResult(ctx, job.EventID, "DELIVERED", attempt, statusCode); err != nil {
			log.Printf("worker: failed to mark event %s DELIVERED: %v", job.EventID, err)
		}
		p.broadcastStatus(job, "DELIVERED", attempt, statusCode, latencyMs, "")
		_ = d.Ack(false)
		return
	}

	if reqErr == nil && statusCode >= 400 && statusCode < 500 && statusCode != http.StatusRequestTimeout && statusCode != http.StatusTooManyRequests {
		_ = p.events.UpdateDeliveryResult(ctx, job.EventID, "FAILED", attempt, statusCode)
		p.broadcastStatus(job, "FAILED", attempt, statusCode, latencyMs, "")
		_ = d.Nack(false, false) // Routes to DLQ
		return
	}

	if attempt < p.maxRetries {
		delay := p.calculateBackoff(attempt)
		job.AttemptCount = attempt

		if err := p.publisher.PublishRetry(ctx, job, delay.Milliseconds()); err != nil {
			log.Printf("worker: failed to publish retry for event %s, requeuing: %v", job.EventID, err)
			_ = d.Nack(false, true) // Requeue so the event is not lost
			return
		}

		_ = p.events.UpdateDeliveryResult(ctx, job.EventID, "RETRYING", attempt, statusCode)
		p.broadcastStatus(job, "RETRYING", attempt, statusCode, latencyMs, errMsg)
		_ = d.Ack(false) // Original message safely handed off to retry queue
		return
	}

	_ = p.events.UpdateDeliveryResult(ctx, job.EventID, "FAILED", attempt, statusCode)
	p.broadcastStatus(job, "FAILED", attempt, statusCode, latencyMs, errMsg)
	_ = d.Nack(false, false)
}

func (p *Pool) calculateBackoff(attempt int) time.Duration {
	if attempt < 1 {
		attempt = 1
	}

	shift := min(attempt-1, 10)
	delay := p.baseBackoff * time.Duration(1<<shift)
	if delay > p.maxBackoff {
		delay = p.maxBackoff
	}

	jitterFactor := 0.75 + rand.Float64()*0.5
	return time.Duration(float64(delay) * jitterFactor)
}

func (p *Pool) emitTelemetry(ctx context.Context, job DeliveryJob, statusCode int, latencyMs int64, success bool, attempt int) {
	if p.publisher == nil {
		return
	}

	err := p.publisher.PublishTelemetry(ctx, TelemetryEvent{
		EventID:    job.EventID,
		TenantID:   job.TenantID,
		EndpointID: job.EndpointID,
		StatusCode: statusCode,
		LatencyMs:  latencyMs,
		Success:    success,
		Attempt:    attempt,
		Timestamp:  time.Now().UTC(),
	})
	if err != nil {
		log.Printf("worker: failed to publish telemetry for event %s: %v", job.EventID, err)
	}
}

func (p *Pool) broadcastStatus(job DeliveryJob, status string, attempt, httpStatus int, latencyMs int64, errMsg string) {
	if p.hub == nil {
		return
	}

	msg := model.WSMessage{
		Type: "TELEMETRY",
		Data: model.DeliveryTelemetryMessage{
			EventID:        job.EventID,
			EndpointID:     job.EndpointID,
			AttemptNumber:  attempt,
			Status:         status,
			HTTPStatusCode: httpStatus,
			LatencyMs:      latencyMs,
			ErrorMessage:   errMsg,
			DeliveredAt:    time.Now().UTC(),
		},
	}

	if err := p.hub.BroadcastToTenant(job.TenantID, msg); err != nil {
		log.Printf("worker: failed to broadcast WS update for event %s: %v", job.EventID, err)
	}
}