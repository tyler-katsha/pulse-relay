import type { DeliveryTelemetryMessage } from '../types';

interface EventStreamTableProps {
    items: DeliveryTelemetryMessage[];
}

const statusStyles: Record<DeliveryTelemetryMessage['status'], string> = {
    DELIVERED: 'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
    RETRYING: 'bg-amber-500/15 text-amber-400 border-amber-500/30',
    FAILED: 'bg-rose-500/15 text-rose-400 border-rose-500/30',
};

export function EventStreamTable({ items }: EventStreamTableProps) {
    return (
        <div className="rounded-xl border border-slate-800 bg-slate-900/60 overflow-hidden">
            <div className="border-b border-slate-800 px-5 py-3.5 flex items-center justify-between">
                <h2 className="text-sm font-semibold text-slate-100">Live Delivery Stream</h2>
                <span className="text-xs text-slate-400">{items.length} recent attempts</span>
            </div>

            <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                    <thead className="border-b border-slate-800 bg-slate-950/60 text-slate-400 uppercase tracking-wider">
                    <tr>
                        <th className="px-4 py-3">Time</th>
                        <th className="px-4 py-3">Event ID</th>
                        <th className="px-4 py-3">Status</th>
                        <th className="px-4 py-3">HTTP</th>
                        <th className="px-4 py-3">Attempt</th>
                        <th className="px-4 py-3 text-right">Latency</th>
                    </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-800/70">
                    {items.length === 0 ? (
                        <tr>
                            <td colSpan={6} className="px-4 py-8 text-center text-slate-500">
                                No delivery events received yet.
                            </td>
                        </tr>
                    ) : (
                        items.slice(0, 25).map((item, idx) => (
                            <tr key={`${item.event_id}-${item.attempt_number}-${idx}`} className="hover:bg-slate-800/30">
                                <td className="px-4 py-2.5 font-mono text-slate-400">
                                    {new Date(item.delivered_at).toLocaleTimeString([], { hour12: false })}
                                </td>
                                <td className="px-4 py-2.5 font-mono text-slate-300">
                                    {item.event_id.slice(0, 8)}...
                                </td>
                                <td className="px-4 py-2.5">
                    <span
                        className={`inline-flex rounded-full border px-2 py-0.5 text-[11px] font-medium ${
                            statusStyles[item.status]
                        }`}
                    >
                      {item.status}
                    </span>
                                </td>
                                <td className="px-4 py-2.5 font-mono text-slate-300">
                                    {item.http_status_code || 'TIMEOUT'}
                                </td>
                                <td className="px-4 py-2.5 text-slate-300">#{item.attempt_number}</td>
                                <td className="px-4 py-2.5 text-right font-mono text-slate-200">
                                    {item.latency_ms} ms
                                </td>
                            </tr>
                        ))
                    )}
                    </tbody>
                </table>
            </div>
        </div>
    );
}