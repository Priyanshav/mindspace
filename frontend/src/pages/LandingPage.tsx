/**
 * The marketing home page.
 *
 * Two constraints shaped this, and both come from the subject matter rather
 * than from marketing practice:
 *
 *   - No claims about outcomes. Not "feel better in 7 days", not "clinically
 *     proven". This product has no evidence base for either, and health
 *     claims are also regulated in most of the markets it would launch in.
 *   - The support link is above the fold. Somebody may arrive here from a
 *     search made at 3am and never sign up. That person matters more than the
 *     conversion rate.
 */
import { motion } from 'framer-motion';
import { Link } from 'react-router-dom';
import { LinkButton } from '../components/ui/Button';
import { fadeInUp, respectMotion, staggerChild, staggerContainer } from '../lib/animations';
import { useAuth } from '../context/AuthContext';
import './LandingPage.css';
import { ThemeSwitcher } from '../components/ui/ThemeSwitcher';

const FEATURES = [
  {
    icon: '📈',
    title: 'A week you can actually see',
    body: 'One tap a day, Monday to Sunday. Missed days stay visible as gaps '
      + 'rather than being smoothed over, because the gaps are information too.',
  },
  {
    icon: '🧘',
    title: 'Short guided exercises',
    body: 'Breathing, grounding and reframing practices that take two to ten '
      + 'minutes. No streak pressure and no notifications you did not ask for.',
  },
  {
    icon: '💬',
    title: 'A community that is moderated',
    body: 'Post under your name or anonymously. Every report is read by a '
      + 'person, and posts are hidden rather than silently deleted.',
  },
  {
    icon: '🩺',
    title: 'Verified psychiatrists',
    body: 'Browse practitioners whose licences we have checked, see their real '
      + 'availability, and book a video session at a price shown up front.',
  },
  {
    icon: '✨',
    title: 'Someone to think out loud with',
    body: 'An assistant for the in-between moments. It is a language model, '
      + 'not a clinician, and it says so.',
  },
  {
    icon: '🎨',
    title: 'Six themes, one of them for accessibility',
    body: 'Light, dark, two calm palettes, and a high-contrast theme that also '
      + 'turns off animation.',
  },
];

export function LandingPage() {
  const { user } = useAuth();

  return (
    <div className="landing">
      <header className="landing__nav">
        <Link to="/" className="landing__brand">
          <span aria-hidden="true">🧠</span> MindSpace
        </Link>
        <nav className="landing__nav-links" aria-label="Site">
          {/* Available before sign-up, not just after. Somebody who needs the
              high-contrast theme needs it to read this page too. */}
          <ThemeSwitcher />
          <Link to="/pricing">Pricing</Link>
          <Link to="/support" className="landing__support">Get support now</Link>
          {user ? (
            <LinkButton to="/app" size="sm">Go to your space</LinkButton>
          ) : (
            <>
              <Link to="/login">Sign in</Link>
              <LinkButton to="/signup" size="sm">Create an account</LinkButton>
            </>
          )}
        </nav>
      </header>

      <motion.section
        className="landing__hero"
        variants={fadeInUp}
        initial="hidden"
        animate="visible"
        transition={respectMotion()}
      >
        <h1 className="landing__title">A calmer place to look after your mind</h1>
        <p className="landing__subtitle">
          Track how you are doing, practise something that helps, talk to people
          who understand, and book a psychiatrist when you want one. In one
          place, at your own pace.
        </p>
        <div className="landing__actions">
          <LinkButton to="/signup" size="lg">Create a free account</LinkButton>
          <LinkButton to="/pricing" size="lg" variant="secondary">See what it costs</LinkButton>
        </div>
        <p className="landing__reassurance">
          Free to start. No card needed. Your mood history and your notes are
          yours - <Link to="/privacy">here is exactly what we store</Link>.
        </p>
      </motion.section>

      <motion.section
        className="landing__features"
        variants={staggerContainer}
        initial="hidden"
        whileInView="visible"
        /* `once` so the cards do not re-animate every time the user scrolls
           back up, which is distracting rather than delightful. */
        viewport={{ once: true, amount: 0.15 }}
      >
        {FEATURES.map((feature) => (
          <motion.article className="landing__feature" key={feature.title} variants={staggerChild}>
            <span className="landing__feature-icon" aria-hidden="true">{feature.icon}</span>
            <h2 className="landing__feature-title">{feature.title}</h2>
            <p className="landing__feature-body">{feature.body}</p>
          </motion.article>
        ))}
      </motion.section>

      {/* An honesty section rather than testimonials. There are no real users
          yet, and inventing quotes for a mental health product is not a thing
          we are going to do. */}
      <section className="landing__honest">
        <h2>What MindSpace is not</h2>
        <ul>
          <li>
            <strong>Not an emergency service.</strong> If you are in danger,
            please <Link to="/support">use a crisis line</Link> - they are
            staffed right now.
          </li>
          <li>
            <strong>Not therapy.</strong> The exercises are self-help tools.
            The assistant is a language model. Neither is treatment.
          </li>
          <li>
            <strong>Not a diagnosis.</strong> A mood graph is a record of what
            you told us, nothing more.
          </li>
        </ul>
      </section>

      <footer className="landing__footer">
        <div className="landing__footer-links">
          <Link to="/pricing">Pricing</Link>
          <Link to="/support">Get support</Link>
          <Link to="/privacy">Privacy</Link>
          <Link to="/terms">Terms</Link>
        </div>
        <p className="subtle">
          MindSpace is a demonstration project. Read{' '}
          <Link to="/terms">the terms</Link> before relying on it for anything.
        </p>
      </footer>
    </div>
  );
}
