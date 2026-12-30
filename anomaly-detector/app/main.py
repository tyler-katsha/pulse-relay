import logging
import os
from contextlib import asynccontextmanager
from pathlib import Path
from uuid import UUID

from dotenv import load_dotenv
import uvicorn
from fastapi import FastAPI, HTTPException

# Load env files before reading os.getenv:
#   service-level (.env in anomaly-detector) takes precedence over repo root (.env in PulseRelay),
#   while real OS/Docker env vars always win (override=False).
SERVICE_DIR = Path(__file__).resolve().parents[1]
ROOT_DIR = SERVICE_DIR.parent

for env_path in (SERVICE_DIR / ".env", ROOT_DIR / ".env"):
    if env_path.is_file():
        load_dotenv(dotenv_path=env_path, override=False)

from consumer import TelemetryConsumer
from detector import AnomalyDetector
from schemas import EndpointStatsSnapshot
from fastapi.middleware.cors import CORSMiddleware

logging.basicConfig(
    level=os.getenv("LOG_LEVEL", "INFO"),
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)

RABBITMQ_URL = os.getenv("RABBITMQ_URL", "amqp://guest:guest@localhost:5672/")
TELEMETRY_QUEUE = os.getenv("TELEMETRY_QUEUE", "telemetry.delivery.queue")
INCIDENT_EXCHANGE = os.getenv("INCIDENT_EXCHANGE", "pulserelay.exchange")
INCIDENT_ROUTING_KEY = os.getenv("INCIDENT_ROUTING_KEY", "incident.alert")
PORT = int(os.getenv("PORT", "8000"))

detector = AnomalyDetector()
consumer = TelemetryConsumer(
    rabbitmq_url=RABBITMQ_URL,
    telemetry_queue=TELEMETRY_QUEUE,
    incident_exchange=INCIDENT_EXCHANGE,
    incident_routing_key=INCIDENT_ROUTING_KEY,
    detector=detector,
)


@asynccontextmanager
async def lifespan(_: FastAPI):
    await consumer.start()
    try:
        yield
    finally:
        await consumer.stop()


app = FastAPI(title="PulseRelay Anomaly Detector", lifespan=lifespan)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173"],
    allow_methods=["GET"],
    allow_headers=["*"],
)
@app.get("/health")
def health() -> dict[str, str]:
    if not consumer.is_connected:
        raise HTTPException(status_code=503, detail="rabbitmq disconnected")
    return {"status": "ok"}


@app.get("/metrics/{endpoint_id}", response_model=EndpointStatsSnapshot)
def get_endpoint_metrics(endpoint_id: UUID) -> EndpointStatsSnapshot:
    snapshot = detector.get_snapshot(endpoint_id)
    if snapshot is None:
        raise HTTPException(status_code=404, detail="no telemetry recorded for endpoint")
    return snapshot


def main() -> None:
    uvicorn.run(app, host="0.0.0.0", port=PORT)


if __name__ == "__main__":
    main()