import type { AuthTokenResponse, AuthUser } from '../types';

const ACCESS_KEY = 'pr_token';
const REFRESH_KEY = 'pr_refresh_token';
const FAMILY_KEY = 'pr_family_id';
const USER_KEY = 'pr_user';

type TokenListener = (tokens: AuthTokenResponse | null) => void;
const listeners = new Set<TokenListener>();

function readSafe(key: string): string | null {
    const val = localStorage.getItem(key);
    if (!val || val === 'undefined' || val === 'null') return null;
    return val;
}
export const authStorage = {
    getAccessToken: () => readSafe(ACCESS_KEY),
    getRefreshToken: () => readSafe(REFRESH_KEY),
    getFamilyId: () => readSafe(FAMILY_KEY),

    getTokens: (): AuthTokenResponse | null => {
        const access_token = readSafe(ACCESS_KEY);
        const refresh_token = readSafe(REFRESH_KEY);
        const family_id = readSafe(FAMILY_KEY);

        if (!access_token || !refresh_token || !family_id) return null;
        return { access_token, refresh_token, family_id };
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
        if (!tokens.access_token || !tokens.refresh_token || !tokens.family_id) {
            throw new Error('Invalid token response from server');
        }
        localStorage.setItem(ACCESS_KEY, tokens.access_token);
        localStorage.setItem(REFRESH_KEY, tokens.refresh_token);
        localStorage.setItem(FAMILY_KEY, tokens.family_id);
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