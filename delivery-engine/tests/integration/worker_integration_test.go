//go:build integration

package integration_test

import (
	"context"
	"encoding/json"
	"io"
    "net"
	"net/http"
    "net/url"
	"net/http/httptest"
	"os"
	"sync"
	"testing"
	"time"

	amqp "github.com/rabbitmq/amqp091-go"
	"github.com/redis/go-redis/v9"
    "github.com/joho/godotenv"

	"github.com/tyler-katsha/pulse-relay/internals/broker"
	"github.com/tyler-katsha/pulse-relay/internals/worker"
)
func init() {
	// go test runs with CWD = delivery-engine/tests/integration
	for _, path := range []string{"../../.env", "../../../.env"} {
		_ = godotenv.Load(path)
	}
}

func getRabbitMQURL() string {
	if raw := os.Getenv("RABBITMQ_URL"); raw != "" {
		return raw
	}
	user := envOrDefault("BROKER_USER", "guest")
	pass := envOrDefault("BROKER_PASS", "guest")
	host := envOrDefault("BROKER_HOST", "localhost")
	port := envOrDefault("BROKER_PORT", "5672")

	u := &url.URL{
		Scheme: "amqp",
		User:   url.UserPassword(user, pass),
		Host:   net.JoinHostPort(host, port),
		Path:   "/",
	}
	return u.String()
}

func getRedisURL() string {
	if raw := os.Getenv("REDIS_URL"); raw != "" {
		return raw
	}
	return "redis://localhost:6379/0"
}

func envOrDefault(key, fallback string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return fallback
}

func setupBroker(t *testing.T) (*broker.RabbitMQ, *broker.Publisher, *amqp.Channel) {
	t.Helper()

	rmq, err := broker.NewRabbitMQ(getRabbitMQURL())
	if err != nil {
		t.Fatalf("connect rabbitmq: %v", err)
	}
	t.Cleanup(func() { _ = rmq.Close() })

	if err := rmq.DeclareTopology(); err != nil {
		t.Fatalf("declare topology: %v", err)
	}

	pub, err := broker.NewPublisher(rmq)
	if err != nil {
		t.Fatalf("create publisher: %v", err)
	}
	t.Cleanup(func() { _ = pub.Close() })

	ch, err := rmq.Connection().Channel()
	if err != nil {
		t.Fatalf("open test channel: %v", err)
	}
	t.Cleanup(func() { _ = ch.Close() })

	for _, q := range []string{
		broker.EventsIngestedQueue,
		broker.EventsRetryQueue,
		broker.TelemetryQueue,
		broker.IncidentsAlertsQueue,
        broker.IncidentsAlertsWSQueue,
		broker.DeliveryDLQ,
	} {
		if _, err := ch.QueuePurge(q, false); err != nil {
			t.Fatalf("purge %s: %v", q, err)
		}
	}

	return rmq, pub, ch
}

// --- Thread-safe in-memory fakes for DB & WS boundaries ---

type fakeEndpointStore struct {
	target *worker.EndpointTarget
}

func (f *fakeEndpointStore) GetActiveByPublicID(_ context.Context, _, _ string) (*worker.EndpointTarget, error) {
	return f.target, nil
}

type deliveryUpdate struct {
	EventID      string
	Status       string
	AttemptCount int
	HTTPStatus   int
}

type fakeEventStore struct {
	mu      sync.Mutex
	updates []deliveryUpdate
	notify  chan deliveryUpdate
}

func newFakeEventStore() *fakeEventStore {
	return &fakeEventStore{notify: make(chan deliveryUpdate, 10)}
}

func (f *fakeEventStore) UpdateDeliveryResult(_ context.Context, eventID, status string, attemptCount, httpStatus int) error {
	u := deliveryUpdate{
		EventID:      eventID,
		Status:       status,
		AttemptCount: attemptCount,
		HTTPStatus:   httpStatus,
	}
	f.mu.Lock()
	f.updates = append(f.updates, u)
	f.mu.Unlock()
	f.notify <- u
	return nil
}

type broadcastRecord struct {
	TenantID string
	Message  any
}

