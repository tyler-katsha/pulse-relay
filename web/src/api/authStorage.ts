import type { AuthTokenResponse, AuthUser } from '../types';

const ACCESS_KEY = 'pr_token';
const REFRESH_KEY = 'pr_refresh_token';
const FAMILY_KEY = 'pr_family_id';
const USER_KEY = 'pr_user';

type TokenListener = (tokens: AuthTokenResponse | null) => void;
const listeners = new Set<TokenListener>();

export const authStorage = {
    getAccessToken: () => localStorage.getItem(ACCESS_KEY),
    getRefreshToken: () => localStorage.getItem(REFRESH_KEY),
    getFamilyId: () => localStorage.getItem(FAMILY_KEY),

    getTokens: (): AuthTokenResponse | null => {
        const accessToken = localStorage.getItem(ACCESS_KEY);
        const refreshToken = localStorage.getItem(REFRESH_KEY);
        const familyId = localStorage.getItem(FAMILY_KEY);

        if (!accessToken || !refreshToken || !familyId) return null;
        return { accessToken, refreshToken, familyId };
    },

    getUser: (): AuthUser | null => {
        try {
            const raw = localStorage.getItem(USER_KEY);
            return raw ? (JSON.parse(raw) as AuthUser) : null;
        } catch {
            return null;
        }
    },

    setTokens: (tokens: AuthTokenResponse) => {
        localStorage.setItem(ACCESS_KEY, tokens.accessToken);
        localStorage.setItem(REFRESH_KEY, tokens.refreshToken);
        localStorage.setItem(FAMILY_KEY, tokens.familyId);
        listeners.forEach((fn) => fn(tokens));
    },

    setUser: (user: AuthUser) => {
        localStorage.setItem(USER_KEY, JSON.stringify(user));
    },

    clear: () => {
        localStorage.removeItem(ACCESS_KEY);
        localStorage.removeItem(REFRESH_KEY);
        localStorage.removeItem(FAMILY_KEY);
        localStorage.removeItem(USER_KEY);
        listeners.forEach((fn) => fn(null));
    },

    subscribe: (listener: TokenListener) => {
        listeners.add(listener);
        return () => {
            listeners.delete(listener);
        };
    },
};