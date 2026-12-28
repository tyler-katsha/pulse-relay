package gateway

import (
    "context"
    "net/http"
    "time"

    "github.com/go-chi/chi/v5"
    "github.com/go-chi/cors"
    "github.com/go-chi/chi/v5/middleware"
    "github.com/tyler-katsha/pulse-relay/internals/ws"
)

type RouterDeps struct {
	JwtValidator   *JwtValidator
	Idempotency    *IdempotencyMiddleware
	WsHandler      *ws.Handler
	IngestEvent    http.HandlerFunc
	ChaosSink      http.HandlerFunc
	ChaosConfig    http.HandlerFunc
	ChaosBurst     http.HandlerFunc
	HealthCheck    func(ctx context.Context) error
	AllowedOrigins []string
}

func NewRouter(deps RouterDeps) http.Handler {
    r := chi.NewRouter()

    origins := deps.AllowedOrigins

    if len(origins) == 0 {
        origins = []string{"http://localhost:5173","http://localhost:3000"}
    }

    r.Use(middleware.RequestID)
    r.Use(middleware.RealIP)
    r.Use(middleware.Logger)
    r.Use(middleware.Recoverer)
    r.Use(cors.Handler(cors.Options{
        AllowedOrigins: origins,
        AllowedMethods: []string{"GET","POST","PUT","PATCH","DELETE","OPTIONS"},
        AllowedHeaders: []string{"Accept", "Authorization", "Content-Type", "Idempotency-Key"},
        ExposedHeaders: []string{"X-Idempotent-Replayed"},
        AllowCredentials: true,
        MaxAge: 300,
    }))

    r.Get("/ws",deps.WsHandler.HandleWebSocket)

    r.Group(func(r chi.Router) {
    	r.Use(middleware.Timeout(30 * time.Second))

    	r.Get("/health", handleHealth(deps.HealthCheck))

    	if deps.ChaosSink != nil {
    		r.Post("/chaos/sink", deps.ChaosSink)
    	}

    	r.Route("/api", func(r chi.Router) {
    		r.Use(deps.JwtValidator.Middleware)

    		r.With(deps.Idempotency.RequireKey).Post("/events", deps.IngestEvent)

    		if deps.ChaosConfig != nil {
    			r.Post("/chaos/config", deps.ChaosConfig)
    		}
    		if deps.ChaosBurst != nil {
    			r.Post("/chaos/burst", deps.ChaosBurst)
    		}
    	})
     })

    return r
}

func handleHealth(check func(ctx context.Context) error) http.HandlerFunc {
    return func(w http.ResponseWriter, r *http.Request) {
        if check != nil {
            ctx,cancel := context.WithTimeout(r.Context(),3 * time.Second)
            defer cancel()

            if err := check(ctx); err != nil {
                writeJSONError(w,http.StatusServiceUnavailable,"unhealthy: " + err.Error())
                return
            }
        }

        w.Header().Set("Content-Type","application/json")
        w.WriteHeader(http.StatusOK)
        _,_ = w.Write([]byte(`{"status":"ok"}`))
    }
}