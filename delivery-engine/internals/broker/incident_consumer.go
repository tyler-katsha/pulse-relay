package broker

import (
	"context"
	"encoding/json"
	"log"

	amqp "github.com/rabbitmq/amqp091-go"

	"github.com/tyler-katsha/pulse-relay/internals/model"
)

type TenantBroadcaster interface {
	BroadcastToTenant(tenantID string, message any) error
}

type incidentAlertEnvelope struct {
	TenantID string `json:"tenant_id"`
	model.IncidentAlertMessage
}

func StartIncidentConsumer(ctx context.Context, ch *amqp.Channel, hub TenantBroadcaster) error {
	deliveries, err := ch.Consume(
		IncidentQueue,
		"pulserelay-incident-ws",
		false, // autoAck
		false, // exclusive
		false, // noLocal
		false, // noWait
		nil,
	)
	if err != nil {
		return err
	}

	go func() {
		log.Printf("incident-consumer: listening on %s", IncidentQueue)
		for {
			select {
			case <-ctx.Done():
				log.Printf("incident-consumer: shutting down")
				return
			case d, ok := <-deliveries:
				if !ok {
					log.Printf("incident-consumer: delivery channel closed")
					return
				}

				var env incidentAlertEnvelope
				if err := json.Unmarshal(d.Body, &env); err != nil {
					log.Printf("incident-consumer: malformed alert payload: %v", err)
					_ = d.Nack(false, false)
					continue
				}

				if env.TenantID == "" {
					log.Printf("incident-consumer: alert %s missing tenant_id, skipping WS broadcast", env.IncidentID)
					_ = d.Ack(false)
					continue
				}

				err := hub.BroadcastToTenant(env.TenantID, model.WSMessage{
					Type: "INCIDENT_ALERT",
					Data: env.IncidentAlertMessage,
				})
				if err != nil {
					log.Printf("incident-consumer: broadcast failed for %s: %v", env.IncidentID, err)
				}

				_ = d.Ack(false)
			}
		}
	}()

	return nil
}