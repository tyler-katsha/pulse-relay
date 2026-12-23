import { useEffect, useState } from 'react';
import { AlertTriangle, CheckCircle2, Clock, RefreshCw } from 'lucide-react';
import { relayApi } from '../api/client';
import { ChaosPanel } from '../components/ChaosPanel';
import { EventStreamTable } from '../components/EventStreamTable';
import { LatencyChart } from '../components/LatencyChart';
import type {
    DeliveryTelemetryMessage,
    IncidentAlertMessage,
    WebhookEndpoint,
} from '../types';

interface DashboardProps {
    telemetry: DeliveryTelemetryMessage[];
    liveAlerts: IncidentAlertMessage[];
}

export function Dashboard({ telemetry, liveAlerts }: DashboardProps) {
    const [endpoints, setEndpoints] = useState<WebhookEndpoint[]>([]);

    useEffect(() => {
        relayApi.getEndpoints().then(setEndpoints).catch(() => {});
    }, []);

    const total = telemetry.length;
    const delivered = telemetry.filter((t) => t.status === 'DELIVERED').length;
    const retrying = telemetry.filter((t) => t.status === 'RETRYING').length;
    const successRate = total > 0 ? ((delivered / total) * 100).toFixed(1) : '100.0';
    const avgLatency =
        total > 0 ? Math.round(telemetry.reduce((acc, t) => acc + t.latency_ms, 0) / total) : 0;

    return (
        <div className="space-y-6">
            <div>
                <h1 className="text-2xl font-bold">Mission Control</h1>
                <p className="text-sm text-slate-400">
                    Live webhook ingestion, RabbitMQ retries, and Python anomaly alerts
                </p>
            </div>

            {liveAlerts[0] && (
                <div className="flex items-center justify-between rounded-xl border border-rose-500/40 bg-rose-500/10 px-4 py-3 text-sm text-rose-200">
                    <div className="flex items-center gap-3">
                        <AlertTriangle className="h-5 w-5 text-rose-400 shrink-0" />
                        <div>
                            <span className="font-semibold">{liveAlerts[0].anomaly_type}:</span>{' '}
                            {liveAlerts[0].summary} (Z-score: {liveAlerts[0].z_score.toFixed(2)})
                        </div>
                    </div>
                    <span className="rounded bg-rose-500/20 px-2 py-0.5 text-xs font-bold text-rose-300">
            {liveAlerts[0].severity}
          </span>
                </div>
            )}

            {/* KPI Cards */}
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                <KpiCard
                    label="Success Rate"
                    value={`${successRate}%`}
                    icon={<CheckCircle2 className="h-4 w-4 text-emerald-400" />}
                />
                <KpiCard
                    label="Avg Latency"
                    value={`${avgLatency} ms`}
                    icon={<Clock className="h-4 w-4 text-indigo-400" />}
                />
                <KpiCard
                    label="In Retry Loop"
                    value={String(retrying)}
                    icon={<RefreshCw className="h-4 w-4 text-amber-400" />}
                />
                <KpiCard
                    label="Live Alerts"
                    value={String(liveAlerts.length)}
                    icon={<AlertTriangle className="h-4 w-4 text-rose-400" />}
                />
            </div>

            <div className="grid gap-6 lg:grid-cols-3">
                <div className="lg:col-span-2">
                    <LatencyChart telemetry={telemetry} />
                </div>
                <ChaosPanel endpoints={endpoints} />
            </div>

            <EventStreamTable items={telemetry} />
        </div>
    );
}

function KpiCard({
                     label,
                     value,
                     icon,
                 }: {
    label: string;
    value: string;
    icon: React.ReactNode;
}) {
    return (
        <div className="rounded-xl border border-slate-800 bg-slate-900/60 p-4">
            <div className="flex items-center justify-between">
                <span className="text-xs text-slate-400">{label}</span>
                {icon}
            </div>
            <p className="mt-2 text-2xl font-bold font-mono text-slate-100">{value}</p>
        </div>
    );
}