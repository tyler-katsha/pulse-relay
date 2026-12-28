import statistics
import time
from collections import deque
from dataclasses import dataclass, field
from typing import Optional
from uuid import UUID

from schemas import (
    AnomalyType,
    DeliveryStatus,
    DeliveryTelemetryMessage,
    EndpointStatsSnapshot,
    IncidentAlertMessage,
    Severity,
)


@dataclass
class _EndpointWindow:
    latencies: deque[int]
    failures: deque[int]
    last_alerted: dict[AnomalyType, float] = field(default_factory=dict)


class AnomalyDetector:
    def __init__(
            self,
            window_size: int = 50,
            min_samples: int = 10,
            latency_z_warning: float = 2.5,
            latency_z_critical: float = 3.5,
            min_latency_delta_ms: float = 50.0,
            error_rate_warning: float = 0.25,
            error_rate_critical: float = 0.50,
            cooldown_seconds: float = 30.0,
    ) -> None:
        self.window_size = window_size
        self.min_samples = min_samples
        self.latency_z_warning = latency_z_warning
        self.latency_z_critical = latency_z_critical
        self.min_latency_delta_ms = min_latency_delta_ms
        self.error_rate_warning = error_rate_warning
        self.error_rate_critical = error_rate_critical
        self.cooldown_seconds = cooldown_seconds
        self._windows: dict[UUID, _EndpointWindow] = {}

    def _get_window(self, endpoint_id: UUID) -> _EndpointWindow:
        win = self._windows.get(endpoint_id)
        if win is None:
            win = _EndpointWindow(
                latencies=deque(maxlen=self.window_size),
                failures=deque(maxlen=self.window_size),
            )
            self._windows[endpoint_id] = win
        return win

    def _can_alert(self, win: _EndpointWindow, anomaly_type: AnomalyType, now: float) -> bool:
        last = win.last_alerted.get(anomaly_type)
        if last is not None and (now - last) < self.cooldown_seconds:
            return False
        win.last_alerted[anomaly_type] = now
        return True

    def evaluate(self, msg: DeliveryTelemetryMessage) -> list[IncidentAlertMessage]:
        win = self._get_window(msg.endpoint_id)
        alerts: list[IncidentAlertMessage] = []
        now = time.monotonic()

        # 1. Latency spike check against existing baseline BEFORE appending the new sample
        if len(win.latencies) >= self.min_samples:
            baseline_mean = statistics.mean(win.latencies)
            # Floor stdev so steady synthetic sink latencies (e.g. 50ms) don't divide by zero
            baseline_std = max(statistics.pstdev(win.latencies), 5.0)
            delta = msg.latency_ms - baseline_mean
            z_score = delta / baseline_std

            if z_score >= self.latency_z_warning and delta >= self.min_latency_delta_ms:
                if self._can_alert(win, AnomalyType.LATENCY_SPIKE, now):
                    severity = (
                        Severity.CRITICAL
                        if z_score >= self.latency_z_critical
                        else Severity.WARNING
                    )
                    alerts.append(
                        IncidentAlertMessage(
                            tenant_id=msg.tenant_id,
                            endpoint_id=msg.endpoint_id,
                            anomaly_type=AnomalyType.LATENCY_SPIKE,
                            severity=severity,
                            z_score=round(z_score, 2),
                            observed_value=float(msg.latency_ms),
                            baseline_mean=round(baseline_mean, 2),
                            summary=(
                                f"Latency spiked to {msg.latency_ms}ms "
                                f"(baseline {baseline_mean:.1f}ms, z={z_score:.2f})"
                            ),
                        )
                    )

        # Record sample into rolling windows
        win.latencies.append(msg.latency_ms)
        is_failure = 1 if msg.status != DeliveryStatus.DELIVERED else 0
        win.failures.append(is_failure)

        # 2. Rolling error-rate spike check
        if len(win.failures) >= self.min_samples:
            error_rate = sum(win.failures) / len(win.failures)
            if error_rate >= self.error_rate_warning:
                if self._can_alert(win, AnomalyType.ERROR_RATE_SPIKE, now):
                    severity = (
                        Severity.CRITICAL
                        if error_rate >= self.error_rate_critical
                        else Severity.WARNING
                    )
                    alerts.append(
                        IncidentAlertMessage(
                            tenant_id=msg.tenant_id,
                            endpoint_id=msg.endpoint_id,
                            anomaly_type=AnomalyType.ERROR_RATE_SPIKE,
                            severity=severity,
                            z_score=round(error_rate / max(self.error_rate_warning, 0.01), 2),
                            observed_value=round(error_rate * 100, 1),
                            baseline_mean=0.0,
                            summary=(
                                f"Error rate reached {error_rate * 100:.1f}% "
                                f"over last {len(win.failures)} attempts"
                            ),
                        )
                    )

        return alerts

    def get_snapshot(self, endpoint_id: UUID) -> Optional[EndpointStatsSnapshot]:
        win = self._windows.get(endpoint_id)
        if win is None or len(win.latencies) == 0:
            return None

        return EndpointStatsSnapshot(
            endpoint_id=endpoint_id,
            sample_count=len(win.latencies),
            mean_latency_ms=round(statistics.mean(win.latencies), 2),
            error_rate=round(sum(win.failures) / len(win.failures), 4),
        )