/**
 * Terms of service.
 *
 * ================================================================
 * THIS IS PLACEHOLDER TEXT AND IT IS NOT FIT TO LAUNCH WITH.
 * ================================================================
 *
 * It is written to be honest about what the product does, which makes it a
 * useful brief for a lawyer - but it has not been reviewed by one, and it
 * must be before a single real user signs up.
 *
 * For a product handling mental health information the specific gaps are:
 *
 *   - Which entity is the data controller, and where it is established.
 *   - The lawful basis for processing special-category health data in every
 *     market it launches in. GDPR Article 9 and, in the UK, the DPA 2018
 *     Schedule 1 conditions.
 *   - Whether it is a medical device. In the EU this turns on the MDR's
 *     definition and on whether the app claims a therapeutic purpose. The
 *     wording of the marketing pages is part of that assessment, which is
 *     why they carefully make no outcome claims.
 *   - The relationship between MindSpace and the psychiatrists: are they
 *     independent practitioners using a platform, or are we providing care?
 *     This determines who carries clinical liability and what insurance is
 *     required.
 *   - Consumer law: the statutory cancellation period, and the fact that a
 *     mental health product cannot rely on the "digital content" exemption
 *     the way a game can.
 *   - HIPAA, if there is ever a US clinical deployment. It probably does not
 *     apply to a direct-to-consumer app, and "probably" is not good enough.
 *
 * See LAUNCH_CHECKLIST.md, where this is item one.
 */
import { Link } from 'react-router-dom';
import { ThemeSwitcher } from '../components/ui/ThemeSwitcher';

export function TermsPage() {
  return (
    <div className="page page--narrow">
      {/* These pages have no navigation bar of their own, so the
          theme control gets its own row rather than being absent. */}
      <div className="page-toolbar">
        <Link to="/">← MindSpace</Link>
        <ThemeSwitcher />
      </div>

      <header className="page-header">
        <h1>Terms of service</h1>
        <p className="page-header__subtitle">Last updated: not yet published.</p>
      </header>

      {/* Shown to users, not just left in a code comment. Somebody reading
          these terms deserves to know they are provisional. */}
      <div className="card" style={{
        borderColor: 'var(--warning)',
        background: 'var(--warning-subtle)',
        marginBottom: 'var(--space-6)',
      }}>
        <p><strong>These terms are a draft.</strong></p>
        <p className="muted" style={{ marginTop: 'var(--space-2)' }}>
          MindSpace is a demonstration project. This page describes honestly how
          the software behaves, but it has not been reviewed by a lawyer and it
          is not a contract you should rely on. Please do not put real health
          information into this system.
        </p>
      </div>

      <div className="card prose">
        <h2>1. What MindSpace is</h2>
        <p>
          MindSpace is a self-help tool. It lets you record how you are feeling,
          work through short exercises, talk with other members, use an
          automated assistant, and book appointments with psychiatrists who
          list themselves on the platform.
        </p>

        <h2>2. What MindSpace is not</h2>
        <p>
          <strong>It is not an emergency service.</strong> It cannot send help
          to you or contact anyone on your behalf. If you are in danger, use
          the services listed on our <Link to="/support">support page</Link>.
        </p>
        <p>
          <strong>It is not medical treatment.</strong> The exercises are
          self-help material. The assistant is a language model - it does not
          diagnose, does not prescribe, and can be confidently wrong. Nothing
          in the app is a substitute for professional care.
        </p>
        <p>
          <strong>It does not provide clinical care itself.</strong> The
          psychiatrists listed here are independent practitioners. We check
          that their licence details are genuine before they can appear in the
          directory. We do not supervise their clinical work, and the care they
          provide is a matter between you and them.
        </p>

        <h2>3. Your account</h2>
        <p>
          You must be 18 or over. You are responsible for keeping your password
          to yourself, and for what is posted from your account. Tell us
          straight away if you think somebody else has access to it - there is
          a "sign out everywhere" control in your settings for exactly this.
        </p>

        <h2>4. What you post</h2>
        <p>
          You keep ownership of what you write. You grant us the licence needed
          to store it and show it to the people you chose to show it to, and
          nothing beyond that.
        </p>
        <p>
          Posts can be reported and are reviewed by a person. Content that is
          removed is hidden rather than deleted, so that a decision can be
          reversed on appeal and so that a pattern of behaviour can be
          reviewed. You can see and appeal any decision made about your
          content.
        </p>

        <h2>5. Appointments and payment</h2>
        <p>
          Prices are shown before you book, and the practitioner sets them.
          Subscriptions renew automatically until cancelled; cancelling stops
          the next renewal and you keep access until the period you have paid
          for ends. A cancellation is not a refund of the current period.
        </p>

        <h2>6. Safety</h2>
        <p>
          The assistant looks for language suggesting immediate risk and, when
          it finds it, shows crisis resources. This is automated keyword
          matching. <strong>It will miss things and it will get things
          wrong.</strong> Please do not rely on it to notice that you need
          help.
        </p>
        <p>
          A record that a safety prompt was shown may be reviewed by our
          safety team. That record contains no part of what you wrote - only
          that something happened, when, and how serious the automated check
          judged it.
        </p>

        <h2>7. Ending it</h2>
        <p>
          You can delete your account at any time, on any plan, without asking
          anybody. What that removes and what we are required to keep is set
          out in the <Link to="/privacy">privacy notice</Link>.
        </p>

        <h2>8. Liability</h2>
        <p>
          As a demonstration project, MindSpace is provided as-is with no
          warranty. <em>A real launch needs a proper limitation of liability
          clause here, drafted for each market, and it needs to survive
          consumer law - which in most jurisdictions will not allow this
          section to say what a software company would like it to say.</em>
        </p>
      </div>
    </div>
  );
}
