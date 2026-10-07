/**
 * Who is signed in, and what they are allowed to see.
 *
 * WHAT THIS IS FOR, AND WHAT IT IS NOT FOR
 * The permission helpers here decide what to *render*: which links appear in
 * the navigation, whether a "Remove post" button is drawn, which dashboard a
 * practitioner lands on.
 *
 * They are not a security control, and it is worth being blunt about that.
 * Anybody can open devtools, change `can()` to return true, and click the
 * button. The server checks the same permission again on every request and is
 * the only thing that actually stops them. Hiding a control the user cannot
 * use is a courtesy - it keeps the interface honest - not a defence.
 *
 * If you ever find yourself relying on a hidden button to protect something,
 * the check is missing on the backend.
 */

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from 'react';
import type { ReactNode } from 'react';
import api from '../lib/endpoints';
import {
  clearTokens,
  getStoredRefreshToken,
  refreshSessionNow,
  setSessionLostHandler,
  storeTokens,
} from '../lib/api';
import type { CurrentUserResponse, LoginRequest, RoleCode, SignupRequest } from '../lib/types';
import { useTheme } from './ThemeContext';

interface AuthContextValue {
  user: CurrentUserResponse | null;

  /**
   * True until the first attempt to restore a session has finished.
   *
   * Routes must wait for this. Without it, a signed-in user reloading the page
   * is bounced to /login for a moment before the session restores - which
   * looks like being randomly logged out.
   */
  loading: boolean;

  signIn: (credentials: LoginRequest) => Promise<void>;
  signUp: (details: SignupRequest) => Promise<void>;
  signOut: () => Promise<void>;
  /** Re-reads the profile. Used after changing settings or a plan. */
  refreshUser: () => Promise<void>;

  /** Does the user hold this permission? Layout only - see the note above. */
  can: (permission: string) => boolean;
  /** Does the user hold this role? */
  hasRole: (role: RoleCode) => boolean;
  /** Any of these roles? For links visible to several kinds of staff. */
  hasAnyRole: (...roles: RoleCode[]) => boolean;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<CurrentUserResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const { applyServerTheme } = useTheme();

  /**
   * Loads the profile and applies the account's saved theme.
   *
   * Kept in one place because these two things must always happen together:
   * a session restored without its theme means the user's chosen colours
   * silently revert on any device where localStorage was cleared.
   */
  const loadUser = useCallback(async () => {
    const profile = await api.auth.me();
    setUser(profile);
    applyServerTheme(profile.theme);
  }, [applyServerTheme]);

  /* ---- Restoring a session on first load ------------------------------- */

  useEffect(() => {
    let cancelled = false;

    async function restore() {
      // No refresh token means nobody was signed in. Skip the request rather
      // than firing one that is certain to 401.
      if (!getStoredRefreshToken()) {
        if (!cancelled) setLoading(false);
        return;
      }
      try {
        /*
         * Swap the refresh token for an access token BEFORE asking who the
         * user is.
         *
         * The access token lives in a module variable that a page reload
         * wipes, so at this point there is never one. An earlier version
         * just called loadUser() and let it 401, relying on the client's
         * retry-after-refresh to rescue it. That worked, and it was the
         * wrong shape:
         *
         *   - three requests on every page load instead of two
         *   - a red 401 in the console on every normal page view, which
         *     meant a real 401 had nothing to stand out against
         *   - an expected failure used as control flow, so anyone reading it
         *     had to know about the retry to see why it was not a bug
         *
         * Asking for what we know we need is both faster and readable.
         */
        const refreshed = await refreshSessionNow();
        if (!refreshed) {
          // Expired, revoked, or reuse was detected. Not an error worth
          // showing: the user simply signs in again.
          clearTokens();
          if (!cancelled) setUser(null);
          return;
        }
        await loadUser();
      } catch {
        // loadUser failed even with a good token - a network blip, or the
        // account was deleted from under us. Either way there is no session
        // to show.
        clearTokens();
        if (!cancelled) setUser(null);
      } finally {
        if (!cancelled) setLoading(false);
      }
    }

    restore();
    return () => {
      cancelled = true;
    };
  }, [loadUser]);

  /* ---- Being signed out by the server ---------------------------------- */

  useEffect(() => {
    // The API client calls this when a refresh fails, which means the session
    // is gone for good - most often because the user signed out everywhere,
    // or because refresh-token reuse was detected.
    setSessionLostHandler(() => setUser(null));
  }, []);

  /* ---- Actions --------------------------------------------------------- */

  const signIn = useCallback(async (credentials: LoginRequest) => {
    const tokens = await api.auth.login(credentials);
    storeTokens(tokens);
    await loadUser();
  }, [loadUser]);

  const signUp = useCallback(async (details: SignupRequest) => {
    const tokens = await api.auth.signup(details);
    storeTokens(tokens);
    await loadUser();
  }, [loadUser]);

  const signOut = useCallback(async () => {
    const refreshToken = getStoredRefreshToken();
    try {
      if (refreshToken) {
        await api.auth.logout(refreshToken);
      }
    } catch {
      // If the call fails - offline, or the token was already revoked - the
      // local tokens are still cleared below. Never leave somebody who
      // pressed "sign out" apparently still signed in.
    } finally {
      clearTokens();
      setUser(null);
    }
  }, []);

  const refreshUser = useCallback(async () => {
    if (!getStoredRefreshToken()) return;
    await loadUser();
  }, [loadUser]);

  /* ---- Permission helpers ---------------------------------------------- */

  const can = useCallback(
    (permission: string) => user?.permissions.includes(permission) ?? false,
    [user]);

  const hasRole = useCallback(
    (role: RoleCode) => user?.roles.includes(role) ?? false,
    [user]);

  const hasAnyRole = useCallback(
    (...roles: RoleCode[]) => roles.some((role) => user?.roles.includes(role) ?? false),
    [user]);

  const value = useMemo(
    () => ({
      user, loading, signIn, signUp, signOut, refreshUser, can, hasRole, hasAnyRole,
    }),
    [user, loading, signIn, signUp, signOut, refreshUser, can, hasRole, hasAnyRole]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used inside an AuthProvider.');
  }
  return context;
}
