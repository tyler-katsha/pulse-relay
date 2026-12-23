import { useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { CheckCircle2, Loader2, Mail, XCircle } from 'lucide-react';
import { authApi } from '../api/client';

interface LocationState {
    reason?: string;
}

export function VerifyFailed() {
    const location = useLocation();
    const state = (location.state as LocationState | null) ?? {};
    const reason =
        state.reason || 'This verification link is invalid, already used, or has expired.';

    const [email, setEmail] = useState(
        () => sessionStorage.getItem('pr_pending_verify_email') ?? ''
    );
    const [sending, setSending] = useState(false);
    const [sentMessage, setSentMessage] = useState<string | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [cooldown, setCooldown] = useState(0);

    useEffect(() => {
        if (cooldown <= 0) return;
        const timer = window.setInterval(() => {
            setCooldown((prev) => (prev <= 1 ? 0 : prev - 1));
        }, 1000);
        return () => window.clearInterval(timer);
    }, [cooldown]);

    const handleResend = async (e: FormEvent) => {
        e.preventDefault();
        if (!email.trim() || sending || cooldown > 0) return;

        setSending(true);
        setError(null);
        setSentMessage(null);

        try {
            const res = await authApi.resendVerification(email.trim());
            setSentMessage(
                res?.message ?? 'A new verification link has been sent. Check your inbox.'
            );
            setCooldown(60);
        } catch (err) {
            setError(
                err instanceof Error ? err.message : 'Failed to resend verification email.'
            );
        } finally {
            setSending(false);
        }
    };

    return (
        <div className="flex min-h-screen items-center justify-center bg-slate-950 px-4 text-slate-100">
            <div className="w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900/70 p-8 text-center shadow-xl">
                <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-rose-500/15">
                    <XCircle className="h-6 w-6 text-rose-400" />
                </div>

                <h1 className="text-xl font-bold text-slate-100">Verification Failed</h1>
                <p className="mt-2 text-sm text-slate-400">{reason}</p>

                {/* Resend Verification Form */}
                <form onSubmit={handleResend} className="mt-6 space-y-3 text-left">
                    <label className="block text-xs font-medium text-slate-300">
                        Resend verification link
                    </label>
                    <input
                        type="email"
                        required
                        value={email}
                        onChange={(e) => setEmail(e.target.value)}
                        placeholder="you@example.com"
                        className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-slate-100 placeholder-slate-500 focus:border-indigo-500 focus:outline-none"
                    />

                    {sentMessage && (
                        <div className="flex items-start gap-2 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-xs text-emerald-300">
                            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
                            <span>{sentMessage}</span>
                        </div>
                    )}

                    {error && (
                        <div className="rounded-lg border border-rose-500/30 bg-rose-500/10 p-3 text-xs text-rose-300">
                            {error}
                        </div>
                    )}

                    <button
                        type="submit"
                        disabled={sending || cooldown > 0 || !email.trim()}
                        className="flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 py-2.5 text-sm font-semibold text-white transition hover:bg-indigo-500 disabled:cursor-not-allowed disabled:opacity-50"
                    >
                        {sending ? (
                            <>
                                <Loader2 className="h-4 w-4 animate-spin" />
                                Sending...
                            </>
                        ) : cooldown > 0 ? (
                            `Resend available in ${cooldown}s`
                        ) : (
                            <>
                                <Mail className="h-4 w-4" />
                                Resend Verification Email
                            </>
                        )}
                    </button>
                </form>

                <div className="mt-4 flex flex-col gap-2.5 border-t border-slate-800 pt-4">
                    <Link
                        to="/login"
                        className="w-full rounded-lg border border-slate-700 py-2.5 text-sm font-medium text-slate-300 transition hover:bg-slate-800"
                    >
                        Back to Login
                    </Link>
                </div>
            </div>
        </div>
    );
}