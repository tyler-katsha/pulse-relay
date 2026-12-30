package broker

import (
    "errors"
    "fmt"

    amqp "github.com/rabbitmq/amqp091-go"
)

const (
    Exchange = "pulserelay.exchange"
    DLXExchange = "pulserelay.dlx"
    IncidentExchange = "pulserelay.events"

    EventsIngestedQueue = "events.ingested.queue"
    EventsRetryQueue = "events.retry.queue"
    DeliveryCommandsQueue = "delivery.command.queue"
    IncidentQueue = "incidents.queue"
    IncidentsAlertsQueue = "incidents.alerts.queue"
    IncidentsAlertsWSQueue = "incidents.alerts.ws.queue"
    TelemetryQueue = "telemetry.delivery.queue"
    DeliveryDLQ = "delivery.dlq"

    RoutingKeyEventIngested = "event.ingested"
    RoutingKeyEventRetry = "event.retry"
    RoutingKeyDeliveryCommand = "delivery.command"
    RoutingKeyIncidentAlert = "incident.alert"
    RoutingKeyDeliveryDead = "delivery.dead"
    RoutingKeyDeliveryTelemetry = "delivery.telemetry"
    RoutingKeyIncident = "incident.detected"
)

type RabbitMQ struct {
    conn *amqp.Connection
}

func NewRabbitMQ(url string) (*RabbitMQ,error) {
    if url == "" {
        return nil, errors.New("rabbitmq URL is empty")
    }

    conn, err := amqp.Dial(url)

    if err != nil {
        return nil, fmt.Errorf("dial rabbitmq: %w",err)
    }

    return &RabbitMQ{conn: conn}, nil
}

func (r *RabbitMQ) Connection() *amqp.Connection {
    return r.conn
}

func (r *RabbitMQ) DeclareTopology() error {
    ch, err := r.conn.Channel()
    if err != nil {
        return fmt.Errorf("open topology channel: %w", err)
    }

    defer ch.Close()

    if err := ch.ExchangeDeclare(Exchange,"topic",true,false,false,false,nil); err != nil {
        return fmt.Errorf("declare %s: %w", Exchange, err)
    }

    if err := ch.ExchangeDeclare(DLXExchange,"direct",true,false,false,false,nil); err != nil {
        return fmt.Errorf("declare %s: %w", DLXExchange, err)
    }

    if _, err := ch.QueueDeclare(EventsIngestedQueue,true,false,false,false,amqp.Table{
        "x-dead-letter-exchange":    DLXExchange,
        "x-dead-letter-routing-key": RoutingKeyDeliveryDead,
    }); err != nil {
        return fmt.Errorf("declare %s: %w", EventsIngestedQueue, err)
    }

    if _, err := ch.QueueDeclare(EventsRetryQueue,true,false,false,false,amqp.Table{
        "x-dead-letter-exchange":    Exchange,
        "x-dead-letter-routing-key": RoutingKeyEventIngested,
        }); err != nil {
        return fmt.Errorf("declare %s: %w", EventsRetryQueue, err)
    }

    plainQueues := []string{
        DeliveryDLQ,
        DeliveryCommandsQueue,
        IncidentsAlertsQueue,
        IncidentsAlertsWSQueue,
        TelemetryQueue,
    }

    for _,q := range plainQueues {
        if _, err := ch.QueueDeclare(q, true, false, false, false, nil); err != nil {
        	return fmt.Errorf("declare %s: %w", q, err)
        }
    }

    bindings := []struct {
    	queue    string
    	key      string
    	exchange string
    }{
    	{EventsIngestedQueue, RoutingKeyEventIngested, Exchange},
    	{EventsRetryQueue, RoutingKeyEventRetry, Exchange},
    	{DeliveryCommandsQueue, RoutingKeyDeliveryCommand, Exchange},
    	{IncidentsAlertsQueue, RoutingKeyIncidentAlert, Exchange},
     {IncidentsAlertsWSQueue,RoutingKeyIncidentAlert,Exchange},
    	{TelemetryQueue, RoutingKeyDeliveryTelemetry, Exchange},
    	{DeliveryDLQ, RoutingKeyDeliveryDead, DLXExchange},
    }

    for _, b := range bindings {
    	if err := ch.QueueBind(b.queue, b.key, b.exchange, false, nil); err != nil {
    		return fmt.Errorf("bind %s -> %s (%s): %w", b.queue, b.exchange, b.key, err)
    	}
    }
    return nil
}

func (r *RabbitMQ) HealthCheck() error {
    if r.conn == nil || r.conn.IsClosed() {
        return errors.New("rabbitmq connection is closed")
    }
    return nil
}

func (r *RabbitMQ) Close() error {
    if r.conn != nil && !r.conn.IsClosed(){
        return r.conn.Close()
    }
    return nil
}