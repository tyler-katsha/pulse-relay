import {
    Area,
    AreaChart,
    CartesianGrid,
    ResponsiveContainer,
    Tooltip,
    XAxis,
    YAxis,
} from 'recharts';
import type { DeliveryTelemetryMessage } from '../types';

interface LatencyChartProps {
    telemetry: DeliveryTelemetryMessage[];
}

export function LatencyChart({ telemetry }: LatencyChartProps) {
    // Reverse so newest points appear on the right
    const chartData = [...telemetry]
        .slice(0, 40)
        .reverse()
        .map((item) => ({
            time: new Date(item.delivered_at).toLocaleTimeString([], {
                hour12: false,
                minute: '2-digit',
                second: '2-digit',
            }),
            latency: item.latency_ms,
            status: item.status,
        }));

    return (
        <div className="rounded-xl border border-slate-800 bg-slate-900/60 p-5">
            <div className="mb-4 flex items-center justify-between">
                <div>
                    <h2 className="text-sm font-semibold text-slate-100">Delivery Latency (ms)</h2>
                    <p className="text-xs text-slate-400">Real-time rolling window (last 40 attempts)</p>
                </div>
                <span className="rounded-md bg-slate-800 px-2.5 py-1 text-xs text-slate-300">
          {telemetry.length > 0 ? `${telemetry[0].latency_ms} ms latest` : 'Waiting for events'}
        </span>
            </div>

            <div className="h-64 w-full">
                {chartData.length === 0 ? (
                    <div className="flex h-full items-center justify-center text-sm text-slate-500">
                        Fire a traffic burst in the Chaos Panel to see live telemetry.
                    </div>
                ) : (
                    <ResponsiveContainer width="100%" height="100%">
                        <AreaChart data={chartData}>
                            <defs>
                                <linearGradient id="latencyGrad" x1="0" y1="0" x2="0" y2="1">
                                    <stop offset="5%" stopColor="#6366f1" stopOpacity={0.35} />
                                    <stop offset="95%" stopColor="#6366f1" stopOpacity={0} />
                                </linearGradient>
                            </defs>
                            <CartesianGrid strokeDasharray="3 3" stroke="#1e293b" />
                            <XAxis dataKey="time" stroke="#64748b" fontSize={11} />
                            <YAxis stroke="#64748b" fontSize={11} unit="ms" />
                            <Tooltip
                                contentStyle={{
                                    backgroundColor: '#0f172a',
                                    borderColor: '#334155',
                                    borderRadius: '0.5rem',
                                    fontSize: '12px',
                                }}
                            />
                            <Area
                                type="monotone"
                                dataKey="latency"
                                stroke="#818cf8"
                                strokeWidth={2}
                                fill="url(#latencyGrad)"
                                isAnimationActive={false}
                            />
                        </AreaChart>
                    </ResponsiveContainer>
                )}
            </div>
        </div>
    );
}