type fakeBroadcaster struct {
	mu      sync.Mutex
	records []broadcastRecord
	notify  chan broadcastRecord
}

func newFakeBroadcaster() *fakeBroadcaster {
	return &fakeBroadcaster{notify: make(chan broadcastRecord, 10)}
}

func (f *fakeBroadcaster) BroadcastToTenant(tenantID string, message any) error {
	rec := broadcastRecord{TenantID: tenantID, Message: message}
	f.mu.Lock()
	f.records = append(f.records, rec)
	f.mu.Unlock()
	f.notify <- rec
	return nil
}

func startWorkerPool(
	t *testing.T,
	rmq *broker.RabbitMQ,
	pub *broker.Publisher,
	endpoints worker.EndpointStore,
	events worker.EventStore,
	hub worker.TenantBroadcaster,
	maxRetries int,
) {
	t.Helper()

	ctx, cancel := context.WithCancel(context.Background())
	consumer := broker.NewConsumer(rmq)
	deliveries, err := consumer.StartDeliveryConsumer(ctx, 2)
	if err != nil {
		cancel()
		t.Fatalf("start delivery consumer: %v", err)
	}

	pool := worker.NewPool(
		worker.PoolConfig{
			WorkerCount: 2,
			MaxRetries:  maxRetries,
			HTTPTimeout: 5 * time.Second,
			BaseBackoff: 1 * time.Second,
			MaxBackoff:  5 * time.Second,
		},
		endpoints,
		events,
		pub,
		hub,
	)

	var wg sync.WaitGroup
	wg.Add(1)
	go func() {
		defer wg.Done()
		pool.Start(ctx, deliveries)
	}()

	// Runs before setupBroker's rmq.Close() (LIFO cleanup order)
	t.Cleanup(func() {
		cancel()
		wg.Wait()
	})
}

func pollQueueMessage(t *testing.T, ch *amqp.Channel, queue string, timeout time.Duration) []byte {
	t.Helper()
	deadline := time.Now().Add(timeout)
	for time.Now().Before(deadline) {
		msg, ok, err := ch.Get(queue, true)
		if err != nil {
			t.Fatalf("get from %s: %v", queue, err)
		}
		if ok {
			return msg.Body
		}
		time.Sleep(50 * time.Millisecond)
	}
	t.Fatalf("timed out waiting for message in %s", queue)
	return nil
}

// --- Integration Tests ---

