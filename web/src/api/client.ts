import type {
    AuthResponse, AuthTokenResponse,
    ChaosConfig,
    CreateEndpointRequest,
    EventLog,
    IncidentAlertMessage,
    LoginRequest,
    RegisterRequest,
    WebhookEndpoint,
} from '../types';
import {authStorage} from "./authStorage";

const SPRING_API = import.meta.env.VITE_SPRING_API_URL || 'http://localhost:8080';
const GO_API = import.meta.env.VITE_GO_API_URL || 'http://localhost:8081';
// Shared promise so concurrent 401s only trigger ONE token rotation
let refreshInFlight: Promise<string> | null = null;

async function performTokenRefresh(): Promise<string> {
    const refreshToken = authStorage.getRefreshToken();
    if (!refreshToken) {
        throw new Error('No refresh token available');
    }

    const res = await fetch(`${SPRING_API}/api/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(refreshToken),
    });

    if (!res.ok) {
        throw new Error(`Refresh failed (${res.status})`);
    }

    const data: AuthTokenResponse = await res.json();
    authStorage.setTokens(data);
    return data.accessToken;
}

function refreshAccessToken(): Promise<string> {
    if (!refreshInFlight) {
        refreshInFlight = performTokenRefresh().finally(() => {
            refreshInFlight = null;
        });
    }
    return refreshInFlight;
}

function forceLogout(): never {
    authStorage.clear();
    if (!window.location.pathname.startsWith('/login')) {
        window.location.href = '/login';
    }
    throw new Error('Session expired. Please sign in again.');
}

async function request<T>(
    baseUrl: string,
    path: string,
    options: RequestInit = {},
    allowRefresh = true
): Promise<T> {
    const buildHeaders = (token: string | null) => {
        const headers = new Headers(options.headers);
        if (!headers.has('Content-Type') && options.body) {
            headers.set('Content-Type', 'application/json');
        }
        if (token) {
            headers.set('Authorization', `Bearer ${token}`);
        }
        return headers;
    };

    let res = await fetch(`${baseUrl}${path}`, {
        ...options,
        headers: buildHeaders(authStorage.getAccessToken()),
    });

    // Intercept expired access token (15m) -> rotate -> retry original request once
    if (res.status === 401 && allowRefresh) {
        try {
            const newAccessToken = await refreshAccessToken();
            res = await fetch(`${baseUrl}${path}`, {
                ...options,
                headers: buildHeaders(newAccessToken),
            });
        } catch {
            forceLogout();
        }
    }

    if (res.status === 401) {
        forceLogout();
    }

    if (!res.ok) {
        const errBody = await res.json().catch(() => ({}));
        throw new Error(errBody.message || errBody.error || `Request failed (${res.status})`);
    }

    if (res.status === 204) return undefined as T;
    return res.json();
}

const springRequest = <T,>(path: string, options?: RequestInit, allowRefresh = true) => request<T>(SPRING_API, path, options, allowRefresh);

const goRequest = <T,>(path: string, options?: RequestInit) => request<T>(GO_API, path, options, true);

// --- Spring Boot Auth Endpoints (allowRefresh = false to prevent loops) ---
export const authApi = {
    login: (body: LoginRequest) =>
        springRequest<AuthResponse>(
            '/api/auth/login',
            { method: 'POST', body: JSON.stringify(body) },
            false
        ),

    register: (body: RegisterRequest) =>
        springRequest<AuthResponse | { message: string }>(
            '/api/auth/register',
            { method: 'POST', body: JSON.stringify(body) },
            false
        ),

    logout: (familyId: string) =>
        springRequest<void>(
            '/api/auth/logout',
            {
                method: 'POST',
                headers: { 'Content-Type': 'text/plain' },
                body: familyId,
            },
            false
        ),

    verifyAccount: (token: string) =>
        springRequest<AuthResponse | null>(
            `/api/auth/verify?token=${encodeURIComponent(token)}`,
            { method: 'GET' },
            false
        ),
    resendVerification: (email: string) =>
        springRequest<{ message: string }>(
            '/api/auth/resend-verification',
            { method: 'POST', body: JSON.stringify({ email }) },
            false
        ),

    refresh: () => refreshAccessToken(),
};

// --- Go Delivery Engine & Control Endpoints ---
export const relayApi = {
    // Webhook Endpoints
    getEndpoints: () => goRequest<WebhookEndpoint[]>('/api/endpoints'),

    createEndpoint: (body: CreateEndpointRequest) =>
        goRequest<WebhookEndpoint>('/api/endpoints', {
            method: 'POST',
            body: JSON.stringify(body),
        }),

    toggleEndpoint: (publicId: string, active: boolean) =>
        goRequest<WebhookEndpoint>(`/api/endpoints/${publicId}`, {
            method: 'PATCH',
            body: JSON.stringify({ active }),
        }),

    // Events & DLQ
    ingestEvent: (endpointId: string, eventType: string, payload: Record<string, unknown>) =>
        goRequest<{ event_id: string }>('/api/events', {
            method: 'POST',
            headers: { 'Idempotency-Key': crypto.randomUUID() },
            body: JSON.stringify({
                endpoint_id: endpointId,
                event_type: eventType,
                payload,
            }),
        }),

    getDlqEvents: () => goRequest<EventLog[]>('/api/dlq'),

    replayEvent: (eventId: string) =>
        goRequest<void>(`/api/dlq/${eventId}/replay`, { method: 'POST' }),

    replayAllDlq: () =>
        goRequest<{ replayed: number }>('/api/dlq/replay-all', { method: 'POST' }),

    // Incidents (persisted from Python anomaly-detector)
    getIncidents: () => goRequest<IncidentAlertMessage[]>('/api/incidents'),

    resolveIncident: (incidentId: string) =>
        goRequest<void>(`/api/incidents/${incidentId}/resolve`, { method: 'POST' }),

    // Chaos Simulator controls
    updateChaos: (errorRate: number, latencyMs: number) =>
        goRequest<void>('/api/chaos/config', {
            method: 'POST',
            body: JSON.stringify({ error_rate: errorRate, latency_ms: latencyMs }),
        }),

    triggerBurst: (config: Pick<ChaosConfig, 'endpoint_id' | 'burst_count'>) =>
        goRequest<{ queued: number }>('/api/chaos/burst', {
            method: 'POST',
            body: JSON.stringify(config),
        }),
};