/**
 * The support page, reachable from the top bar on every screen.
 *
 * Deliberately available signed out and signed in, and it does not depend on
 * anything except the anonymous /api/support/resources endpoint - so it works
 * when the rest of the app does not.
 */
import { CrisisSupportBanner } from '../components/safety/CrisisSupportBanner';
import { Link } from 'react-router-dom';
import { ThemeSwitcher } from '../components/ui/ThemeSwitcher';

export function SupportPage() {
  return (
    <div className="page page--narrow">
      {/* These pages have no navigation bar of their own, so the
          theme control gets its own row rather than being absent. */}
      <div className="page-toolbar">
        <Link to="/">← MindSpace</Link>
        <ThemeSwitcher />
      </div>

      <header className="page-header">
        <h1>Getting help now</h1>
        <p className="page-header__subtitle">
          These are real, free, confidential services staffed by people. You do
          not need to be in crisis to call one.
        </p>
      </header>

      {/* `requested`, not `detected`: the user came here themselves, so the
          opening line should not imply we inferred anything about them. */}
      <CrisisSupportBanner reason="requested" />

      <div className="card prose" style={{ marginTop: 'var(--space-6)' }}>
        <h2>What MindSpace is not</h2>
        <p>
          MindSpace is not an emergency service and cannot send help to you.
          The assistant is a language model, not a clinician - it does not
          diagnose, it cannot prescribe, and it is not a substitute for talking
          to a person.
        </p>
        <p>
          The psychiatrists in our directory are verified practitioners, but
          appointments are scheduled - they are not an urgent route to care.
          If you need someone today, use one of the lines above.
        </p>

        <h2>If you are worried about someone else</h2>
        <p>
          Every service listed above will talk to you about somebody you are
          worried about, not only about yourself. You do not need their
          permission to ask for advice.
        </p>
      </div>
    </div>
  );
}
