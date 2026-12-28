package repository

import (
	"context"
	"database/sql"
	"encoding/json"
	"errors"
	"fmt"
	"time"

	"github.com/jackc/pgx/v5/pgconn"
)

const pgUniqueViolationCode = "23505"

type EventRecord struct {
	EventID        string          `json:"event_id"`
	TenantID       string          `json:"tenant_id"`
	EndpointID     string          `json:"endpoint_id"` // webhook_endpoints.public_id (UUID)
	IdempotencyKey string          `json:"idempotency_key"`
	EventType      string          `json:"event_type"`
	Payload        json.RawMessage `json:"payload"`
	Status         string          `json:"status"`
	AttemptCount   int             `json:"attempt_count"`
	LastHTTPStatus int             `json:"last_http_status,omitempty"`
	CreatedAt      time.Time       `json:"created_at"`
	UpdatedAt      time.Time       `json:"updated_at"`
}

type EventRepository struct {
	db *sql.DB
}

func NewEventRepository(db *sql.DB) *EventRepository {
	return &EventRepository{db: db}
}

func (r *EventRepository) CreateEvent(ctx context.Context, event *EventRecord) error {
	const query = `
		INSERT INTO event_logs (
			event_id,
			tenant_id,
			endpoint_id,
			idempotency_key,
			event_type,
			payload,
			status,
			attempt_count,
			last_http_status
		)
		SELECT
			$1,
			$2,
			we.id,
			$4,
			$5,
			$6,
			$7,
			$8,
			NULL
		FROM webhook_endpoints we
		WHERE we.public_id = $3
		  AND we.tenant_id = $2
		  AND we.active = TRUE
		RETURNING created_at, updated_at
	`

	err := r.db.QueryRowContext(
		ctx,
		query,
		event.EventID,
		event.TenantID,
		event.EndpointID,
		event.IdempotencyKey,
		event.EventType,
		event.Payload,
		event.Status,
		event.AttemptCount,
	).Scan(&event.CreatedAt, &event.UpdatedAt)

	if err != nil {
		if errors.Is(err, sql.ErrNoRows) {
			return ErrNotFound
		}
		var pgErr *pgconn.PgError
		if errors.As(err, &pgErr) && pgErr.Code == pgUniqueViolationCode {
			return ErrDuplicateIdempotencyKey
		}
		return fmt.Errorf("insert event_log %s: %w", event.EventID, err)
	}

	return nil
}

func (r *EventRepository) UpdateDeliveryResult(ctx context.Context, eventID, status string, attemptCount, httpStatus int) error {
	const query = `
		UPDATE event_logs
		SET status           = $1,
		    attempt_count    = $2,
		    last_http_status = NULLIF($3, 0),
		    updated_at       = NOW()
		WHERE event_id = $4
	`

	result, err := r.db.ExecContext(ctx, query, status, attemptCount, httpStatus, eventID)
	if err != nil {
		return fmt.Errorf("update event_log %s: %w", eventID, err)
	}

	rowsAffected, err := result.RowsAffected()
	if err != nil {
		return fmt.Errorf("check rows affected for event_log %s: %w", eventID, err)
	}
	if rowsAffected == 0 {
		return ErrNotFound
	}

	return nil
}

func (r *EventRepository) GetByIdempotencyKey(ctx context.Context, tenantID, key string) (*EventRecord, error) {
	const query = `
		SELECT
			el.event_id,
			el.tenant_id,
			we.public_id,
			el.idempotency_key,
			el.event_type,
			el.payload,
			el.status,
			el.attempt_count,
			COALESCE(el.last_http_status, 0),
			el.created_at,
			el.updated_at
		FROM event_logs el
		JOIN webhook_endpoints we ON we.id = el.endpoint_id
		WHERE el.tenant_id = $1
		  AND el.idempotency_key = $2
	`

	var rec EventRecord
	err := r.db.QueryRowContext(ctx, query, tenantID, key).Scan(
		&rec.EventID,
		&rec.TenantID,
		&rec.EndpointID,
		&rec.IdempotencyKey,
		&rec.EventType,
		&rec.Payload,
		&rec.Status,
		&rec.AttemptCount,
		&rec.LastHTTPStatus,
		&rec.CreatedAt,
		&rec.UpdatedAt,
	)
	if err != nil {
		if errors.Is(err, sql.ErrNoRows) {
			return nil, ErrNotFound
		}
		return nil, fmt.Errorf("query event_log by idempotency key: %w", err)
	}

	return &rec, nil
}