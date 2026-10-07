/**
 * The 404 page.
 *
 * Written with a little more care than a 404 usually gets, because of where
 * people arrive from: a bookmark to a page that moved, or a link somebody
 * shared. Someone who came here looking for help should not hit a dead end,
 * so the support link is on it.
 */
import { Link } from 'react-router-dom';
import { LinkButton } from '../components/ui/Button';
import { useAuth } from '../context/AuthContext';

export function NotFound() {
  const { user } = useAuth();

  return (
    <div className="page page--narrow">
      <div className="stack" style={{ textAlign: 'center', paddingTop: 'var(--space-12)' }}>
        <p className="subtle">Error 404</p>
        <h1>We could not find that page</h1>
        <p className="muted">
          The link may be out of date, or the page may have moved. Nothing has
          happened to your account or your data.
        </p>

        <div className="row" style={{ justifyContent: 'center', marginTop: 'var(--space-4)' }}>
          <LinkButton to={user ? '/app' : '/'}>
            {user ? 'Back to today' : 'Back to the home page'}
          </LinkButton>
          <LinkButton to="/support" variant="secondary">
            Get support
          </LinkButton>
        </div>

        <p className="subtle" style={{ marginTop: 'var(--space-8)' }}>
          If you followed a link from somewhere in MindSpace, please{' '}
          <Link to="/support">tell us</Link> - a broken internal link is our
          mistake, not yours.
        </p>
      </div>
    </div>
  );
}
