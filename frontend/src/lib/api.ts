/**
 * The one place the frontend talks to the backend.
 *
 * Everything goes through `request()`. Nothing else in the app calls `fetch`.
 * That is worth the small amount of ceremony because four things have to happen
 * identically on every single call, and doing them in each component is how
 * they end up done three different ways:
 *
 *   1. attach the access token
 *   2. refresh it once when it has expired, and retry
 *   3. turn an error response into a typed ApiError with the backend's `code`
 *   4. never leave a caller holding a half-parsed response
 */

import type { ApiErrorResponse, TokenResponse } from './types';

/* ==========================================================================
   Where the tokens live

   The access token is kept in a module variable - in memory only. The refresh
   token goes to localStorage, because it has to survive a page reload or
   "remember me" would mean nothing.

   THE TRADE-OFF, STATED PLAINLY
   A token in localStorage is readable by any script that runs on the page, so
   a cross-site-scripting hole becomes a stolen session. The alternative is an
   httpOnly cookie, which script cannot read, at the cost of needing CSRF
   protection on every mutating request.

   This app keeps the refresh token in localStorage and mitigates the risk
   from the other side: a strict Content-Security-Policy (see DEPLOYMENT.md),
   React's default escaping of interpolated text, no `dangerouslySetInnerHTML`
   anywhere in this codebase, and refresh tokens that rotate on every use so a
   stolen one is single-use and its reuse is detected. That is a reasonable
   position, not a perfect one, and it is written down here so the next person
   can revisit it rather than discover it.
   ========================================================================== */

const REFRESH_TOKEN_KEY = 'mindspace.refreshToken';

let accessToken: string | null = null;

/** Called when a session ends for good, so the app can show the sign-in page. */
let onSessionLost: (() => void) | null = null;

export function setSessionLostHandler(handler: () => void): void {
  onSessionLost = handler;
}

export function getAccessToken(): string | null {
  return accessToken;
}

export function getStoredRefreshToken(): string | null {
  try {
    return localStorage.getItem(REFRESH_TOKEN_KEY);
  } catch {
    // Private browsing modes can make localStorage throw on read. Treating
    // that as "no saved session" is correct: the user simply signs in again.
    return null;
  }
}

export function storeTokens(tokens: TokenResponse): void {
  accessToken = tokens.accessToken;
  try {
    localStorage.setItem(REFRESH_TOKEN_KEY, tokens.refreshToken);
  } catch {
    // The session still works for this tab; it just will not survive a
    // reload. Better than refusing to sign in.
  }
}

export function clearTokens(): void {
  accessToken = null;
  try {
    localStorage.removeItem(REFRESH_TOKEN_KEY);
  } catch {
    /* Nothing to do - there was nothing stored. */
  }
}

/* ==========================================================================
   Errors
   ========================================================================== */

/**
 * A failed request, with the backend's own error code attached.
 *
 * The `code` matters: the backend returns machine-readable codes like
 * `PLAN_LIMIT_REACHED` or `SLOT_TAKEN` next to a human message. Components
 * switch on the code and show the message, so the wording can be improved
 * without touching any component.
 */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;

  /**
   * Per-field validation messages, keyed by field name.
   *
   * One message per field, not a list: the backend stops at the first problem
   * with a given field, because showing somebody three complaints about the
   * same input at once is not helpful.
   */
  readonly fieldErrors: Record<string, string>;

  constructor(status: number, code: string, message: string,
              fieldErrors: Record<string, string> = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }

  /** True when the server rejected the input rather than the request itself. */
  get isValidation(): boolean {
    return this.status === 400 || this.status === 422;
  }

  /** True when the user is signed in but not allowed to do this. */
  get isForbidden(): boolean {
    return this.status === 403;
  }

  /** True when a paid plan would lift the limit. */
  get needsUpgrade(): boolean {
    return this.code === 'PLAN_LIMIT_REACHED' || this.code === 'PLAN_UPGRADE_REQUIRED';
  }

  /**
   * The first field-level message, if the server sent any.
   *
   * Used for forms with a single input, where rendering an error under each
   * field is more machinery than the form is worth.
   */
  get firstFieldError(): string | null {
    return Object.values(this.fieldErrors)[0] ?? null;
  }
}

