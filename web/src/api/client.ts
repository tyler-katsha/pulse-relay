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

let refreshInFlight: Promise<string> | null = null;

async function performTokenRefresh(): Promise<string> {
    const refreshToken = authStorage.getRefreshToken();
    if (!refreshToken) {
        throw new Error('No refresh token available');
    }

    const res = await fetch(`${SPRING_API}/api/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: refreshToken }),
    });

    if (!res.ok) {
        throw new Error(`Refresh failed (${res.status})`);
    }

    const data = normalizeTokens(await res.json());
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
    const text = await res.text();
    return text ? (JSON.parse(text) as T) : (undefined as T);
}

const springRequest = <T,>(path: string, options?: RequestInit, allowRefresh = true) => request<T>(SPRING_API, path, options, allowRefresh);

const goRequest = <T,>(path: string, options?: RequestInit) => request<T>(GO_API, path, options, true);

// --- Spring Boot Auth Endpoints (allowRefresh = false to prevent loops) ---
export const authApi = {
    login: async (body: LoginRequest): Promise<AuthResponse> => {
        const raw = await springRequest<AuthResponse & RawTokenPayload>(
            '/api/auth/login',
            { method: 'POST', body: JSON.stringify(body) },
            false
        );
        return normalizeTokens(raw);
    },

    register: async (body: RegisterRequest): Promise<AuthResponse | { message: string }> => {
        const raw = await springRequest<(AuthResponse & RawTokenPayload) | { message: string }>(
            '/api/auth/register',
            { method: 'POST', body: JSON.stringify(body) },
            false
        );
        if ('access_token' in raw || 'accessToken' in raw) {
            return normalizeTokens(raw as AuthResponse & RawTokenPayload);
        }
        return raw;
    },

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

    verifyAccount: async (token: string): Promise<AuthResponse | null> => {
        const raw = await springRequest<(AuthResponse & RawTokenPayload) | null>(
            `/api/auth/verify?token=${encodeURIComponent(token)}`,
            { method: 'GET' },
            false
        );
        return raw ? normalizeTokens(raw) : null;
    },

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
    // Webhook Endpoints -> Spring Boot
    getEndpoints: () => springRequest<WebhookEndpoint[]>('/api/endpoints'),

    createEndpoint: (body: CreateEndpointRequest) =>
        springRequest<WebhookEndpoint>('/api/endpoints', {
            method: 'POST',
            headers: { 'Idempotency-Key': crypto.randomUUID() },
            body: JSON.stringify(body),
        }),

    toggleEndpoint: (publicId: string, active: boolean) =>
        springRequest<WebhookEndpoint>(`/api/endpoints/${publicId}`, {
            method: 'PUT',
            body: JSON.stringify({ active }),
        }),

    // Event Ingestion -> Go Delivery Engine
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

    // DLQ Inspector & Replay -> Spring Boot
    getDlqEvents: () => springRequest<EventLog[]>('/api/dlq'),

    replayEvent: (eventId: string) =>
        springRequest<void>(`/api/dlq/${eventId}/replay`, { method: 'POST' }),

    replayAllDlq: () =>
        springRequest<{ replayed: number }>('/api/dlq/replay-all', { method: 'POST' }),

    // Incidents -> Spring Boot
    getIncidents: () => springRequest<IncidentAlertMessage[]>('/api/incidents'),

    resolveIncident: (incidentId: string) =>
        springRequest<void>(`/api/incidents/${incidentId}/resolve`, { method: 'POST' }),

    // Chaos Simulator Controls -> Go Delivery Engine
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

type RawTokenPayload = {
    accessToken?: string;
    refreshToken?: string;
    familyId?: string;
    access_token?: string;
    refresh_token?: string;
    family_id?: string;
};

function normalizeTokens<T extends RawTokenPayload>(raw: T): T & AuthTokenResponse {
    return {
        ...raw,
        accessToken: raw.accessToken ?? raw.access_token ?? '',
        refreshToken: raw.refreshToken ?? raw.refresh_token ?? '',
        familyId: raw.familyId ?? raw.family_id ?? '',
    };
}