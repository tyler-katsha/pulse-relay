import { NavLink, Outlet } from 'react-router-dom';
import {
    Activity,
    AlertTriangle,
    LogOut,
    RotateCcw,
    Webhook,
    Wifi,
    WifiOff,
    Zap,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';

interface LayoutProps {
    wsConnected: boolean;
    activeAlertCount: number;
}

const navItems = [
    { to: '/', label: 'Mission Control', icon: Activity },
    { to: '/endpoints', label: 'Endpoints', icon: Webhook },
    { to: '/dlq', label: 'Dead Letter Queue', icon: RotateCcw },
    { to: '/incidents', label: 'Incidents', icon: AlertTriangle },
];

export function Layout({ wsConnected, activeAlertCount }: LayoutProps) {
    const { user, logout } = useAuth();

    return (
        <div className="flex min-h-screen bg-slate-950 text-slate-100">
            <aside className="flex w-64 flex-col border-r border-slate-800 bg-slate-900/70">
                <div className="flex items-center gap-2.5 border-b border-slate-800 px-5 py-4">
                    <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600">
                        <Zap className="h-4 w-4 text-white" />
                    </div>
                    <div>
                        <h1 className="text-sm font-bold tracking-wide">PulseRelay</h1>
                        <p className="text-[11px] text-slate-400">Webhook Reliability</p>
                    </div>
                </div>

                <nav className="flex-1 space-y-1 p-3">
                    {navItems.map(({ to, label, icon: Icon }) => (
                        <NavLink
                            key={to}
                            to={to}
                            end={to === '/'}
                            className={({ isActive }) =>
                                `flex items-center justify-between rounded-lg px-3 py-2 text-sm font-medium transition ${
                                    isActive
                                        ? 'bg-indigo-600/20 text-indigo-300 border border-indigo-500/30'
                                        : 'text-slate-400 hover:bg-slate-800 hover:text-slate-100'
                                }`
                            }
                        >
              <span className="flex items-center gap-2.5">
                <Icon className="h-4 w-4" />
                  {label}
              </span>
                            {label === 'Incidents' && activeAlertCount > 0 && (
                                <span className="rounded-full bg-rose-500/20 px-2 py-0.5 text-xs font-semibold text-rose-400">
                  {activeAlertCount}
                </span>
                            )}
                        </NavLink>
                    ))}
                </nav>

                <div className="border-t border-slate-800 p-4 space-y-3">
                    <div className="flex items-center gap-2 text-xs">
                        {wsConnected ? (
                            <>
                                <Wifi className="h-3.5 w-3.5 text-emerald-400" />
                                <span className="text-emerald-400">Go Stream Connected</span>
                            </>
                        ) : (
                            <>
                                <WifiOff className="h-3.5 w-3.5 text-amber-400" />
                                <span className="text-amber-400">Reconnecting...</span>
                            </>
                        )}
                    </div>

                    <div className="flex items-center justify-between rounded-lg bg-slate-800/60 px-3 py-2">
                        <div className="min-w-0">
                            <p className="truncate text-xs font-medium text-slate-200">{user?.fullName}</p>
                            <p className="truncate text-[11px] text-slate-400">{user?.email}</p>
                        </div>
                        <button
                            onClick={logout}
                            title="Sign out"
                            className="rounded p-1.5 text-slate-400 hover:bg-slate-700 hover:text-rose-400"
                        >
                            <LogOut className="h-4 w-4" />
                        </button>
                    </div>
                </div>
            </aside>

            <main className="flex-1 overflow-y-auto p-6 lg:p-8">
                <Outlet />
            </main>
        </div>
    );
}