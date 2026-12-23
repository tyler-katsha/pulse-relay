import { useState } from 'react';
import { Flame, Play } from 'lucide-react';
import { relayApi } from '../api/client';
import type { WebhookEndpoint } from '../types';

interface ChaosPanelProps {
    endpoints: WebhookEndpoint[];
}

export function ChaosPanel({ endpoints }: ChaosPanelProps) {
    const [selectedEndpoint, setSelectedEndpoint] = useState(endpoints[0]?.public_id ?? '');
    const [errorRate, setErrorRate] = useState(0);
    const [latencyMs, setLatencyMs] = useState(50);
    const [burstCount, setBurstCount] = useState(100);
    const [busy, setBusy] = useState(false);
    const [statusMsg, setStatusMsg] = useState<string | null>(null);

    const effectiveEndpoint = selectedEndpoint || endpoints[0]?.public_id || '';

    const applyChaos = async (nextError: number, nextLatency: number) => {
        setErrorRate(nextError);
        setLatencyMs(nextLatency);
        try {
            await relayApi.updateChaos(nextError, nextLatency);
            setStatusMsg(`Receiver set to ${nextError}% errors, ${nextLatency}ms delay.`);
        } catch (err) {
            setStatusMsg(err instanceof Error ? err.message : 'Failed to update chaos settings.');
        }
    };

    const handleBurst = async () => {
        if (!effectiveEndpoint) {
            setStatusMsg('Create a webhook endpoint first.');
            return;
        }
        setBusy(true);
        setStatusMsg(null);
        try {
            const res = await relayApi.triggerBurst({
                endpoint_id: effectiveEndpoint,
                burst_count: burstCount,
            });
            setStatusMsg(`Queued ${res.queued} events into Go gateway.`);
        } catch (err) {
            setStatusMsg(err instanceof Error ? err.message : 'Burst failed.');
        } finally {
            setBusy(false);
        }
    };

    return (
        <div className="rounded-xl border border-slate-800 bg-slate-900/60 p-5 flex flex-col justify-between">
            <div className="space-y-4">
                <div className="flex items-center gap-2">
                    <Flame className="h-4 w-4 text-amber-400" />
                    <h2 className="text-sm font-semibold text-slate-100">Chaos Simulator</h2>
                </div>

                <div>
                    <label className="mb-1 block text-xs text-slate-400">Target Endpoint</label>
                    <select
                        value={effectiveEndpoint}
                        onChange={(e) => setSelectedEndpoint(e.target.value)}
                        className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200 focus:border-indigo-500 focus:outline-none"
                    >
                        {endpoints.length === 0 && <option value="">No endpoints registered</option>}
                        {endpoints.map((ep) => (
                            <option key={ep.public_id} value={ep.public_id}>
                                {ep.target_url}
                            </option>
                        ))}
                    </select>
                </div>

                <div>
                    <div className="mb-1 flex justify-between text-xs">
                        <span className="text-slate-400">Inject 500 Error Rate</span>
                        <span className="font-mono text-rose-400">{errorRate}%</span>
                    </div>
                    <input
                        type="range"
                        min={0}
                        max={100}
                        step={10}
                        value={errorRate}
                        onChange={(e) => applyChaos(Number(e.target.value), latencyMs)}
                        className="w-full accent-rose-500"
                    />
                </div>

                <div>
                    <div className="mb-1 flex justify-between text-xs">
                        <span className="text-slate-400">Artificial Latency</span>
                        <span className="font-mono text-amber-400">{latencyMs} ms</span>
                    </div>
                    <input
                        type="range"
                        min={0}
                        max={3000}
                        step={100}
                        value={latencyMs}
                        onChange={(e) => applyChaos(errorRate, Number(e.target.value))}
                        className="w-full accent-amber-500"
                    />
                </div>

                <div>
                    <label className="mb-1 block text-xs text-slate-400">Event Burst Size</label>
                    <div className="grid grid-cols-3 gap-2">
                        {[50, 200, 500].map((count) => (
                            <button
                                key={count}
                                type="button"
                                onClick={() => setBurstCount(count)}
                                className={`rounded-lg border py-1.5 text-xs font-medium transition ${
                                    burstCount === count
                                        ? 'border-indigo-500 bg-indigo-600/20 text-indigo-300'
                                        : 'border-slate-700 bg-slate-950 text-slate-400 hover:border-slate-600'
                                }`}
                            >
                                {count} events
                            </button>
                        ))}
                    </div>
                </div>
            </div>

            <div className="mt-5 space-y-2">
                <button
                    onClick={handleBurst}
                    disabled={busy || !effectiveEndpoint}
                    className="flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-indigo-500 disabled:opacity-50"
                >
                    <Play className="h-4 w-4" />
                    {busy ? 'Sending Burst...' : `Send ${burstCount} Events`}
                </button>

                {statusMsg && <p className="text-center text-xs text-slate-400">{statusMsg}</p>}
            </div>
        </div>
    );
}