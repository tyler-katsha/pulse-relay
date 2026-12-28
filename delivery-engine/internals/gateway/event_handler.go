package gateway

import (
	"context"
	"encoding/json"
	"errors"
	"log"
	"net/http"
	"strings"
	"time"

	"github.com/google/uuid"

	"github.com/tyler-katsha/pulse-relay/internals/repository"
	"github.com/tyler-katsha/pulse-relay/internals/worker"
)

const maxIngestBodyBytes = 1 << 20

type DeliveryPublisher interface {
    PublishDelivery(ctx context.Context,job worker.DeliveryJob) error
}

type EventHandler struct {
    events *repository.EventRepository
    publisher DeliveryPublisher
}

func NewEventHandler(events *repository.EventRepository,publisher DeliveryPublisher) *EventHandler {
    return &EventHandler{
        events: events,
        publisher: publisher,
    }
}

type IngestEventRequest struct {
	EndpointID string          `json:"endpoint_id"`
	EventType  string          `json:"event_type"`
	Payload    json.RawMessage `json:"payload"`
}

type IngestEventResponse struct {
	EventID    string    `json:"event_id"`
	EndpointID string    `json:"endpoint_id"`
	EventType  string    `json:"event_type"`
	Status     string    `json:"status"`
	CreatedAt  time.Time `json:"created_at"`
}

func (h *EventHandler) HandleIngestEvent(w http.ResponseWriter,r *http.Request) {
    tenantID, ok := TenantIDFromContext(r.Context())
    if !ok {
        writeJSONError(w,http.StatusUnauthorized,"unauthenticated request")
        return
    }

    idemKey := strings.TrimSpace(r.Header.Get(idempotencyHeader))

    if idemKey == "" {
        writeJSONError(w, http.StatusBadRequest, "missing Idempotency-Key header")
        return
    }

    r.Body = http.MaxBytesReader(w,r.Body,maxIngestBodyBytes)
    defer r.Body.Close()

    var req IngestEventRequest

    if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
        writeJSONError(w, http.StatusBadRequest, "invalid JSON request body")
        return
    }

    req.EndpointID = strings.TrimSpace(req.EndpointID)
    req.EventType = strings.TrimSpace(req.EventType)

    if _, err := uuid.Parse(req.EndpointID); err != nil {
    	writeJSONError(w, http.StatusBadRequest, "endpoint_id must be a valid UUID")
    	return
    }

    if req.EventType == "" || len(req.EventType) > 100 {
    	writeJSONError(w, http.StatusBadRequest, "event_type is required (max 100 chars)")
    	return
    }

    if len(req.Payload) == 0 || !json.Valid(req.Payload) {
    	writeJSONError(w, http.StatusBadRequest, "payload must be valid JSON")
    	return
    }

    record := &repository.EventRecord{
    	EventID:        uuid.NewString(),
    	TenantID:       tenantID,
    	EndpointID:     req.EndpointID,
    	IdempotencyKey: idemKey,
    	EventType:      req.EventType,
    	Payload:        req.Payload,
    	Status:         "PENDING",
    	AttemptCount:   0,
    }

    if err := h.events.CreateEvent(r.Context(),record); err != nil {
        switch {
        	case errors.Is(err, repository.ErrNotFound):
                writeJSONError(w, http.StatusNotFound, "active webhook endpoint not found for tenant")
        		return
        	case errors.Is(err, repository.ErrDuplicateIdempotencyKey):

        		existing, lookupErr := h.events.GetByIdempotencyKey(r.Context(), tenantID, idemKey)
        		if lookupErr != nil {
        			writeJSONError(w, http.StatusConflict, "duplicate Idempotency-Key")
        			return
        		}
                w.Header().Set("X-Idempotent-Replayed", "true")
        		writeJSON(w, http.StatusAccepted, IngestEventResponse{
        			EventID:    existing.EventID,
        			EndpointID: existing.EndpointID,
        			EventType:  existing.EventType,
        			Status:     existing.Status,
        			CreatedAt:  existing.CreatedAt,
        		})
                return
        	default:
                log.Printf("gateway: failed to persist event: %v", err)
        		writeJSONError(w, http.StatusInternalServerError, "failed to persist event")
        		return
        	}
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
    	log.Printf("gateway: failed to publish event %s to RabbitMQ: %v", record.EventID, err)
    	_ = h.events.UpdateDeliveryResult(context.Background(), record.EventID, "FAILED", 0, 0)
    	writeJSONError(w, http.StatusServiceUnavailable, "delivery queue temporarily unavailable")
    	return
    }


    writeJSON(w, http.StatusAccepted, IngestEventResponse{
    	EventID:    record.EventID,
    	EndpointID: record.EndpointID,
    	EventType:  record.EventType,
    	Status:     record.Status,
    	CreatedAt:  record.CreatedAt,
    })
}

func writeJSON(w http.ResponseWriter, status int, body any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(body)
}