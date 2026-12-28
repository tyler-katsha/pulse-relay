import json
import logging
from typing import Any, Optional

import aio_pika
from aio_pika.abc import (
    AbstractIncomingMessage,
    AbstractRobustChannel,
    AbstractRobustConnection,
    AbstractExchange,
)

from detector import AnomalyDetector
from schemas import DeliveryStatus, DeliveryTelemetryMessage, IncidentAlertMessage

logger = logging.getLogger("pulserelay.consumer")


def _normalize_telemetry(raw: dict[str, Any]) -> DeliveryTelemetryMessage:
    """Supports both Go's worker.TelemetryEvent and DeliveryTelemetryMessage payloads."""
    status = raw.get("status")
    if status is None:
        status = DeliveryStatus.DELIVERED if raw.get("success") else DeliveryStatus.FAILED

    normalized = {
        "event_id": raw["event_id"],
        "tenant_id": raw.get("tenant_id"),
        "endpoint_id": raw["endpoint_id"],
        "attempt_number": raw.get("attempt_number", raw.get("attempt", 1)),
        "status": status,
        "http_status_code": raw.get("http_status_code", raw.get("status_code", 0)),
        "latency_ms": raw.get("latency_ms", 0),
        "error_message": raw.get("error_message"),
        "delivered_at": raw.get("delivered_at", raw.get("timestamp")),
    }
    return DeliveryTelemetryMessage.model_validate(normalized)


class TelemetryConsumer:
    def __init__(
            self,
            rabbitmq_url: str,
            telemetry_queue: str,
            incident_exchange: str,
            incident_routing_key: str,
            detector: AnomalyDetector,
    ) -> None:
        self.rabbitmq_url = rabbitmq_url
        self.telemetry_queue = telemetry_queue
        self.incident_exchange_name = incident_exchange
        self.incident_routing_key = incident_routing_key
        self.detector = detector

        self._connection: Optional[AbstractRobustConnection] = None
        self._channel: Optional[AbstractRobustChannel] = None
        self._incident_exchange: Optional[AbstractExchange] = None
        self._consumer_tag: Optional[str] = None

    @property
    def is_connected(self) -> bool:
        return self._connection is not None and not self._connection.is_closed

    async def start(self) -> None:
        logger.info("Connecting to RabbitMQ...")
        self._connection = await aio_pika.connect_robust(self.rabbitmq_url)
        self._channel = await self._connection.channel()
        await self._channel.set_qos(prefetch_count=50)

        # Match existing topology (passive=False ensures it exists if Python boots first)
        queue = await self._channel.declare_queue(self.telemetry_queue, durable=True)

        if self.incident_exchange_name:
            self._incident_exchange = await self._channel.declare_exchange(
                self.incident_exchange_name,
                aio_pika.ExchangeType.TOPIC,
                durable=True,
            )
        else:
            self._incident_exchange = self._channel.default_exchange

        self._consumer_tag = await queue.consume(self._on_message)
        logger.info("Listening for telemetry on queue=%r", self.telemetry_queue)

    async def stop(self) -> None:
        if self._connection and not self._connection.is_closed:
            await self._connection.close()
            logger.info("RabbitMQ consumer stopped cleanly")

    async def _on_message(self, message: AbstractIncomingMessage) -> None:
        async with message.process(requeue=False):
            try:
                raw = json.loads(message.body.decode("utf-8"))
                telemetry = _normalize_telemetry(raw)
            except Exception as exc:
                logger.warning("Dropping malformed telemetry message: %s", exc)
                return

            alerts = self.detector.evaluate(telemetry)
            for alert in alerts:
                await self._publish_alert(alert)

    async def _publish_alert(self, alert: IncidentAlertMessage) -> None:
        if self._incident_exchange is None:
            return

        body = alert.model_dump_json().encode("utf-8")
        await self._incident_exchange.publish(
            aio_pika.Message(
                body=body,
                content_type="application/json",
                delivery_mode=aio_pika.DeliveryMode.PERSISTENT,
            ),
            routing_key=self.incident_routing_key,
        )
        logger.warning(
            "Published %s (%s) for endpoint=%s: %s",
            alert.anomaly_type.value,
            alert.severity.value,
            alert.endpoint_id,
            alert.summary,
        )