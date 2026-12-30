package broker

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"time"

	amqp "github.com/rabbitmq/amqp091-go"

	"github.com/tyler-katsha/pulse-relay/internals/worker"
)

type IncidentAlert struct {
	IncidentID  string  `json:"incident_id"`
	TenantID    string  `json:"tenant_id"`
	EndpointID  string  `json:"endpoint_id"`
	AnomalyType string  `json:"anomaly_type"`
	Severity    string  `json:"severity"`
	ZScore      float64 `json:"z_score"`
	Summary     string  `json:"summary"`
	DetectedAt  string  `json:"detected_at"`
}

type wsIncidentEnvelope struct {
	Type      string        `json:"type"`
	Payload   IncidentAlert `json:"payload"`
	Timestamp time.Time     `json:"timestamp"`
}

type Consumer struct {
	rmq *RabbitMQ
}

func NewConsumer(rmq *RabbitMQ) *Consumer {
	return &Consumer{rmq: rmq}
}

func (c *Consumer) StartDeliveryConsumer(ctx context.Context, prefetchCount int) (<-chan amqp.Delivery, error) {
	ch, err := c.rmq.Connection().Channel()
	if err != nil {
		return nil, fmt.Errorf("open delivery consumer channel: %w", err)
	}

	if err := ch.Qos(prefetchCount, 0, false); err != nil {
		_ = ch.Close()
		return nil, fmt.Errorf("set delivery QoS: %w", err)
	}

	deliveries, err := ch.Consume(
		EventsIngestedQueue,
		"pulserelay-delivery-workers",
		false, // autoAck = false (manual Ack/Nack in worker.Pool)
		false,
		false,
		false,
		nil,
	)
	if err != nil {
		_ = ch.Close()
		return nil, fmt.Errorf("consume %s: %w", EventsIngestedQueue, err)
	}

	// Close the channel on shutdown so the deliveries channel closes and workers drain cleanly.
	go func() {
		<-ctx.Done()
		_ = ch.Close()
	}()

	return deliveries, nil
}

func (c *Consumer) StartIncidentConsumer(ctx context.Context, hub worker.TenantBroadcaster) error {
	ch, err := c.rmq.Connection().Channel()
	if err != nil {
		return fmt.Errorf("open incident consumer channel: %w", err)
	}

	if err := ch.Qos(10, 0, false); err != nil {
		_ = ch.Close()
		return fmt.Errorf("set incident QoS: %w", err)
	}

	deliveries, err := ch.Consume(
		IncidentsAlertsWSQueue,
		"pulserelay-incident-broadcaster",
		false,
		false,
		false,
		false,
		nil,
	)
	if err != nil {
		_ = ch.Close()
		return fmt.Errorf("consume %s: %w", IncidentsAlertsWSQueue, err)
	}

	go func() {
		defer ch.Close()
		for {
			select {
			case <-ctx.Done():
				return
			case d, ok := <-deliveries:
				if !ok {
					return
				}

				var alert IncidentAlert
				if err := json.Unmarshal(d.Body, &alert); err != nil {
					log.Printf("broker: malformed incident alert, dropping: %v", err)
					_ = d.Nack(false, false)
					continue
				}

				if alert.TenantID != "" && hub != nil {
					_ = hub.BroadcastToTenant(alert.TenantID, wsIncidentEnvelope{
						Type:      "INCIDENT_ALERT",
						Payload:   alert,
						Timestamp: time.Now().UTC(),
					})
				}
				_ = d.Ack(false)
			}
		}
	}()

	return nil
}