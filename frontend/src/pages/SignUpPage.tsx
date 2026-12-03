/**
 * Create an account.
 *
 * WHY THE CONSENT CHECKBOXES ARE SEPARATE
 * There are two, not one: accepting the terms, and consenting to health data
 * processing. They are separate because they are legally different things.
 * Mood entries and clinical notes are special-category personal data under
 * GDPR, and consent for that has to be specific and freely given - it cannot
 * be bundled into "I agree to the terms".
 *
 * Neither is pre-ticked. A pre-ticked consent box is not consent.
 *
 * The backend enforces both; see SignupRequest.
 */
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError } from '../lib/api';
import { submitWithWakeup, useBackendWarmup } from '../lib/warmup';
import { useAuth } from '../context/AuthContext';
import { Button } from '../components/ui/Button';
import './AuthPages.css';
import { ThemeSwitcher } from '../components/ui/ThemeSwitcher';

export function SignUpPage() {
  const { signUp } = useAuth();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [username, setUsername] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [password, setPassword] = useState('');
  const [applyAsPsychiatrist, setApplyAsPsychiatrist] = useState(false);
  const [acceptedTerms, setAcceptedTerms] = useState(false);
  const [consentedToHealthData, setConsentedToHealthData] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const warmupStatus = useBackendWarmup();

  async function handleSubmit(event: React.FormEvent) {
    event.preventDefault();
    setSubmitting(true);
    setStatusMessage(null);
    setError(null);
    setFieldErrors({});
    try {
      const payload = {
        email,
        username,
        displayName,
        password,
        /* The browser knows the user's zone; the server uses it to decide what
           "today" means for their mood entries. Sending it at signup means
           their first check-in lands on the right day without them being
           asked a question they should not have to think about. */
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
        applyAsPsychiatrist,
        acceptedTerms,
        consentedToHealthDataProcessing: consentedToHealthData,
      };
      await submitWithWakeup(
        () => signUp(payload),
        setStatusMessage,
        'creating your account',
      );
      navigate('/app', { replace: true });
    } catch (caught) {
      if (caught instanceof ApiError) {
        setError(caught.message);
        setFieldErrors(caught.fieldErrors);
      } else {
        setError('We could not create your account. Please try again.');
      }
    } finally {
      setStatusMessage(null);
      setSubmitting(false);
    }
  }

  return (
    <div className="auth">
      <div className="auth__card auth__card--wide">
        {/* The brand and the theme switcher share a row, so the control is
            reachable on the one screen a person with low vision has to get
            through before they can reach Settings at all. */}
        <div className="auth__top">
          <Link to="/" className="auth__brand">
            <span aria-hidden="true">🧠</span> MindSpace
          </Link>
          <ThemeSwitcher />
        </div>
        <h1 className="auth__title">Create your account</h1>
        <p className="muted auth__lede">
          Free, and you can delete everything at any time.
        </p>

        {(statusMessage || warmupStatus === 'waking') && (
          <p className="auth__status" role="status" aria-live="polite">
            {statusMessage ?? 'Starting up the server after inactivity — this first load can take up to a minute...'}
          </p>
        )}

        <form onSubmit={handleSubmit} className="stack">
          <div className="field">
            <label className="field__label" htmlFor="signup-email">Email</label>
            <input
              id="signup-email"
              className="input"
              type="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              autoComplete="username"
              aria-invalid={Boolean(fieldErrors.email)}
              required
            />
            {fieldErrors.email && <p className="field__error" role="alert">{fieldErrors.email}</p>}
          </div>

          <div className="field">
            <label className="field__label" htmlFor="signup-display-name">
              What should we call you?
            </label>
            <span className="field__hint">Shown on your posts. A first name is fine.</span>
            <input
              id="signup-display-name"
              className="input"
              value={displayName}
              onChange={(event) => setDisplayName(event.target.value)}
              autoComplete="name"
              aria-invalid={Boolean(fieldErrors.displayName)}
              required
            />
            {fieldErrors.displayName && (
              <p className="field__error" role="alert">{fieldErrors.displayName}</p>
            )}
          </div>

          <div className="field">
            <label className="field__label" htmlFor="signup-username">Username</label>
            <span className="field__hint">
              Lowercase letters, numbers and underscores. This is your public handle.
            </span>
            <input
              id="signup-username"
              className="input"
              value={username}
              onChange={(event) => setUsername(event.target.value.toLowerCase())}
              autoComplete="off"
              aria-invalid={Boolean(fieldErrors.username)}
              required
            />
            {fieldErrors.username && (
              <p className="field__error" role="alert">{fieldErrors.username}</p>
            )}
          </div>

          <div className="field">
            <label className="field__label" htmlFor="signup-password">Password</label>
            <span className="field__hint">
              At least 12 characters. A short phrase is easier to remember and
              harder to guess than a mangled word.
            </span>
            <input
              id="signup-password"
              className="input"
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              autoComplete="new-password"
              minLength={12}
              aria-invalid={Boolean(fieldErrors.password)}
              required
            />
            {fieldErrors.password && (
              <p className="field__error" role="alert">{fieldErrors.password}</p>
            )}
          </div>

          <label className="auth__checkbox">
            <input
              type="checkbox"
              checked={applyAsPsychiatrist}
              onChange={(event) => setApplyAsPsychiatrist(event.target.checked)}
            />
            <span>
              I am a psychiatrist and want to offer appointments
              <span className="field__hint">
                {' '}Your account starts with no practitioner access at all. We
                will ask for your licence details and check them before you can
                appear in the directory.
              </span>
            </span>
          </label>

          <fieldset className="auth__consents">
            <legend className="field__label">Before you continue</legend>

            <label className="auth__checkbox">
              <input
                type="checkbox"
                checked={acceptedTerms}
                onChange={(event) => setAcceptedTerms(event.target.checked)}
                required
              />
              <span>
                I have read and accept the <Link to="/terms">terms of service</Link>.
              </span>
            </label>

            <label className="auth__checkbox">
              <input
                type="checkbox"
                checked={consentedToHealthData}
                onChange={(event) => setConsentedToHealthData(event.target.checked)}
                required
              />
              <span>
                I agree to MindSpace storing the mood entries, notes and
                messages I choose to write, as described in the{' '}
                <Link to="/privacy">privacy notice</Link>.
                <span className="field__hint">
                  {' '}This is health information, so we ask for it separately.
                  You can withdraw it and delete your data at any time.
                </span>
              </span>
            </label>
          </fieldset>

          {error && <p className="field__error" role="alert">{error}</p>}

          <Button type="submit" loading={submitting} fullWidth size="lg">
            Create my account
          </Button>
        </form>

        <div className="auth__links">
          <span className="subtle">
            Already have an account? <Link to="/login">Sign in</Link>
          </span>
        </div>
      </div>

      <p className="auth__support">
        Need help right now? <Link to="/support">Crisis lines are here</Link>.
      </p>
    </div>
  );
}
