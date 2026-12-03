/**
 * Sign in.
 *
 * The error handling is the interesting part. The backend deliberately returns
 * the same message for "no such account" and "wrong password", because saying
 * which would let anyone test whether an address has a MindSpace account -
 * and for this product, the existence of an account is itself sensitive
 * information. So this page shows whatever the server says rather than trying
 * to be more helpful than it.
 */
import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ApiError } from '../lib/api';
import { submitWithWakeup, useBackendWarmup } from '../lib/warmup';
import { useAuth } from '../context/AuthContext';
import { Button } from '../components/ui/Button';
import './AuthPages.css';
import { ThemeSwitcher } from '../components/ui/ThemeSwitcher';

interface LocationState {
  from?: string;
}

export function SignInPage() {
  const { signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [rememberMe, setRememberMe] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const warmupStatus = useBackendWarmup();

  async function handleSubmit(event: React.FormEvent) {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    setStatusMessage(null);
    try {
      await submitWithWakeup(
        () => signIn({ email, password, rememberMe }),
        setStatusMessage,
        'signing you in',
      );
      // Back to wherever they were headed before being asked to sign in.
      const state = location.state as LocationState | null;
      navigate(state?.from ?? '/app', { replace: true });
    } catch (caught) {
      setError(caught instanceof ApiError
        ? caught.message
        : 'We could not sign you in. Please check your connection and try again.');
    } finally {
      setStatusMessage(null);
      setSubmitting(false);
    }
  }

  return (
    <div className="auth">
      <div className="auth__card">
        {/* The brand and the theme switcher share a row, so the control is
            reachable on the one screen a person with low vision has to get
            through before they can reach Settings at all. */}
        <div className="auth__top">
          <Link to="/" className="auth__brand">
            <span aria-hidden="true">🧠</span> MindSpace
          </Link>
          <ThemeSwitcher />
        </div>
        <h1 className="auth__title">Welcome back</h1>

        {(statusMessage || warmupStatus === 'waking') && (
          <p className="auth__status" role="status" aria-live="polite">
            {statusMessage ?? 'Starting up the server after inactivity — this first load can take up to a minute...'}
          </p>
        )}

        <form onSubmit={handleSubmit} className="stack">
          <div className="field">
            <label className="field__label" htmlFor="signin-email">Email</label>
            <input
              id="signin-email"
              className="input"
              type="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              /* The browser's own autofill needs these exact names to offer
                 a saved password. Getting them wrong makes password managers
                 silently useless. */
              autoComplete="username"
              required
              autoFocus
            />
          </div>

          <div className="field">
            <label className="field__label" htmlFor="signin-password">Password</label>
            <input
              id="signin-password"
              className="input"
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              autoComplete="current-password"
              required
            />
          </div>

          <label className="auth__remember">
            <input
              type="checkbox"
              checked={rememberMe}
              onChange={(event) => setRememberMe(event.target.checked)}
            />
            <span>
              Keep me signed in
              {/* Said plainly, because a shared or family computer is a real
                  scenario for this product in particular. */}
              <span className="field__hint"> Not on a shared computer.</span>
            </span>
          </label>

          {error && (
            /* role="alert" so it is announced. Placed above the button, where
               the eye already is after a failed submit. */
            <p className="field__error" role="alert">{error}</p>
          )}

          <Button type="submit" loading={submitting} fullWidth size="lg">
            Sign in
          </Button>
        </form>

        <div className="auth__links">
          <Link to="/forgot-password">I have forgotten my password</Link>
          <span className="subtle">
            New here? <Link to="/signup">Create an account</Link>
          </span>
        </div>
      </div>

      {/* Present even on the sign-in page. Somebody in trouble should not have
          to remember their password first. */}
      <p className="auth__support">
        Need help right now? <Link to="/support">Crisis lines are here</Link>.
      </p>
    </div>
  );
}
