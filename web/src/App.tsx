import { useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { useLiveTelemetry } from './api/useLiveTelemetry';
import { Layout } from './components/Layout';
import { ProtectedRoute } from './components/ProtectedRoute';
import { AuthProvider, useAuth } from './context/AuthContext';
import { Dashboard } from './pages/Dashboard';
import { DeadLetterQueue } from './pages/DeadLetterQueue';
import { Endpoints } from './pages/Endpoints';
import { Incidents } from './pages/Incidents';
import { Login } from './pages/Login';
import { Register } from './pages/Register';
import { VerifyAccount } from './pages/VerifyAccount';
import { VerifyFailed } from './pages/VerifyFailed';

function AppRoutes() {
    const { token } = useAuth();
    const { connected, telemetry, alerts } = useLiveTelemetry(token);
    const [dismissedIds, setDismissedIds] = useState<Set<string>>(() => new Set());

    const visibleAlerts = alerts.filter(
        (a) => !a.resolved && !dismissedIds.has(a.incident_id)
    );

    const handleDismissAlert = (id: string) => {
        setDismissedIds((prev) => new Set(prev).add(id));
    };

    return (
        <Routes>
            <Route path="/login" element={<Login />} />
            <Route path="/register" element={<Register />} />
            <Route path="/verify" element={<VerifyAccount />} />
            <Route path="/verify-failed" element={<VerifyFailed />} />

            <Route element={<ProtectedRoute />}>
                <Route
                    element={
                        <Layout
                            wsConnected={connected}
                            activeAlertCount={visibleAlerts.length}
                        />
                    }
                >
                    <Route path="/" element={<Dashboard telemetry={telemetry} liveAlerts={visibleAlerts} />} />
                    <Route path="/endpoints" element={<Endpoints />} />
                    <Route path="/dlq" element={<DeadLetterQueue />} />
                    <Route
                        path="/incidents"
                        element={
                            <Incidents
                                liveAlerts={visibleAlerts}
                                onDismissAlert={handleDismissAlert}
                            />
                        }
                    />
                </Route>
            </Route>

            <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
    );
}

export default function App() {
  return (
      <AuthProvider>
        <BrowserRouter>
          <AppRoutes />
        </BrowserRouter>
      </AuthProvider>
  );
}