func TestWorkerPoolDeliversSignedWebhookAndEmitsTelemetry(t *testing.T) {
	rmq, pub, ch := setupBroker(t)

	const signingSecret = "whsec_integration_test_secret"
	type capturedRequest struct {
		EventID   string
		EventType string
		Timestamp string
		Signature string
		Body      []byte
	}
	reqCh := make(chan capturedRequest, 1)

	targetServer := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		reqCh <- capturedRequest{
			EventID:   r.Header.Get("X-PulseRelay-Event-ID"),
			EventType: r.Header.Get("X-PulseRelay-Event-Type"),
			Timestamp: r.Header.Get("X-PulseRelay-Timestamp"),
			Signature: r.Header.Get("X-PulseRelay-Signature"),
			Body:      body,
		}
		w.WriteHeader(http.StatusOK)
	}))
	t.Cleanup(targetServer.Close)

	endpoints := &fakeEndpointStore{
		target: &worker.EndpointTarget{
			TargetURL:     targetServer.URL,
			SigningSecret: signingSecret,
			Active:        true,
		},
	}
	events := newFakeEventStore()
	hub := newFakeBroadcaster()

	startWorkerPool(t, rmq, pub, endpoints, events, hub, 3)

	job := worker.DeliveryJob{
		EventID:      "11111111-1111-1111-1111-111111111111",
		TenantID:     "tenant-success",
		EndpointID:   "22222222-2222-2222-2222-222222222222",
		EventType:    "order.paid",
		Payload:      json.RawMessage(`{"order_id":"ord_123","amount":499}`),
		AttemptCount: 0,
	}

	if err := pub.PublishDelivery(context.Background(), job); err != nil {
		t.Fatalf("publish delivery: %v", err)
	}

	// 1. Verify downstream HTTP webhook delivery & HMAC-SHA256 signature
	select {
	case req := <-reqCh:
		if req.EventID != job.EventID || req.EventType != job.EventType {
			t.Fatalf("unexpected headers: id=%q type=%q", req.EventID, req.EventType)
		}
		if !worker.VerifySignature(signingSecret, req.Timestamp, req.Body, req.Signature) {
			t.Fatalf("invalid HMAC signature %q for timestamp %q", req.Signature, req.Timestamp)
		}
	case <-time.After(5 * time.Second):
		t.Fatal("timed out waiting for webhook HTTP request")
	}

	// 2. Verify event store updated to DELIVERED
	select {
	case upd := <-events.notify:
		if upd.Status != "DELIVERED" || upd.AttemptCount != 1 || upd.HTTPStatus != http.StatusOK {
			t.Fatalf("unexpected event update: %+v", upd)
		}
	case <-time.After(5 * time.Second):
		t.Fatal("timed out waiting for event store update")
	}

	// 3. Verify telemetry event published to telemetry.delivery.queue
	rawTelemetry := pollQueueMessage(t, ch, broker.TelemetryQueue, 5*time.Second)
	var telemetry worker.TelemetryEvent
	if err := json.Unmarshal(rawTelemetry, &telemetry); err != nil {
		t.Fatalf("unmarshal telemetry: %v", err)
	}
	if telemetry.EventID != job.EventID || !telemetry.Success || telemetry.StatusCode != http.StatusOK {
		t.Fatalf("unexpected telemetry payload: %+v", telemetry)
	}

	// 4. Verify tenant WebSocket broadcast fired
	select {
	case rec := <-hub.notify:
		if rec.TenantID != job.TenantID {
			t.Fatalf("unexpected broadcast tenant: got %q, want %q", rec.TenantID, job.TenantID)
		}
	case <-time.After(5 * time.Second):
		t.Fatal("timed out waiting for WebSocket broadcast")
	}
}

func TestWorkerPool4xxRoutesDirectlyToDLQ(t *testing.T) {
	rmq, pub, ch := setupBroker(t)

	targetServer := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.WriteHeader(http.StatusBadRequest)
	}))
	t.Cleanup(targetServer.Close)

	endpoints := &fakeEndpointStore{
		target: &worker.EndpointTarget{
			TargetURL:     targetServer.URL,
			SigningSecret: "whsec_4xx",
			Active:        true,
		},
	}
	events := newFakeEventStore()
	hub := newFakeBroadcaster()

	startWorkerPool(t, rmq, pub, endpoints, events, hub, 3)

	job := worker.DeliveryJob{
		EventID:      "33333333-3333-3333-3333-333333333333",
		TenantID:     "tenant-4xx",
		EndpointID:   "44444444-4444-4444-4444-444444444444",
		EventType:    "invoice.failed",
		Payload:      json.RawMessage(`{"invalid":true}`),
		AttemptCount: 0,
	}

	if err := pub.PublishDelivery(context.Background(), job); err != nil {
		t.Fatalf("publish delivery: %v", err)
	}

	select {
	case upd := <-events.notify:
		if upd.Status != "FAILED" || upd.HTTPStatus != http.StatusBadRequest {
			t.Fatalf("expected FAILED/400, got %+v", upd)
		}
	case <-time.After(5 * time.Second):
		t.Fatal("timed out waiting for FAILED event update")
	}

	dlqBody := pollQueueMessage(t, ch, broker.DeliveryDLQ, 5*time.Second)
	var dlqJob worker.DeliveryJob
	if err := json.Unmarshal(dlqBody, &dlqJob); err != nil {
		t.Fatalf("unmarshal DLQ job: %v", err)
	}
	if dlqJob.EventID != job.EventID {
		t.Fatalf("unexpected DLQ event_id: got %q, want %q", dlqJob.EventID, job.EventID)
	}
}

