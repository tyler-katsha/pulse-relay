package broker

import (
	"context"
	"encoding/json"
	"fmt"
	"strconv"
	"sync"
	"time"

	amqp "github.com/rabbitmq/amqp091-go"

	"github.com/tyler-katsha/pulse-relay/internals/worker"
)

type Publisher struct {
    mu sync.Mutex
    ch *amqp.Channel
}

func NewPublisher(rmq *RabbitMQ) (*Publisher, error) {
    ch, err := rmq.Connection().Channel()
    if err != nil {
        return nil, fmt.Errorf("open publisher channel: %w",err)
    }

    return &Publisher{ch: ch},nil
}

func (p *Publisher) PublishDelivery(ctx context.Context, job worker.DeliveryJob) error {
	return p.publishJSON(ctx, Exchange, RoutingKeyEventIngested, job, "")
}

func (p *Publisher) PublishRetry(ctx context.Context, job worker.DeliveryJob, delayMs int64) error {
	if delayMs < 1000 {
		delayMs = 1000
	}
	return p.publishJSON(ctx, Exchange, RoutingKeyEventRetry, job, strconv.FormatInt(delayMs, 10))
}

func (p *Publisher) PublishTelemetry(ctx context.Context, metric worker.TelemetryEvent) error {
	return p.publishJSON(ctx, Exchange, RoutingKeyDeliveryTelemetry, metric, "")
}

func (p *Publisher) publishJSON(ctx context.Context, exchange, routingKey string, payload any, expirationMs string) error {
	body, err := json.Marshal(payload)
	if err != nil {
		return fmt.Errorf("marshal message for %s: %w", routingKey, err)
	}

	msg := amqp.Publishing{
		ContentType:  "application/json",
		DeliveryMode: amqp.Persistent, // Survives broker restarts on durable queues
		Timestamp:    time.Now().UTC(),
		Body:         body,
	}
	if expirationMs != "" {
		msg.Expiration = expirationMs
	}

	p.mu.Lock()
	defer p.mu.Unlock()

	if err := p.ch.PublishWithContext(ctx, exchange, routingKey, false, false, msg); err != nil {
		return fmt.Errorf("publish to %s (%s): %w", exchange, routingKey, err)
	}
	return nil
}

func (p *Publisher) Close() error {
	p.mu.Lock()
	defer p.mu.Unlock()

	if p.ch != nil && !p.ch.IsClosed() {
		return p.ch.Close()
	}
	return nil
}