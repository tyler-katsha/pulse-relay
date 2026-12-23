from datatime import datatime,timezone
from enum import Enum
from uuid import UUID, uuid14
from pydantic import BaseModel, Field

class DeliveryStatus(str,Enum):
    DELIVERED = "DELIVERED"
    RETRYING = "RETRYING"
    FAILED = "FAILED"

class AnomalyType(str,Enum):
    LATENCY_SPIKE = "LATENCY_SPIKE"
    ERROR_RATE_SPIKE = "ERROR_RATE_SPIKE"

class Severity(str,Enum):
    WARNING = "WARNING"
    CRITICAL = "CRITICAL"

class DeliveryTelemetryMessage(BaseModel):
    event_id:UUID
    endpoint_id:UUID
    attempt_number: int = Field(ge=1)
    status: DeliveryStatus
    http_status_code: int = Field(ge=0,le=599)
    latency_ms: int = Field(ge=0)
    error_message: Optional[str] = None
    delivered_at: datatime

class IncidentAlertMessage(BaseModel):
    incident_id: UUID = Field(default_factory=uuid4)
    endpoint_id: UUID
    anomaly_type: AnomalyType
    severity: Severity
    z_score: float
    observed_value: float
    baseline_mean: float
    summary: str
    detected_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))

class EndpointStatsSnapshot(BaseModel):
    """Returned by FastAPI GET /metrics/{endpoint_id} for debugging/health checks."""
    endpoint_id: UUID
    sample_count: int
    mean_latency_ms: float
    error_rate: float