func TestWorkerPool5xxPublishesToRetryQueue(t *testing.T) {
	rmq, pub, ch := setupBroker(t)

	targetServer := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.WriteHeader(http.StatusServiceUnavailable)
	}))
	t.Cleanup(targetServer.Close)

	endpoints := &fakeEndpointStore{
		target: &worker.EndpointTarget{
			TargetURL:     targetServer.URL,
			SigningSecret: "whsec_5xx",
			Active:        true,
		},
	}
	events := newFakeEventStore()
	hub := newFakeBroadcaster()

	startWorkerPool(t, rmq, pub, endpoints, events, hub, 3)

	job := worker.DeliveryJob{
		EventID:      "55555555-5555-5555-5555-555555555555",
		TenantID:     "tenant-5xx",
		EndpointID:   "66666666-6666-6666-6666-666666666666",
		EventType:    "payment.pending",
		Payload:      json.RawMessage(`{"retry":true}`),
		AttemptCount: 0,
	}

	if err := pub.PublishDelivery(context.Background(), job); err != nil {
		t.Fatalf("publish delivery: %v", err)
	}

	select {
	case upd := <-events.notify:
		if upd.Status != "RETRYING" || upd.AttemptCount != 1 || upd.HTTPStatus != http.StatusServiceUnavailable {
			t.Fatalf("expected RETRYING/attempt 1/503, got %+v", upd)
		}
	case <-time.After(5 * time.Second):
		t.Fatal("timed out waiting for RETRYING event update")
	}

	retryBody := pollQueueMessage(t, ch, broker.EventsRetryQueue, 5*time.Second)
	var retryJob worker.DeliveryJob
	if err := json.Unmarshal(retryBody, &retryJob); err != nil {
		t.Fatalf("unmarshal retry job: %v", err)
	}
	if retryJob.EventID != job.EventID || retryJob.AttemptCount != 1 {
		t.Fatalf("unexpected retry job: %+v", retryJob)
	}
}

func TestIncidentConsumerBroadcastsToTenant(t *testing.T) {
	rmq, _, ch := setupBroker(t)

	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	hub := newFakeBroadcaster()
	consumer := broker.NewConsumer(rmq)
	if err := consumer.StartIncidentConsumer(ctx, hub); err != nil {
		t.Fatalf("start incident consumer: %v", err)
	}

	alert := broker.IncidentAlert{
		IncidentID:  "77777777-7777-7777-7777-777777777777",
		TenantID:    "tenant-alert",
		EndpointID:  "88888888-8888-8888-8888-888888888888",
		AnomalyType: "LATENCY_SPIKE",
		Severity:    "HIGH",
		ZScore:      4.2,
		Summary:     "p99 latency exceeded baseline",
		DetectedAt:  time.Now().UTC().Format(time.RFC3339),
	}
	body, err := json.Marshal(alert)
	if err != nil {
		t.Fatalf("marshal alert: %v", err)
	}

	if err := ch.PublishWithContext(ctx, broker.Exchange, broker.RoutingKeyIncidentAlert, false, false, amqp.Publishing{
		ContentType: "application/json",
		Body:        body,
	}); err != nil {
		t.Fatalf("publish incident alert: %v", err)
	}

	select {
	case rec := <-hub.notify:
		if rec.TenantID != alert.TenantID {
			t.Fatalf("unexpected tenant_id: got %q, want %q", rec.TenantID, alert.TenantID)
		}
	case <-ctx.Done():
		t.Fatal("timed out waiting for incident broadcast")
	}
}

func TestRedisConnectivityAndRoundTrip(t *testing.T) {
	opts, err := redis.ParseURL(getRedisURL())
	if err != nil {
		t.Fatalf("parse REDIS_URL: %v", err)
	}

	rdb := redis.NewClient(opts)
	t.Cleanup(func() { _ = rdb.Close() })

	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	if err := rdb.Ping(ctx).Err(); err != nil {
		t.Fatalf("redis ping failed: %v", err)
	}

	const key = "pulserelay:it:delivery-engine:smoke"
	if err := rdb.Set(ctx, key, "ok", 30*time.Second).Err(); err != nil {
		t.Fatalf("redis set failed: %v", err)
	}
	t.Cleanup(func() { _ = rdb.Del(context.Background(), key) })

	val, err := rdb.Get(ctx, key).Result()
	if err != nil || val != "ok" {
		t.Fatalf("unexpected redis value: val=%q err=%v", val, err)
	}
}