/* ==========================================================================
   Refreshing the access token

   THIS IS THE PART TO READ TWICE.

   Access tokens last 15 minutes. When one expires, the next call gets a 401,
   and the right response is to refresh once and retry - not to throw the user
   back to the sign-in page.

   The catch is that a real page makes several calls at once. Open the
   dashboard and the mood summary, the feed and the notification count all fire
   together. If the token has just expired, all three get a 401 at the same
   moment and all three try to refresh.

   That would be bad here specifically, because the backend rotates refresh
   tokens and treats a reused one as theft: the first refresh succeeds and
   invalidates the old token, the second presents that now-used token, and the
   backend revokes *every session for that user* - which is exactly the right
   behaviour when a token really has been stolen, and a disaster when it is
   just our own three requests racing.

   So: at most one refresh is ever in flight. The others await the same
   promise. `refreshInFlight` is that promise, and it is cleared once settled.
   ========================================================================== */

let refreshInFlight: Promise<boolean> | null = null;

/**
 * Gets a fresh access token now, rather than waiting for a 401.
 *
 * Used once, by the session restore on page load. The access token lives in a
 * module variable, so a reload always starts with none - and the app knows
 * that, so it should ask for one instead of firing a request it expects to
 * fail and catching it.
 *
 * Shares the same single-flight promise as the automatic refresh, so calling
 * this while a 401-triggered refresh is already running does not produce a
 * second one. That matters more than it sounds: the backend treats a reused
 * refresh token as theft and revokes every session for the user.
 */
export function refreshSessionNow(): Promise<boolean> {
  return refreshAccessToken();
}

async function refreshAccessToken(): Promise<boolean> {
  if (refreshInFlight) {
    return refreshInFlight;
  }

  refreshInFlight = (async () => {
    const refreshToken = getStoredRefreshToken();
    if (!refreshToken) {
      return false;
    }
    try {
      const response = await fetch('/api/auth/refresh', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
      });
      if (!response.ok) {
        // The refresh token is expired, revoked, or already used. There is
        // nothing left to try, so the session really is over.
        clearTokens();
        return false;
      }
      storeTokens((await response.json()) as TokenResponse);
      return true;
    } catch {
      // A network failure is not proof that the session is dead, so the
      // tokens are left alone and the caller sees the original error.
      return false;
    } finally {
      refreshInFlight = null;
    }
  })();

  return refreshInFlight;
}

/* ==========================================================================
   The request function
   ========================================================================== */

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  /** Set for endpoints that work signed out, so a 401 is not retried. */
  anonymous?: boolean;
  /** Used for file uploads, where the browser must set the content type. */
  formData?: FormData;
  signal?: AbortSignal;
  /** Optional per-attempt timeout in milliseconds. */
  timeoutMs?: number;
}

async function readError(response: Response): Promise<ApiError> {
  // The body may be JSON, may be empty, or may be an HTML error page from a
  // proxy. Each of those has to produce something a user can read.
  let code = `HTTP_${response.status}`;
  let message = defaultMessageFor(response.status);
  let fieldErrors: Record<string, string> = {};

  try {
    const text = await response.text();
    if (text) {
      const parsed = JSON.parse(text) as Partial<ApiErrorResponse>;
      if (parsed.code) code = parsed.code;
      if (parsed.message) message = parsed.message;
      if (parsed.fieldErrors) fieldErrors = parsed.fieldErrors;
    }
  } catch {
    /* Not JSON. The status-based default above is the best we can do. */
  }

  return new ApiError(response.status, code, message, fieldErrors);
}

/**
 * A readable sentence for a response with no usable body.
 *
 * These are last resorts. Every error the backend raises on purpose carries
 * its own message; this only covers proxy timeouts and the like.
 */
