export type Role = 'USER' | 'ADMIN';

export interface LoginRequest {
    email: string;
    password: string;
}

export interface RegisterRequest {
    email: string;
    password: string;
    fullName: string;
}

export interface AuthResponse {
    accessToken: string;
    userId: string;
    email: string;
    fullName: string;
    role: Role;
}

export interface AuthUser {
    userId: string;
    email: string;
    fullName: string;
    role: Role;
}

export type EventStatus = 'PENDING' | 'DELIVERED' | 'RETRYING' | 'FAILED';
export type AnomalyType = 'LATENCY_SPIKE' | 'ERROR_RATE_SPIKE';
export type Severity = 'WARNING' | 'CRITICAL';

export interface WebhookEndpoint {
    public_id: string;
    tenant_id: string;
    target_url: string;
    signing_secret: string;
    active: boolean;
    created_at: string;
}

export interface CreateEndpointRequest {
    target_url: string;
}

export interface EventLog {
    event_id: string;
    tenant_id: string;
    endpoint_id: string;
    idempotency_key: string;
    event_type: string;
    payload: Record<string, unknown>;
    status: EventStatus;
    attempt_count: number;
    last_http_status: number | null;
    created_at: string;
    updated_at: string;
}

export interface DeliveryTelemetryMessage {
    event_id: string;
    endpoint_id: string;
    attempt_number: number;
    status: Exclude<EventStatus, 'PENDING'>;
    http_status_code: number;
    latency_ms: number;
    error_message?: string;
    delivered_at: string;
}

export interface IncidentAlertMessage {
    incident_id: string;
    endpoint_id: string;
    anomaly_type: AnomalyType;
    severity: Severity;
    z_score: number;
    observed_value: number;
    baseline_mean: number;
    summary: string;
    resolved?: boolean;
    detected_at: string;
}

export type WSMessage = | { type: 'TELEMETRY'; data: DeliveryTelemetryMessage } | { type: 'INCIDENT_ALERT'; data: IncidentAlertMessage };

export interface ChaosConfig {
    error_rate: number;    // 0 - 100 (%)
    latency_ms: number;    // artificial delay in ms
    burst_count: number;   // number of events to fire
    endpoint_id: string;
}

export interface AuthTokenResponse {
    accessToken: string;
    refreshToken: string;
    familyId: string;
}

export interface AuthResponse extends AuthTokenResponse {
    userId?: string;
    email?: string;
    fullName?: string;
    role?: Role;
}