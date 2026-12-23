import { useEffect, useRef, useState } from 'react';
import type {
    DeliveryTelemetryMessage,
    IncidentAlertMessage,
    WSMessage,
} from '../types';

const WS_BASE = import.meta.env.VITE_GO_WS_URL || 'ws://localhost:8081/ws';
const MAX_BUFFER = 100;

export function useLiveTelemetry(token: string | null) {
    const [connected, setConnected] = useState(false);
    const [telemetry, setTelemetry] = useState<DeliveryTelemetryMessage[]>([]);
    const [alerts, setAlerts] = useState<IncidentAlertMessage[]>([]);
    const reconnectTimer = useRef<number | null>(null);

    useEffect(() => {
        if (!token) return;

        let socket: WebSocket | null = null;
        let active = true;

        const connect = () => {
            socket = new WebSocket(`${WS_BASE}?token=${encodeURIComponent(token)}`);

            socket.onopen = () => {
                if (active) setConnected(true);
            };

            socket.onmessage = (event) => {
                try {
                    const msg: WSMessage = JSON.parse(event.data);
                    if (msg.type === 'TELEMETRY') {
                        setTelemetry((prev) => [msg.data, ...prev].slice(0, MAX_BUFFER));
                    } else if (msg.type === 'INCIDENT_ALERT') {
                        setAlerts((prev) => [msg.data, ...prev].slice(0, 50));
                    }
                } catch {
                    // Ignore malformed frames
                }
            };

            socket.onclose = () => {
                if (!active) return;
                setConnected(false);
                reconnectTimer.current = window.setTimeout(connect, 2500);
            };

            socket.onerror = () => {
                socket?.close();
            };
        };

        connect();

        return () => {
            active = false;
            if (reconnectTimer.current) clearTimeout(reconnectTimer.current);
            socket?.close();
        };
    }, [token]);

    return { connected, telemetry, alerts, clearTelemetry: () => setTelemetry([]) };
}