function defaultMessageFor(status: number): string {
  if (status === 401) return 'Please sign in again.';
  if (status === 403) return 'You do not have access to that.';
  if (status === 404) return 'We could not find that.';
  if (status === 413) return 'That file is too large.';
  if (status === 429) return 'That is a lot of requests. Please wait a moment.';
  if (status === 503) return 'That service is temporarily unavailable.';
  if (status >= 500) return 'Something went wrong on our side. Please try again.';
  return 'That request could not be completed.';
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const send = async (): Promise<Response> => {
    const headers: Record<string, string> = {};
    if (accessToken && !options.anonymous) {
      headers.Authorization = `Bearer ${accessToken}`;
    }
    // Only set Content-Type for JSON. For FormData the browser has to set it
    // itself, because it must include the multipart boundary.
    if (options.body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }

    const init: RequestInit = { method: options.method ?? 'GET', headers };
    if (options.body !== undefined) init.body = JSON.stringify(options.body);
    if (options.formData) init.body = options.formData;

    if (!options.timeoutMs) {
      if (options.signal) init.signal = options.signal;
      return fetch(path, init);
    }

    const controller = new AbortController();
    const onExternalAbort = () => controller.abort(options.signal?.reason);
    if (options.signal) {
      if (options.signal.aborted) {
        controller.abort(options.signal.reason);
      } else {
        options.signal.addEventListener('abort', onExternalAbort, { once: true });
      }
    }
    const timer = window.setTimeout(() => controller.abort(), options.timeoutMs);
    init.signal = controller.signal;
    try {
      return await fetch(path, init);
    } finally {
      window.clearTimeout(timer);
      options.signal?.removeEventListener('abort', onExternalAbort);
    }
  };

  let response = await send();

  // One retry, and only for an expired token on an authenticated call.
  if (response.status === 401 && !options.anonymous && getStoredRefreshToken()) {
    const refreshed = await refreshAccessToken();
    if (refreshed) {
      response = await send();
    } else {
      clearTokens();
      onSessionLost?.();
      throw new ApiError(401, 'SESSION_EXPIRED', 'Please sign in again.');
    }
  }

  if (!response.ok) {
    throw await readError(response);
  }

  // 204 No Content, and 200 with an empty body, both parse to nothing.
  if (response.status === 204) {
    return undefined as T;
  }
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

/* ==========================================================================
   The public surface

   One function per endpoint, named after what it does rather than after its
   HTTP verb and path. `api.mood.logToday(...)` reads better at the call site
   than `post('/api/mood/today', ...)`, and it means a path change is one edit
   here instead of a search across the app.
   ========================================================================== */

export type BackendWarmupStatus = 'idle' | 'checking' | 'waking' | 'ready';

let warmupStatus: BackendWarmupStatus = 'idle';
let warmupInFlight: Promise<boolean> | null = null;
let warmupDeadline = 0;
const warmupListeners = new Set<(status: BackendWarmupStatus) => void>();

function setWarmupStatus(next: BackendWarmupStatus): void {
  if (warmupStatus === next) {
    return;
  }
  warmupStatus = next;
  for (const listener of warmupListeners) {
    listener(next);
  }
}

export function getBackendWarmupStatus(): BackendWarmupStatus {
  return warmupStatus;
}

export function subscribeBackendWarmupStatus(
  listener: (status: BackendWarmupStatus) => void,
): () => void {
  warmupListeners.add(listener);
  listener(warmupStatus);
  return () => {
    warmupListeners.delete(listener);
  };
}

/**
 * Probes a tiny public API endpoint with a short timeout so a Render free-tier
 * instance sleeping behind the static CDN begins booting as soon as the user
 * visits the landing, sign-in, or sign-up screen.
 */
async function probePlansOnce(timeoutMs: number): Promise<boolean> {
  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), timeoutMs);
  try {
    const response = await fetch('/api/plans', {
      method: 'GET',
      cache: 'no-store',
      signal: controller.signal,
    });
    return response.ok;
  } catch {
    return false;
  } finally {
    window.clearTimeout(timer);
  }
}

/**
 * Starts (or awaits) background backend wake-up without throwing.
 * Free-tier Render containers spin down after 15 minutes idle and can take
 * ~150-180s to finish booting Spring Boot and Flyway on 0.1 vCPU.
 */
export function warmBackend(maxWaitMs = 240_000, force = false): Promise<boolean> {
  if (!force && warmupStatus === 'ready') {
    return Promise.resolve(true);
  }
  warmupDeadline = Math.max(warmupDeadline, Date.now() + maxWaitMs);
  if (warmupInFlight) {
    return warmupInFlight;
  }

  warmupInFlight = (async () => {
    setWarmupStatus('checking');
    // Show the gentle "waking" hint only if the first probe does not succeed quickly.
    const hintTimer = window.setTimeout(() => {
      if (warmupStatus === 'checking') {
        setWarmupStatus('waking');
      }
    }, 2500);

    try {
      while (Date.now() < warmupDeadline) {
        const ok = await probePlansOnce(15_000);
        if (ok) {
          setWarmupStatus('ready');
          return true;
        }
        setWarmupStatus('waking');
        await new Promise((resolve) => window.setTimeout(resolve, 3000));
      }
      setWarmupStatus('idle');
      return false;
    } finally {
      window.clearTimeout(hintTimer);
      warmupInFlight = null;
      warmupDeadline = 0;
    }
  })();

  return warmupInFlight;
}

/**
 * True when an error likely came from a sleeping/booting gateway proxy
 * (network timeout, aborted socket, or 502/503/504/524) rather than invalid input.
 */
export function isTransientColdStartError(caught: unknown): boolean {
  if (caught instanceof ApiError) {
    return caught.status === 502
      || caught.status === 503
      || caught.status === 504
      || caught.status === 524;
  }
  return caught instanceof TypeError || (caught instanceof DOMException && caught.name === 'AbortError');
}

export const http = { request };

export default request;
