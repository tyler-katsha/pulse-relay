import { useEffect, useState } from 'react';
import { Copy, Plus } from 'lucide-react';
import { relayApi } from '../api/client';
import type { WebhookEndpoint } from '../types';

export function Endpoints() {
    const [endpoints, setEndpoints] = useState<WebhookEndpoint[]>([]);
    const [targetUrl, setTargetUrl] = useState('');
    const [copiedId, setCopiedId] = useState<string | null>(null);
    const [error, setError] = useState<string | null>(null);

    const load = () => {
        relayApi.getEndpoints().then(setEndpoints).catch((e) => setError(e.message));
    };

    useEffect(load, []);

    const handleCreate = async (e: React.SubmitEvent<HTMLFormElement>) => {
        e.preventDefault();
        setError(null);
        try {
            const created = await relayApi.createEndpoint({ target_url: targetUrl });
            setEndpoints((prev) => [created, ...prev]);
            setTargetUrl('');
        } catch (err) {
            setError(err instanceof Error ? err.message : 'Failed to create endpoint.');
        }
    };

    const handleToggle = async (ep: WebhookEndpoint) => {
        try {
            const updated = await relayApi.toggleEndpoint(ep.public_id, !ep.active);
            setEndpoints((prev) =>
                prev.map((item) => (item.public_id === ep.public_id ? updated : item))
            );
        } catch (err) {
            setError(err instanceof Error ? err.message : 'Update failed.');
        }
    };

    const copySecret = (id: string, secret: string) => {
        navigator.clipboard.writeText(secret);
        setCopiedId(id);
        setTimeout(() => setCopiedId(null), 1500);
    };

    return (
        <div className="space-y-6">
            <div>
                <h1 className="text-2xl font-bold">Webhook Endpoints</h1>
                <p className="text-sm text-slate-400">
                    Register downstream target URLs and inspect HMAC-SHA256 signing secrets
                </p>
            </div>

            <form
                onSubmit={handleCreate}
                className="flex flex-col gap-3 rounded-xl border border-slate-800 bg-slate-900/60 p-4 sm:flex-row"
            >
                <input
                    type="url"
                    required
                    value={targetUrl}
                    onChange={(e) => setTargetUrl(e.target.value)}
                    placeholder="http://mock-receiver:9000/webhook"
                    className="flex-1 rounded-lg border border-slate-700 bg-slate-950 px-3.5 py-2 text-sm text-slate-100 focus:border-indigo-500 focus:outline-none"
                />
                <button
                    type="submit"
                    className="flex items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-500"
                >
                    <Plus className="h-4 w-4" />
                    Add Endpoint
                </button>
            </form>

            {error && <p className="text-xs text-rose-400">{error}</p>}

            <div className="space-y-3">
                {endpoints.map((ep) => (
                    <div
                        key={ep.public_id}
                        className="flex flex-col justify-between gap-4 rounded-xl border border-slate-800 bg-slate-900/60 p-4 sm:flex-row sm:items-center"
                    >
                        <div className="space-y-1">
                            <div className="flex items-center gap-2">
                <span
                    className={`h-2 w-2 rounded-full ${
                        ep.active ? 'bg-emerald-400' : 'bg-slate-600'
                    }`}
                />
                                <span className="font-mono text-sm font-medium text-slate-100">
                  {ep.target_url}
                </span>
                            </div>
                            <div className="flex items-center gap-3 text-xs text-slate-400">
                                <span className="font-mono">ID: {ep.public_id}</span>
                                <button
                                    onClick={() => copySecret(ep.public_id, ep.signing_secret)}
                                    className="inline-flex items-center gap-1 text-indigo-400 hover:underline"
                                >
                                    <Copy className="h-3 w-3" />
                                    {copiedId === ep.public_id ? 'Secret Copied' : 'Copy HMAC Secret'}
                                </button>
                            </div>
                        </div>

                        <button
                            onClick={() => handleToggle(ep)}
                            className={`rounded-lg border px-3 py-1.5 text-xs font-medium ${
                                ep.active
                                    ? 'border-slate-700 text-slate-300 hover:bg-slate-800'
                                    : 'border-emerald-500/40 bg-emerald-500/10 text-emerald-300'
                            }`}
                        >
                            {ep.active ? 'Pause' : 'Enable'}
                        </button>
                    </div>
                ))}
            </div>
        </div>
    );
}