/**
 * The privacy notice.
 *
 * ================================================================
 * PLACEHOLDER, LIKE THE TERMS. Must be reviewed by a lawyer.
 * ================================================================
 *
 * Unlike most privacy pages, the technical claims on this one are accurate -
 * they are written from the actual schema and code, not from a template. Where
 * something is not built, it says so rather than describing an intention.
 *
 * The specific claims below that a reviewer should check against the code:
 *   - "clinical notes are encrypted"      -> FieldEncryptionService, AES-GCM
 *   - "even an administrator cannot read" -> SecurityConfig + OwnershipGuard,
 *                                            and the tests in test_platform.sh
 *   - "we log every read of a note"       -> appointment_note_access_log
 *   - "safety records hold no message text" -> the safety_events table has no
 *                                            column for it
 */
import { Link } from 'react-router-dom';
import { ThemeSwitcher } from '../components/ui/ThemeSwitcher';

export function PrivacyPage() {
  return (
    <div className="page page--narrow">
      {/* These pages have no navigation bar of their own, so the
          theme control gets its own row rather than being absent. */}
      <div className="page-toolbar">
        <Link to="/">← MindSpace</Link>
        <ThemeSwitcher />
      </div>

      <header className="page-header">
        <h1>Privacy notice</h1>
        <p className="page-header__subtitle">
          What we store, who can see it, and how to get rid of it.
        </p>
      </header>

      <div className="card" style={{
        borderColor: 'var(--warning)',
        background: 'var(--warning-subtle)',
        marginBottom: 'var(--space-6)',
      }}>
        <p><strong>This notice is a draft.</strong></p>
        <p className="muted" style={{ marginTop: 'var(--space-2)' }}>
          The technical descriptions below are accurate to how the software
          actually works. The legal framing has not been reviewed. Please do
          not put real health information into this system.
        </p>
      </div>

      <div className="card prose">
        <h2>The short version</h2>
        <ul>
          <li>Your mood entries and notes are yours. We do not sell them, and there is no advertising in this product.</li>
          <li>Your practitioner sees your mood history only if you switch that on, for that specific person, and you can switch it off again.</li>
          <li>Clinical notes written by a psychiatrist are encrypted, and <strong>not even an administrator can read them</strong>.</li>
          <li>You can delete your account yourself, on any plan.</li>
        </ul>

        <h2>What we store</h2>
        <p>
          <strong>Your account:</strong> email address, display name, username,
          time zone, theme, and a hash of your password. The hash is Argon2id -
          the password itself is never stored and cannot be recovered from it,
          which is why a reset sets a new one rather than telling you the old.
        </p>
        <p>
          <strong>Your mood entries:</strong> a score from 1 to 5, an optional
          note, and the date in your own time zone.
        </p>
        <p>
          <strong>What you post:</strong> posts, comments and the images
          attached to them. Anonymous posts are stored without a visible link
          to your profile, but they are still linked internally - we have to be
          able to act on a report, and we would rather say so than imply an
          anonymity we do not provide.
        </p>
        <p>
          <strong>Assistant conversations:</strong> encrypted at rest.
          "Clearing" a conversation hides it from you and does not erase it,
          because a safety review may need it. Deleting your account does
          remove it.
        </p>
        <p>
          <strong>Appointments:</strong> who, when, the price, and whatever you
          wrote when booking.
        </p>
        <p>
          <strong>Security records:</strong> sign-in attempts and the IP
          address they came from, so we can detect somebody trying to break
          into your account.
        </p>

        <h2>Clinical notes</h2>
        <p>
          When a psychiatrist writes a note about a session, it is encrypted
          with a key the application holds and stored separately from the rest
          of your record. The access rules are stricter than anything else in
          the system:
        </p>
        <ul>
          <li>Only the practitioner who wrote it can read it.</li>
          <li>You can read it only if they choose to share it with you.</li>
          <li><strong>Administrators cannot read it at all.</strong> There is no override, no support tool, and no break-glass procedure. This was a deliberate decision: a privileged path that exists will eventually be used.</li>
          <li>Every read is written to an access log, including who and when.</li>
        </ul>

        <h2>Safety checks</h2>
        <p>
          Messages to the assistant are checked for language suggesting
          immediate risk. When something matches, we show you crisis resources
          and record that we did so.
        </p>
        <p>
          <strong>That record contains none of what you wrote.</strong> It holds
          the fact that a prompt was shown, the time, and how serious the
          automated check judged it. There is no column in that table for
          message text, so there is nothing for a reviewer to read even if they
          wanted to.
        </p>

        <h2>Who else sees anything</h2>
        <ul>
          <li><strong>Your practitioner:</strong> your mood history, only if you turned sharing on for them.</li>
          <li><strong>Moderators:</strong> only content that has been reported, and only posts, comments, library items and accounts. They cannot reach mood entries, clinical notes, or assistant conversations - that is enforced by a whitelist in the code, not by policy.</li>
          <li><strong>Our processors:</strong> hosting, object storage, the payment provider, error monitoring, and the assistant's model provider. <em>A real launch needs each one named here, with its location and a data processing agreement in place.</em></li>
        </ul>

        <h2>How long we keep it</h2>
        <p>
          Until you delete it, with two exceptions: security records are kept
          for a limited window because they are what protects your account, and
          payment records are kept as long as tax law requires.
          <em> The exact periods need to be set and stated here before launch.</em>
        </p>

        <h2>Your rights</h2>
        <p>
          You can see your data, correct it, export it, and delete it. Export
          is a paid-plan feature; deletion is available on every plan including
          free, because charging somebody to leave would be indefensible.
          Both are in <Link to="/app/settings">your settings</Link>.
        </p>

        <h2>What is not built yet</h2>
        <p>
          Being straight about this rather than describing intentions as
          features: uploaded files are <strong>not</strong> virus scanned, and
          video and audio are served as uploaded rather than transcoded. Both
          are listed in the project's launch checklist. Please do not upload
          anything you would mind other people receiving.
        </p>
      </div>
    </div>
  );
}
