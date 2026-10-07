/**
 * Request a password reset.
 *
 * WHY THE CONFIRMATION IS DELIBERATELY VAGUE
 * It says "if that address has an account, we have sent a link" whether or not
 * the address exists. Saying "no account found" would turn this form into a
 * way to test whether somebody has a MindSpace account - and for a mental
 * health product, the mere existence of an account is sensitive. Somebody
 * could check on a partner, an employee, or an applicant.
 *
 * The backend behaves the same way, so this page is not compensating for it -
 * they agree.
 */
import { useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../lib/endpoints';
import { Button } from '../components/ui/Button';
import './AuthPages.css';
import { ThemeSwitcher } from '../components/ui/ThemeSwitcher';

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [sent, setSent] = useState(false);

  async function handleSubmit(event: React.FormEvent) {
    event.preventDefault();
    setSubmitting(true);
    try {
      await api.auth.forgotPassword(email);
    } catch {
      // Swallowed on purpose. An error here would leak the same information
      // the vague message exists to protect: a 404 for an unknown address
      // tells the caller exactly what they wanted to know.
    } finally {
      setSubmitting(false);
      setSent(true);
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

        {sent ? (
          <>
            <h1 className="auth__title">Check your email</h1>
            <p className="muted">
              If <strong>{email}</strong> has a MindSpace account, we have sent
              it a link to set a new password. The link is good for one hour.
            </p>
            <p className="subtle" style={{ marginTop: 'var(--space-4)' }}>
              Nothing arrived? Check the spam folder, then{' '}
              <button
                type="button"
                className="auth__inline-button"
                onClick={() => setSent(false)}
              >
                try a different address
              </button>.
            </p>
            <div className="auth__links">
              <Link to="/login">Back to sign in</Link>
            </div>
          </>
        ) : (
          <>
            <h1 className="auth__title">Reset your password</h1>
            <p className="muted auth__lede">
              Tell us the address you signed up with.
            </p>
            <form onSubmit={handleSubmit} className="stack">
              <div className="field">
                <label className="field__label" htmlFor="forgot-email">Email</label>
                <input
                  id="forgot-email"
                  className="input"
                  type="email"
                  value={email}
                  onChange={(event) => setEmail(event.target.value)}
                  autoComplete="username"
                  required
                  autoFocus
                />
              </div>
              <Button type="submit" loading={submitting} fullWidth size="lg">
                Send me a link
              </Button>
            </form>
            <div className="auth__links">
              <Link to="/login">Back to sign in</Link>
            </div>
          </>
        )}
      </div>

      <p className="auth__support">
        Need help right now? <Link to="/support">Crisis lines are here</Link>.
      </p>
    </div>
  );
}
