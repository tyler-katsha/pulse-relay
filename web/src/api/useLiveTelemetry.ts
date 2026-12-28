import { useCallback, useEffect, useRef, useState } from 'react';
import { authApi } from './client';
import type {
    DeliveryTelemetryMessage,
    IncidentAlertMessage,
} from '../types';

const WS_BASE = import.meta.env.VITE_GO_WS_URL || 'ws://localhost:8081/ws';
const MAX_BUFFER = 100;
const MAX_ALERTS = 50;
const RECONNECT_DELAY_MS = 2500;

interface IncomingWSFrame {
    type: string;
    data?: unknown;
    payload?: Record<string, unknown>;
    timestamp?: string;
}

export function useLiveTelemetry(token: string | null) {
    const [connected, setConnected] = useState(false);
    const [telemetry, setTelemetry] = useState<DeliveryTelemetryMessage[]>([]);
    const [alerts, setAlerts] = useState<IncidentAlertMessage[]>([]);
    const reconnectTimer = useRef<number | null>(null);

    useEffect(() => {
        if (!token) return;

        let active = true;
        let socket: WebSocket | null = null;
        let currentToken = token;
        let attemptedRefresh = false;

        const scheduleReconnect = () => {
            if (!active) return;
            if (reconnectTimer.current !== null) {
                window.clearTimeout(reconnectTimer.current);
            }
            reconnectTimer.current = window.setTimeout(connect, RECONNECT_DELAY_MS);
        };

        const connect = () => {
            if (!active) return;

            let opened = false;
            const ws = new WebSocket(`${WS_BASE}?token=${encodeURIComponent(currentToken)}`);
            socket = ws;

            ws.onopen = () => {
                if (!active) {
                    ws.close();
                    return;
                }
                opened = true;
                attemptedRefresh = false;
                setConnected(true);
            };

            ws.onmessage = (event) => {
                if (!active) return;
                try {
                    const msg = JSON.parse(event.data) as IncomingWSFrame;

                    if (msg.type === 'DELIVERY_UPDATE' && msg.payload) {
                        const p = msg.payload;
                        const entry: DeliveryTelemetryMessage = {
                            event_id: String(p.event_id ?? ''),
                            endpoint_id: String(p.endpoint_id ?? ''),
                            attempt_number: Number(p.attempt_count ?? p.attempt_number ?? 1),
                            status: (p.status as DeliveryTelemetryMessage['status']) ?? 'FAILED',
                            http_status_code: Number(p.http_status ?? p.http_status_code ?? 0),
                            latency_ms: Number(p.latency_ms ?? 0),
                            delivered_at: msg.timestamp ?? new Date().toISOString(),
                        };
                        setTelemetry((prev) => [entry, ...prev].slice(0, MAX_BUFFER));
                    } else if (msg.type === 'TELEMETRY' && msg.data) {
                        setTelemetry((prev) =>
                            [msg.data as DeliveryTelemetryMessage, ...prev].slice(0, MAX_BUFFER)
                        );
                    } else if (msg.type === 'INCIDENT_ALERT') {
                        const alert = (msg.data ?? msg.payload) as IncidentAlertMessage | undefined;
                        if (alert) {
                            setAlerts((prev) => [alert, ...prev].slice(0, MAX_ALERTS));
                        }
                    }
                } catch {
                    // Ignore malformed frames
                }
            };

            ws.onclose = async () => {
                if (!active) return;
                setConnected(false);

                // Handshake rejected before open (likely an expired 15m JWT) -> refresh once
                if (!opened && !attemptedRefresh) {
                    attemptedRefresh = true;
                    try {
                        const freshToken = await authApi.refresh();
                        if (!active) return;
                        currentToken = freshToken;
                        connect();
                        return;
                    } catch {
                        // Fall through to standard retry in case the Go server is restarting
                    }
                }

                scheduleReconnect();
            };
        };

        connect();

        return () => {
            active = false;
            setConnected(false);
            if (reconnectTimer.current !== null) {
                window.clearTimeout(reconnectTimer.current);
                reconnectTimer.current = null;
            }
            if (socket) {
                if (socket.readyState === WebSocket.OPEN) {
                    socket.close();
                } else if (socket.readyState === WebSocket.CONNECTING) {
                    const pending = socket;
                    pending.onmessage = null;
                    pending.onclose = null;
                    pending.onopen = () => pending.close();
                }
            }
        };
    }, [token]);

    const clearTelemetry = useCallback(() => setTelemetry([]), []);

    return {
        connected: Boolean(token) && connected,
        telemetry,
        alerts,
        clearTelemetry,
    };
}