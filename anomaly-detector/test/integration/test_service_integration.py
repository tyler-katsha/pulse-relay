import asyncio
import json
import os
import time
from datetime import datetime, timezone
from pathlib import Path
from uuid import uuid4

import aio_pika
import pytest
from dotenv import load_dotenv
from fastapi.testclient import TestClient

# Load .env the same way main.py does (OS/CI env vars always take precedence)
SERVICE_DIR = Path(__file__).resolve().parents[2]
ROOT_DIR = SERVICE_DIR.parent
for env_path in (SERVICE_DIR / ".env", ROOT_DIR / ".env"):
    if env_path.is_file():
        load_dotenv(dotenv_path=env_path, override=False)

from consumer import TelemetryConsumer  # noqa: E402
from detector import AnomalyDetector  # noqa: E402
import main as app_main  # noqa: E402
from schemas import AnomalyType, IncidentAlertMessage, Severity  # noqa: E402


def _rabbitmq_url() -> str:
    return os.getenv("RABBITMQ_URL", "amqp://guest:guest@localhost:5672/")


async def _publish_json(channel: aio_pika.abc.AbstractChannel, routing_key: str, payload: dict) -> None:
    await channel.default_exchange.publish(
        aio_pika.Message(
            body=json.dumps(payload).encode("utf-8"),
            content_type="application/json",
            delivery_mode=aio_pika.DeliveryMode.PERSISTENT,
        ),
        routing_key=routing_key,
    )


@pytest.mark.integration
def test_latency_spike_triggers_critical_incident_alert():
    async def run() -> None:
        rabbitmq_url = _rabbitmq_url()
        test_queue = f"it.telemetry.{uuid4().hex[:8]}"
        test_exchange = f"it.incidents.{uuid4().hex[:8]}"
        test_routing_key = "incident.detected"

        detector = AnomalyDetector(min_samples=10, cooldown_seconds=30.0)
        consumer = TelemetryConsumer(
            rabbitmq_url=rabbitmq_url,
            telemetry_queue=test_queue,
            incident_exchange=test_exchange,
            incident_routing_key=test_routing_key,
            detector=detector,
        )

        conn = await aio_pika.connect_robust(rabbitmq_url)
        ch = await conn.channel()

        await consumer.start()
        try:
            exchange = await ch.declare_exchange(test_exchange, aio_pika.ExchangeType.TOPIC, durable=True)
            alert_queue = await ch.declare_queue(exclusive=True, auto_delete=True)
            await alert_queue.bind(exchange, routing_key=test_routing_key)

            endpoint_id = uuid4()
            tenant_id = uuid4()
            now_iso = datetime.now(timezone.utc).isoformat()

            # Publish 10 baseline samples using Go's worker.TelemetryEvent shape
            for _ in range(10):
                await _publish_json(
                    ch,
                    test_queue,
                    {
                        "event_id": str(uuid4()),
                        "tenant_id": str(tenant_id),
                        "endpoint_id": str(endpoint_id),
                        "status_code": 200,
                        "latency_ms": 50,
                        "success": True,
                        "attempt": 1,
                        "timestamp": now_iso,
                    },
                )

            # Publish a latency spike (500ms vs 50ms baseline -> z_score = 90.0)
            await _publish_json(
                ch,
                test_queue,
                {
                    "event_id": str(uuid4()),
                    "tenant_id": str(tenant_id),
                    "endpoint_id": str(endpoint_id),
                    "status_code": 200,
                    "latency_ms": 500,
                    "success": True,
                    "attempt": 1,
                    "timestamp": now_iso,
                },
            )

            async with alert_queue.iterator() as q_iter:
                incoming = await asyncio.wait_for(q_iter.__anext__(), timeout=5.0)
                await incoming.ack()

            alert = IncidentAlertMessage.model_validate_json(incoming.body)
            assert alert.endpoint_id == endpoint_id
            assert alert.tenant_id == tenant_id
            assert alert.anomaly_type == AnomalyType.LATENCY_SPIKE
            assert alert.severity == Severity.CRITICAL
            assert alert.observed_value == 500.0
            assert alert.z_score >= 3.5

            snapshot = detector.get_snapshot(endpoint_id)
            assert snapshot is not None
            assert snapshot.sample_count == 11
            assert snapshot.error_rate == 0.0
        finally:
            await consumer.stop()
            await ch.queue_delete(test_queue)
            await ch.exchange_delete(test_exchange)
            await conn.close()

    asyncio.run(run())


