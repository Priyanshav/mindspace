/**
 * Settings: theme, session security, mood sharing, and leaving.
 *
 * The theme picker is here rather than in a header dropdown because it is a
 * genuine accessibility control in this app, not a novelty - one of the five
 * themes exists specifically for low vision.
 */
import { useEffect, useState } from 'react';
import { ApiError } from '../lib/api';
import api from '../lib/endpoints';
import { useAuth } from '../context/AuthContext';
import { THEMES, useTheme } from '../context/ThemeContext';
import { AvatarUpload } from '../components/ui/AvatarUpload';
import { Button } from '../components/ui/Button';
import { Modal } from '../components/ui/Modal';
import { useToast } from '../components/ui/Toast';
import type { MoodShareResponse } from '../lib/types';
import './SettingsPage.css';

export function SettingsPage() {
  const { user, signOut } = useAuth();
  const { theme, setTheme } = useTheme();
  const { show } = useToast();

  const [shares, setShares] = useState<MoodShareResponse[]>([]);
  const [confirmSignOutEverywhere, setConfirmSignOutEverywhere] = useState(false);
  const [confirmDeleteAccount, setConfirmDeleteAccount] = useState(false);
  const [deletePassword, setDeletePassword] = useState('');
  const [deletingAccount, setDeletingAccount] = useState(false);

  useEffect(() => {
    api.mood.shares()
      .then(setShares)
      .catch(() => { /* An empty list is a fine fallback here. */ });
  }, []);

  async function signOutEverywhere() {
    try {
      await api.auth.logoutEverywhere();
      setConfirmSignOutEverywhere(false);
      // Signing out locally too. Leaving this tab signed in after "sign out
      // everywhere" would be exactly the wrong answer.
      await signOut();
    } catch {
      show('That did not work. Please try again.', 'danger');
    }
  }

  async function stopSharing(share: MoodShareResponse) {
    try {
      await api.mood.stopSharingWith(share.psychiatristProfileId);
      setShares((current) => current.filter((one) =>
        one.psychiatristProfileId !== share.psychiatristProfileId));
      show('They can no longer see your mood history.');
    } catch {
      show('We could not change that.', 'danger');
    }
  }

  async function deleteAccount() {
    setDeletingAccount(true);
    try {
      await api.users.deleteAccount(deletePassword);
      setConfirmDeleteAccount(false);
      setDeletePassword('');
      show('Your account has been deleted.');
      await signOut();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'We could not delete your account.', 'danger');
    } finally {
      setDeletingAccount(false);
    }
  }

  return (
    <div className="page page--narrow">
      <header className="page-header">
        <h1>Settings</h1>
      </header>

      <div className="stack stack--loose">
        {/* ---- Profile & photo ---- */}
        <section className="card">
          <h2>Profile</h2>
          <p className="muted" style={{ margin: 'var(--space-2) 0 var(--space-4)' }}>
            Add a photo or avatar shown next to your name across the platform.
          </p>
          <AvatarUpload />
        </section>

        {/* ---- Theme ---- */}
        <section className="card">
          <h2>Appearance</h2>
          <p className="muted" style={{ margin: 'var(--space-2) 0 var(--space-5)' }}>
            This is saved to your account, so it follows you to another device.
          </p>

          <div className="themes" role="radiogroup" aria-label="Theme">
            {THEMES.map((option) => (
              <button
                key={option.name}
                type="button"
                role="radio"
                aria-checked={theme === option.name}
                className={`theme-option ${theme === option.name ? 'theme-option--on' : ''}`}
                onClick={() => setTheme(option.name)}
              >
                <span className="theme-option__swatch" aria-hidden="true">
                  <span style={{ background: option.swatch[0] }} />
                  <span style={{ background: option.swatch[1] }} />
                </span>
                <span className="theme-option__text">
                  <span className="theme-option__label">{option.label}</span>
                  <span className="theme-option__description">{option.description}</span>
                </span>
              </button>
            ))}
          </div>
        </section>

        {/* ---- Mood sharing ----

            Listed explicitly, with a revoke button next to each one. Consent
            you cannot find and withdraw is not meaningful consent. */}
        <section className="card">
          <h2>Who can see your mood history</h2>
          {shares.length === 0 ? (
            <p className="muted" style={{ marginTop: 'var(--space-3)' }}>
              Nobody. Your mood entries are visible only to you until you
              choose to share them with a practitioner you are seeing.
            </p>
          ) : (
            <ul className="shares">
              {shares.map((share) => (
                <li className="shares__row" key={share.psychiatristProfileId}>
                  <div>
                    <strong>{share.psychiatristName}</strong>
                    <p className="subtle">
                      Can see your check-ins and notes
                    </p>
                  </div>
                  <Button variant="quiet" size="sm" onClick={() => void stopSharing(share)}>
                    Stop sharing
                  </Button>
                </li>
              ))}
            </ul>
          )}
        </section>

        {/* ---- Account ---- */}
        <section className="card">
          <h2>Your account</h2>
          <dl className="settings__facts">
            <div><dt>Email</dt><dd>{user?.email}</dd></div>
            <div><dt>Username</dt><dd>@{user?.username}</dd></div>
            <div><dt>Time zone</dt><dd>{user?.timezone}</dd></div>
            <div>
              <dt>Email confirmed</dt>
              <dd>{user?.emailVerified ? 'Yes' : 'Not yet'}</dd>
            </div>
          </dl>
          <p className="subtle" style={{ marginTop: 'var(--space-4)' }}>
            Your time zone decides which day a check-in belongs to, so it is
            worth keeping right if you move.
          </p>
        </section>

        {/* ---- Security ---- */}
        <section className="card">
          <h2>Security</h2>
          <p className="muted" style={{ margin: 'var(--space-2) 0 var(--space-4)' }}>
            If you think someone else has been in your account, this ends every
            session on every device, including this one.
          </p>
          <Button variant="secondary" onClick={() => setConfirmSignOutEverywhere(true)}>
            Sign out everywhere
          </Button>
        </section>

        {/* ---- Leaving ----

            Present and findable, not buried. Charging for deletion or hiding
            it behind a support email would be indefensible for this data. */}
        <section className="card settings__danger">
          <h2>Leaving</h2>
          <p className="muted" style={{ margin: 'var(--space-2) 0 var(--space-4)' }}>
            You can delete your account on any plan, including the free one,
            without asking anybody. It permanently removes your check-ins, your
            posts, your comments, and your assistant conversations.
          </p>
          <Button variant="danger" onClick={() => setConfirmDeleteAccount(true)}>
            Delete my account
          </Button>
        </section>
      </div>

      <Modal
        open={confirmSignOutEverywhere}
        onClose={() => setConfirmSignOutEverywhere(false)}
        title="Sign out everywhere?"
        size="sm"
        footer={
          <>
            <Button variant="secondary" onClick={() => setConfirmSignOutEverywhere(false)}>
              Cancel
            </Button>
            <Button variant="danger" onClick={() => void signOutEverywhere()}>
              Sign out everywhere
            </Button>
          </>
        }
      >
        <p>
          Every device will need to sign in again, including this one. Your
          data is untouched.
        </p>
      </Modal>

      <Modal
        open={confirmDeleteAccount}
        onClose={() => {
          if (deletingAccount) return;
          setConfirmDeleteAccount(false);
          setDeletePassword('');
        }}
        title="Delete your account?"
        size="sm"
        footer={
          <>
            <Button
              variant="secondary"
              disabled={deletingAccount}
              onClick={() => {
                setConfirmDeleteAccount(false);
                setDeletePassword('');
              }}
            >
              Cancel
            </Button>
            <Button
              variant="danger"
              loading={deletingAccount}
              onClick={() => void deleteAccount()}
            >
              Delete permanently
            </Button>
          </>
        }
      >
        <div className="stack">
          <p className="muted">
            This permanently deletes your mood check-ins, posts, comments, and
            assistant conversations, and signs you out everywhere. It cannot be
            undone.
          </p>
          <div className="field">
            <label className="field__label" htmlFor="delete-account-password">
              Confirm with your current password
            </label>
            <input
              id="delete-account-password"
              className="input"
              type="password"
              value={deletePassword}
              onChange={(event) => setDeletePassword(event.target.value)}
              autoComplete="current-password"
              placeholder="Your password"
            />
          </div>
        </div>
      </Modal>
    </div>
  );
}
