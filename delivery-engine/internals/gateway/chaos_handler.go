package gateway

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log"
	"math/rand/v2"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"time"

	"github.com/google/uuid"

	"github.com/tyler-katsha/pulse-relay/internals/repository"
	"github.com/tyler-katsha/pulse-relay/internals/worker"
)

const (
	maxChaosDelayMs = 15000
	maxBurstCount   = 500
)

type ChaosConfig struct {
	ErrorRate float64 `json:"error_rate"`
	LatencyMs int     `json:"latency_ms"`
}

type ChaosBurstRequest struct {
	EndpointID string `json:"endpoint_id"`
	BurstCount int    `json:"burst_count"`
}

type ChaosHandler struct {
	mu        sync.RWMutex
	cfg       ChaosConfig
	events    *repository.EventRepository
	publisher DeliveryPublisher
}

func NewChaosHandler(events *repository.EventRepository, publisher DeliveryPublisher) *ChaosHandler {
	return &ChaosHandler{
		cfg: ChaosConfig{
			ErrorRate: 0,
			LatencyMs: 50,
		},
		events:    events,
		publisher: publisher,
	}
}

// POST /api/chaos/config
func (h *ChaosHandler) HandleChaosConfig(w http.ResponseWriter, r *http.Request) {
	r.Body = http.MaxBytesReader(w, r.Body, 1<<16)
	defer r.Body.Close()

	var req ChaosConfig
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeJSONError(w, http.StatusBadRequest, "invalid JSON request body")
		return
	}

	if req.ErrorRate < 0 {
		req.ErrorRate = 0
	} else if req.ErrorRate > 100 {
		req.ErrorRate = 100
	}

	if req.LatencyMs < 0 {
		req.LatencyMs = 0
	} else if req.LatencyMs > maxChaosDelayMs {
		req.LatencyMs = maxChaosDelayMs
	}

	h.mu.Lock()
	h.cfg = req
	h.mu.Unlock()

	writeJSON(w, http.StatusOK, req)
}

// POST /api/chaos/burst
func (h *ChaosHandler) HandleChaosBurst(w http.ResponseWriter, r *http.Request) {
	tenantID, ok := TenantIDFromContext(r.Context())
	if !ok {
		writeJSONError(w, http.StatusUnauthorized, "unauthenticated request")
		return
	}

	r.Body = http.MaxBytesReader(w, r.Body, 1<<16)
	defer r.Body.Close()

	var req ChaosBurstRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeJSONError(w, http.StatusBadRequest, "invalid JSON request body")
		return
	}

	req.EndpointID = strings.TrimSpace(req.EndpointID)
	if _, err := uuid.Parse(req.EndpointID); err != nil {
		writeJSONError(w, http.StatusBadRequest, "endpoint_id must be a valid UUID")
		return
	}

	if req.BurstCount <= 0 {
		req.BurstCount = 50
	} else if req.BurstCount > maxBurstCount {
		req.BurstCount = maxBurstCount
	}

	queued := 0
	for i := 0; i < req.BurstCount; i++ {
		payload := json.RawMessage(fmt.Sprintf(
			`{"simulation":true,"seq":%d,"total":%d,"fired_at":"%s"}`,
			i+1, req.BurstCount, time.Now().UTC().Format(time.RFC3339Nano),
		))

		record := &repository.EventRecord{
			EventID:        uuid.NewString(),
			TenantID:       tenantID,
			EndpointID:     req.EndpointID,
			IdempotencyKey: "chaos-" + uuid.NewString(),
			EventType:      "chaos.burst",
			Payload:        payload,
			Status:         "PENDING",
			AttemptCount:   0,
		}

		if err := h.events.CreateEvent(r.Context(), record); err != nil {
			if errors.Is(err, repository.ErrNotFound) {
				writeJSONError(w, http.StatusNotFound, "active webhook endpoint not found for tenant")
				return
			}
			log.Printf("gateway: chaos burst failed to persist event %d/%d: %v", i+1, req.BurstCount, err)
			writeJSONError(w, http.StatusInternalServerError, "failed to persist burst events")
			return
		}

		job := worker.DeliveryJob{
			EventID:      record.EventID,
			TenantID:     record.TenantID,
			EndpointID:   record.EndpointID,
			EventType:    record.EventType,
			Payload:      record.Payload,
			AttemptCount: 0,
		}

		if err := h.publisher.PublishDelivery(r.Context(), job); err != nil {
			log.Printf("gateway: chaos burst failed to publish event %s: %v", record.EventID, err)
			_ = h.events.UpdateDeliveryResult(context.Background(), record.EventID, "FAILED", 0, 0)
			writeJSONError(w, http.StatusServiceUnavailable, "delivery queue temporarily unavailable")
			return
		}

		queued++
	}

	writeJSON(w, http.StatusAccepted, map[string]int{"queued": queued})
}

// POST /chaos/sink
func (h *ChaosHandler) HandleChaosSink(w http.ResponseWriter, r *http.Request) {
	_, _ = io.Copy(io.Discard, io.LimitReader(r.Body, 1<<20))
	_ = r.Body.Close()

	h.mu.RLock()
	cfg := h.cfg
	h.mu.RUnlock()

	q := r.URL.Query()

	delayMS := cfg.LatencyMs
	if rawDelay := q.Get("delay"); rawDelay != "" {
		if parsed, err := strconv.Atoi(rawDelay); err == nil && parsed >= 0 {
			delayMS = parsed
		}
	}
	if delayMS > maxChaosDelayMs {
		delayMS = maxChaosDelayMs
	}
	if delayMS > 0 {
		timer := time.NewTimer(time.Duration(delayMS) * time.Millisecond)
		select {
		case <-r.Context().Done():
			timer.Stop()
			return
		case <-timer.C:
		}
	}

	status := http.StatusOK
	if rawStatus, err := strconv.Atoi(q.Get("status")); err == nil && rawStatus >= 100 && rawStatus <= 599 {
		status = rawStatus
	}

	failRate := cfg.ErrorRate
	if failRate > 1 {
		failRate = failRate / 100.0
	}
	if rawRate := q.Get("fail_rate"); rawRate != "" {
		if parsed, err := strconv.ParseFloat(rawRate, 64); err == nil && parsed >= 0 {
			failRate = parsed
			if failRate > 1 {
				failRate = failRate / 100.0
			}
		}
	}

	if failRate > 0 && rand.Float64() < failRate {
		status = http.StatusInternalServerError
		if fs, err := strconv.Atoi(q.Get("fail_status")); err == nil && fs >= 400 && fs <= 599 {
			status = fs
		}
	}

	writeJSON(w, status, map[string]any{
		"received":  true,
		"status":    status,
		"event_id":  r.Header.Get("X-PulseRelay-Event-Id"),
		"signature": r.Header.Get("X-PulseRelay-Signature"),
		"timestamp": time.Now().UTC(),
	})
}