@pytest.mark.integration
def test_error_rate_spike_triggers_critical_incident_alert():
    async def run() -> None:
        rabbitmq_url = _rabbitmq_url()
        test_queue = f"it.telemetry.{uuid4().hex[:8]}"
        test_exchange = f"it.incidents.{uuid4().hex[:8]}"
        test_routing_key = "incident.detected"

        detector = AnomalyDetector(min_samples=10, cooldown_seconds=30.0)
        consumer = TelemetryConsumer(
            rabbitmq_url=rabbitmq_url,
            telemetry_queue=test_queue,
            incident_exchange=test_exchange,
            incident_routing_key=test_routing_key,
            detector=detector,
        )

        conn = await aio_pika.connect_robust(rabbitmq_url)
        ch = await conn.channel()

        await consumer.start()
        try:
            exchange = await ch.declare_exchange(test_exchange, aio_pika.ExchangeType.TOPIC, durable=True)
            alert_queue = await ch.declare_queue(exclusive=True, auto_delete=True)
            await alert_queue.bind(exchange, routing_key=test_routing_key)

            endpoint_id = uuid4()
            now_iso = datetime.now(timezone.utc).isoformat()

            # 4 DELIVERED + 6 FAILED = 60% error rate (>= 50% CRITICAL threshold)
            for idx in range(10):
                failed = idx >= 4
                await _publish_json(
                    ch,
                    test_queue,
                    {
                        "event_id": str(uuid4()),
                        "endpoint_id": str(endpoint_id),
                        "attempt_number": 1,
                        "status": "FAILED" if failed else "DELIVERED",
                        "http_status_code": 503 if failed else 200,
                        "latency_ms": 60,
                        "error_message": "service unavailable" if failed else None,
                        "delivered_at": now_iso,
                    },
                )

            async with alert_queue.iterator() as q_iter:
                incoming = await asyncio.wait_for(q_iter.__anext__(), timeout=5.0)
                await incoming.ack()

            alert = IncidentAlertMessage.model_validate_json(incoming.body)
            assert alert.endpoint_id == endpoint_id
            assert alert.anomaly_type == AnomalyType.ERROR_RATE_SPIKE
            assert alert.severity == Severity.CRITICAL
            assert alert.observed_value >= 50.0
        finally:
            await consumer.stop()
            await ch.queue_delete(test_queue)
            await ch.exchange_delete(test_exchange)
            await conn.close()

    asyncio.run(run())


@pytest.mark.integration
def test_malformed_message_is_dropped_without_crashing_consumer():
    async def run() -> None:
        rabbitmq_url = _rabbitmq_url()
        test_queue = f"it.telemetry.{uuid4().hex[:8]}"

        detector = AnomalyDetector()
        consumer = TelemetryConsumer(
            rabbitmq_url=rabbitmq_url,
            telemetry_queue=test_queue,
            incident_exchange="",
            incident_routing_key="",
            detector=detector,
        )

        conn = await aio_pika.connect_robust(rabbitmq_url)
        ch = await conn.channel()

        await consumer.start()
        try:
            # Publish invalid JSON
            await ch.default_exchange.publish(
                aio_pika.Message(body=b"{not-valid-json"),
                routing_key=test_queue,
            )

            # Follow up with a valid message to prove the consumer stayed alive
            endpoint_id = uuid4()
            await _publish_json(
                ch,
                test_queue,
                {
                    "event_id": str(uuid4()),
                    "endpoint_id": str(endpoint_id),
                    "status_code": 200,
                    "latency_ms": 85,
                    "success": True,
                    "attempt": 1,
                    "timestamp": datetime.now(timezone.utc).isoformat(),
                },
            )

            deadline = time.monotonic() + 5.0
            snapshot = None
            while time.monotonic() < deadline:
                snapshot = detector.get_snapshot(endpoint_id)
                if snapshot is not None:
                    break
                await asyncio.sleep(0.05)

            assert consumer.is_connected is True
            assert snapshot is not None
            assert snapshot.sample_count == 1
            assert snapshot.mean_latency_ms == 85.0
        finally:
            await consumer.stop()
            await ch.queue_delete(test_queue)
            await conn.close()

    asyncio.run(run())


@pytest.mark.integration
def test_fastapi_health_and_metrics_endpoints():
    async def publish_one(endpoint_id) -> None:
        conn = await aio_pika.connect_robust(_rabbitmq_url())
        try:
            ch = await conn.channel()
            await _publish_json(
                ch,
                app_main.TELEMETRY_QUEUE,
                {
                    "event_id": str(uuid4()),
                    "endpoint_id": str(endpoint_id),
                    "status_code": 200,
                    "latency_ms": 120,
                    "success": True,
                    "attempt": 1,
                    "timestamp": datetime.now(timezone.utc).isoformat(),
                },
            )
        finally:
            await conn.close()

    with TestClient(app_main.app) as client:
        health_res = client.get("/health")
        assert health_res.status_code == 200
        assert health_res.json() == {"status": "ok"}

        missing_res = client.get(f"/metrics/{uuid4()}")
        assert missing_res.status_code == 404

        endpoint_id = uuid4()
        asyncio.run(publish_one(endpoint_id))

        deadline = time.monotonic() + 5.0
        metrics_res = None
        while time.monotonic() < deadline:
            metrics_res = client.get(f"/metrics/{endpoint_id}")
            if metrics_res.status_code == 200:
                break
            time.sleep(0.05)

        assert metrics_res is not None
        assert metrics_res.status_code == 200
        body = metrics_res.json()
        assert body["endpoint_id"] == str(endpoint_id)
        assert body["sample_count"] == 1
        assert body["mean_latency_ms"] == 120.0
        assert body["error_rate"] == 0.0