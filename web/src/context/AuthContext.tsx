import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import { authApi } from '../api/client';
import { authStorage } from '../api/authStorage';
import type {
    AuthResponse,
    AuthTokenResponse,
    AuthUser,
    LoginRequest,
    RegisterRequest,
} from '../types';

interface AuthContextValue {
    user: AuthUser | null;
    tokens: AuthTokenResponse | null;
    token: string | null;
    familyId: string | null;
    isAuthenticated: boolean;
    login: (data: LoginRequest) => Promise<void>;
    register: (data: RegisterRequest) => Promise<{ requiresVerification: boolean }>;
    applyAuthResponse: (res: AuthResponse, fallbackEmail?: string, fallbackName?: string) => void;
    refresh: () => Promise<string>;
    logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
    const [tokens, setTokens] = useState<AuthTokenResponse | null>(() => authStorage.getTokens());
    const [user, setUser] = useState<AuthUser | null>(() => authStorage.getUser());

    // Automatically sync React state when client.ts silently rotates tokens
    useEffect(() => {
        return authStorage.subscribe((nextTokens) => {
            setTokens(nextTokens);
            if (!nextTokens) setUser(null);
        });
    }, []);

    const applyAuthResponse = (
        res: AuthResponse,
        fallbackEmail = '',
        fallbackName?: string
    ) => {
        authStorage.setTokens({
            access_token: res.access_token,
            refresh_token: res.refresh_token,
            family_id: res.family_id,
        });

        const authUser: AuthUser = {
            userId: res.userId ?? res.refresh_token.split('.')[0],
            email: res.email ?? fallbackEmail,
            fullName: res.fullName ?? fallbackName ?? (fallbackEmail ? fallbackEmail.split('@')[0] : 'User'),
            role: res.role ?? 'USER',
        };
        authStorage.setUser(authUser);
        setUser(authUser);
    };

    const login = async (data: LoginRequest) => {
        const res = await authApi.login(data);
        applyAuthResponse(res, data.email);
    };

    const register = async (data: RegisterRequest) => {
        const res = await authApi.register(data);
        // If backend returns tokens immediately, sign in; otherwise prompt for email verification
        if (res && 'access_token' in res && res.access_token) {
            applyAuthResponse(res, data.email, data.fullName);
            return { requiresVerification: false };
        }
        return { requiresVerification: true };
    };

    const refresh = async () => {
        return authApi.refresh();
    };

    const logout = async () => {
        const currentFamilyId = authStorage.getFamilyId();
        try {
            if (currentFamilyId) {
                await authApi.logout(currentFamilyId);
            }
        } catch {
            // Always clear local session even if the server is unreachable or token already expired
        } finally {
            authStorage.clear();
        }
    };

    return (
        <AuthContext.Provider
            value={{
                user,
                tokens,
                token: tokens?.access_token ?? null,
                familyId: tokens?.family_id ?? null,
                isAuthenticated: Boolean(tokens?.access_token),
                login,
                register,
                applyAuthResponse,
                refresh,
                logout,
            }}
        >
            {children}
        </AuthContext.Provider>
    );
}

// eslint-disable-next-line react-refresh/only-export-components
export function useAuth() {
    const ctx = useContext(AuthContext);
    if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
    return ctx;
}