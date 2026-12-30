import { useEffect, useState } from 'react';
import { RefreshCw, RotateCcw } from 'lucide-react';
import { relayApi } from '../api/client';
import { DlqModal } from '../components/DlqModal';
import type { EventLog } from '../types';

export function DeadLetterQueue() {
    const [events, setEvents] = useState<EventLog[]>([]);
    const [selected, setSelected] = useState<EventLog | null>(null);
    const [loading, setLoading] = useState(true);
    const [replaying, setReplaying] = useState(false);

    const load = async () => {
        setLoading(true);
        try {
            const data = await relayApi.getDlqEvents();
            setEvents(data);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        let cancelled = false;

        async function fetchDlq() {
            try {
                const data = await relayApi.getDlqEvents();
                if (!cancelled) {
                    setEvents(data);
                }
            } finally {
                if (!cancelled) {
                    setLoading(false);
                }
            }
        }

        fetchDlq();
        return () => {
            cancelled = true;
        };
    }, []);

    const handleReplayOne = async (eventId: string) => {
        setReplaying(true);
        try {
            await relayApi.replayEvent(eventId);
            setEvents((prev) => prev.filter((e) => e.event_id !== eventId));
            setSelected(null);
        } finally {
            setReplaying(false);
        }
    };

    const handleReplayAll = async () => {
        setReplaying(true);
        try {
            await relayApi.replayAllDlq();
            setEvents([]);
        } finally {
            setReplaying(false);
        }
    };

    return (
        <div className="space-y-6">
            <div className="flex flex-wrap items-center justify-between gap-4">
                <div>
                    <h1 className="text-2xl font-bold">Dead Letter Queue</h1>
                    <p className="text-sm text-slate-400">
                        Events that exhausted all RabbitMQ retry attempts
                    </p>
                </div>

                <div className="flex items-center gap-2">
                    <button
                        onClick={load}
                        disabled={loading}
                        className="flex items-center gap-1.5 rounded-lg border border-slate-700 px-3 py-2 text-xs font-medium text-slate-300 hover:bg-slate-800"
                    >
                        <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
                        Refresh
                    </button>
                    <button
                        onClick={handleReplayAll}
                        disabled={replaying || events.length === 0}
                        className="flex items-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-500 disabled:opacity-50"
                    >
                        <RotateCcw className="h-3.5 w-3.5" />
                        Replay All ({events.length})
                    </button>
                </div>
            </div>

            <div className="overflow-hidden rounded-xl border border-slate-800 bg-slate-900/60">
                <table className="w-full text-left text-xs">
                    <thead className="border-b border-slate-800 bg-slate-950/60 text-slate-400 uppercase">
                    <tr>
                        <th className="px-4 py-3">Event ID</th>
                        <th className="px-4 py-3">Type</th>
                        <th className="px-4 py-3">Last HTTP</th>
                        <th className="px-4 py-3">Attempts</th>
                        <th className="px-4 py-3">Failed At</th>
                        <th className="px-4 py-3 text-right">Action</th>
                    </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-800/70">
                    {events.length === 0 ? (
                        <tr>
                            <td colSpan={6} className="px-4 py-10 text-center text-slate-500">
                                Dead Letter Queue is clean. Zero failed events.
                            </td>
                        </tr>
                    ) : (
                        events.map((ev) => (
                            <tr key={ev.event_id} className="hover:bg-slate-800/30">
                                <td className="px-4 py-3 font-mono text-slate-300">{ev.event_id.slice(0, 12)}...</td>
                                <td className="px-4 py-3 font-mono text-indigo-300">{ev.event_type}</td>
                                <td className="px-4 py-3 font-mono text-rose-400">
                                    {ev.last_http_status ?? 'TIMEOUT'}
                                </td>
                                <td className="px-4 py-3 text-slate-300">{ev.attempt_count}</td>
                                <td className="px-4 py-3 text-slate-400">
                                    {new Date(ev.updated_at).toLocaleString()}
                                </td>
                                <td className="px-4 py-3 text-right">
                                    <button
                                        onClick={() => setSelected(ev)}
                                        className="rounded-md border border-slate-700 px-2.5 py-1 text-xs text-slate-200 hover:bg-slate-800"
                                    >
                                        Inspect
                                    </button>
                                </td>
                            </tr>
                        ))
                    )}
                    </tbody>
                </table>
            </div>

            <DlqModal
                event={selected}
                onClose={() => setSelected(null)}
                onReplay={handleReplayOne}
                replaying={replaying}
            />
        </div>
    );
}