import { RotateCcw, X } from 'lucide-react';
import type { EventLog } from '../types';

interface DlqModalProps {
    event: EventLog | null;
    onClose: () => void;
    onReplay: (eventId: string) => Promise<void>;
    replaying: boolean;
}

export function DlqModal({ event, onClose, onReplay, replaying }: DlqModalProps) {
    if (!event) return null;

    return (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
            <div className="w-full max-w-2xl rounded-xl border border-slate-700 bg-slate-900 shadow-2xl">
                <div className="flex items-center justify-between border-b border-slate-800 px-5 py-4">
                    <div>
                        <h3 className="text-sm font-semibold text-slate-100">DLQ Payload Inspector</h3>
                        <p className="font-mono text-xs text-slate-400">{event.event_id}</p>
                    </div>
                    <button onClick={onClose} className="rounded p-1 text-slate-400 hover:bg-slate-800">
                        <X className="h-4 w-4" />
                    </button>
                </div>

                <div className="space-y-4 p-5 text-xs">
                    <div className="grid grid-cols-2 gap-3 rounded-lg bg-slate-950 p-3">
                        <div>
                            <span className="text-slate-400">Event Type:</span>{' '}
                            <span className="font-mono text-indigo-300">{event.event_type}</span>
                        </div>
                        <div>
                            <span className="text-slate-400">Last HTTP Status:</span>{' '}
                            <span className="font-mono text-rose-400">{event.last_http_status ?? 'TIMEOUT'}</span>
                        </div>
                        <div>
                            <span className="text-slate-400">Attempts:</span>{' '}
                            <span className="text-slate-200">{event.attempt_count}</span>
                        </div>
                        <div>
                            <span className="text-slate-400">Idempotency Key:</span>{' '}
                            <span className="font-mono text-slate-300">{event.idempotency_key}</span>
                        </div>
                    </div>

                    <div>
                        <p className="mb-1.5 font-medium text-slate-300">JSON Payload</p>
                        <pre className="max-h-72 overflow-auto rounded-lg border border-slate-800 bg-slate-950 p-4 font-mono text-xs text-emerald-300">
              {JSON.stringify(event.payload, null, 2)}
            </pre>
                    </div>
                </div>

                <div className="flex justify-end gap-2 border-t border-slate-800 px-5 py-3.5">
                    <button
                        onClick={onClose}
                        className="rounded-lg border border-slate-700 px-4 py-2 text-xs font-medium text-slate-300 hover:bg-slate-800"
                    >
                        Close
                    </button>
                    <button
                        onClick={() => onReplay(event.event_id)}
                        disabled={replaying}
                        className="flex items-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-500 disabled:opacity-50"
                    >
                        <RotateCcw className="h-3.5 w-3.5" />
                        {replaying ? 'Replaying...' : 'Replay Event'}
                    </button>
                </div>
            </div>
        </div>
    );
}