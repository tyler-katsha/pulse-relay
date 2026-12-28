import { useEffect, useState } from 'react';
import { CheckCircle2, ShieldAlert } from 'lucide-react';
import { relayApi } from '../api/client';
import type { IncidentAlertMessage } from '../types';

interface IncidentsProps {
    liveAlerts: IncidentAlertMessage[];
}

export function Incidents({ liveAlerts }: IncidentsProps) {
    const [persisted, setPersisted] = useState<IncidentAlertMessage[]>([]);
    const [resolvedIds, setResolvedIds] = useState<Set<string>>(() => new Set());



    useEffect(() => {
        relayApi.getIncidents().then(setPersisted).catch(() => {});
    }, []);

    const merged = [...liveAlerts, ...persisted].filter((item, idx, arr) => arr.findIndex((x) => x.incident_id === item.incident_id) === idx);

    const handleResolve = async (incidentId: string) => {
        await relayApi.resolveIncident(incidentId);
        setResolvedIds((prev) => new Set(prev).add(incidentId));
        setPersisted((prev) =>
            prev.map((inc) =>
                inc.incident_id === incidentId ? { ...inc, resolved: true } : inc
            )
        );
    };

    return (
        <div className="space-y-6">
            <div>
                <h1 className="text-2xl font-bold">Anomaly Incidents</h1>
                <p className="text-sm text-slate-400">
                    Statistical latency and error-rate spikes flagged by the Python intelligence service
                </p>
            </div>

            {merged.length === 0 ? (
                <div className="rounded-xl border border-slate-800 bg-slate-900/60 p-10 text-center text-sm text-slate-500">
                    No anomalies detected. All endpoints operating within baseline thresholds.
                </div>
            ) : (
                <div className="space-y-3">
                    {merged.map((inc) => (
                        <div
                            key={inc.incident_id}
                            className="flex flex-col justify-between gap-4 rounded-xl border border-slate-800 bg-slate-900/60 p-4 sm:flex-row sm:items-center"
                        >
                            <div className="space-y-1">
                                <div className="flex items-center gap-2">
                                    <ShieldAlert
                                        className={`h-4 w-4 ${
                                            inc.severity === 'CRITICAL' ? 'text-rose-400' : 'text-amber-400'
                                        }`}
                                    />
                                    <span className="text-sm font-semibold text-slate-100">
                    {inc.anomaly_type}
                  </span>
                                    <span
                                        className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                                            inc.severity === 'CRITICAL'
                                                ? 'bg-rose-500/20 text-rose-300'
                                                : 'bg-amber-500/20 text-amber-300'
                                        }`}
                                    >
                    {inc.severity}
                  </span>
                                </div>
                                <p className="text-xs text-slate-300">{inc.summary}</p>
                                <p className="font-mono text-[11px] text-slate-400">
                                    Z-Score: {(inc.z_score ?? 0).toFixed(2)} • Observed: {(inc.observed_value ?? 0).toFixed(1)} •
                                    Baseline: {(inc.baseline_mean ?? 0).toFixed(1)} •{' '}
                                    {inc.detected_at ? new Date(inc.detected_at).toLocaleTimeString() : '—'}
                                </p>
                            </div>

                            {inc.resolved || resolvedIds.has(inc.incident_id) ? (
                                <span className="inline-flex items-center gap-1 text-xs font-medium text-emerald-400">
                  <CheckCircle2 className="h-4 w-4" /> Resolved
                </span>
                            ) : (
                                <button
                                    onClick={() => handleResolve(inc.incident_id)}
                                    className="rounded-lg border border-slate-700 px-3 py-1.5 text-xs font-medium text-slate-200 hover:bg-slate-800"
                                >
                                    Mark Resolved
                                </button>
                            )}
                        </div>
                    ))}
                </div>
            )}
        </div>
    );
}