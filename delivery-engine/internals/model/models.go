package model

import (
    "time"
    "encoding/json"
)

// HTTP request to POST /events
type IngestRequest struct {
    EndpointID string `json:"endpoint_id"`
    EventType string `json:"event_type"`
    Payload json.RawMessage `json:"payload"`
}

// Go -> Spring
type EventIngestedMessage struct {
    EventID string `json:"event_id"`
    TenantID string `json:"tenant_id"`
    EndpointID string `json:"endpoint_id"`
    IdempotencyKey  string `json:"idempotency_key"`
    EventType string `json:"event_type"`
    Payload json.RawMessage `json:"payload"`
    CreatedAt time.Time `json:"created_at"`
}

// Spring -> Go worker pool
type DeliveryCommandMessage struct {
    EventID string `json:"event_id"`
    EndpointID string `json:"endpoint_id"`
    TargetURL string `json:"target_url"`
    SigningSecret string `json:"signing_secret"`
    EventType string `json:"event_type"`
    Payload json.RawMessage `json:"payload"`
    AttemptNumber int `json:"attempt_number"`
    MaxAttempts int `json:"max_attempts"`
}

// Go -> spring & python via websocket

type DeliveryTelemetryMessage struct {
    EventID string `json:"event_id"`
    EndpointID string `json:"endpoint_id"`
    AttemptNumber int `json:"attempt_number"`
    Status string `json:"status"`
    HTTPStatusCode int `json:"http_status_code"`
    LatencyMs int64 `json:"latency_ms"`
    ErrorMessage string `json:"error_message,omitempty"`
    DeliveredAt time.Time `json:"delivered_at"`
}

// Python -> Go Websocket hub
type IncidentAlertMessage struct {
	IncidentID    string    `json:"incident_id"`
	EndpointID    string    `json:"endpoint_id"`
	AnomalyType   string    `json:"anomaly_type"`
	Severity      string    `json:"severity"`
	ZScore        float64   `json:"z_score"`
	ObservedValue float64   `json:"observed_value"`
	BaselineMean  float64   `json:"baseline_mean"`
	Summary       string    `json:"summary"`
	DetectedAt    time.Time `json:"detected_at"`
}

// Pushed by React over websockets
type WSMessage struct {
	Type string `json:"type"`
	Data any    `json:"data"`
}