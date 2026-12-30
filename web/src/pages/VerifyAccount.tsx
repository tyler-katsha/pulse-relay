import { useEffect, useRef } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Loader2, Zap } from 'lucide-react';
import { authApi } from '../api/client';
import { useAuth } from '../context/AuthContext';

export function VerifyAccount() {
    const [searchParams] = useSearchParams();
    const navigate = useNavigate();
    const { applyAuthResponse } = useAuth();
    const hasVerified = useRef(false);

    useEffect(() => {
        if (hasVerified.current) return;
        hasVerified.current = true;

        const token = searchParams.get('token');
        if (!token) {
            navigate('/verify-failed', {
                replace: true,
                state: { reason: 'Missing verification token in link.' },
            });
            return;
        }

        authApi
            .verifyAccount(token)
            .then((res) => {
                if (res && res.access_token && res.refresh_token && res.family_id) {
                    applyAuthResponse(res);
                    navigate('/', { replace: true });
                } else {
                    // Account is verified, but no JWT was issued by /verify
                    navigate('/login?verified=true', { replace: true });
                }
            })
            .catch((err) => {
                navigate('/verify-failed', {
                    replace: true,
                    state: {
                        reason:
                            err instanceof Error
                                ? err.message
                                : 'Verification link is invalid or has expired.',
                    },
                });
            });
    }, [searchParams, navigate, applyAuthResponse]);

    return (
        <div className="flex min-h-screen items-center justify-center bg-slate-950 px-4 text-slate-100">
            <div className="w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900/70 p-8 text-center shadow-xl">
                <div className="mx-auto mb-4 flex h-11 w-11 items-center justify-center rounded-xl bg-indigo-600">
                    <Zap className="h-5 w-5 text-white" />
                </div>
                <Loader2 className="mx-auto mb-3 h-7 w-7 animate-spin text-indigo-400" />
                <h1 className="text-lg font-bold">Verifying your account...</h1>
                <p className="mt-1 text-xs text-slate-400">
                    Please wait while we confirm your verification token.
                </p>
            </div>
        </div>
    );
}