/**
 * The frame around every signed-in page: sidebar, top bar, content, footer.
 *
 * Also the home of two things that are easy to leave out and awkward to add
 * later: the skip link, and the route-change announcement for screen readers.
 */
import { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import { AnimatePresence, motion } from 'framer-motion';
import { useAuth } from '../../context/AuthContext';
import api from '../../lib/endpoints';
import { respectMotion, pageTransition } from '../../lib/animations';
import { Avatar } from '../ui/Avatar';
import { visibleSections } from './navigation';
import './AppShell.css';
import { ThemeSwitcher } from '../ui/ThemeSwitcher';

export function AppShell() {
  const { user, can, hasAnyRole, signOut } = useAuth();
  const location = useLocation();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);

  const sections = visibleSections(can, hasAnyRole);

  /* Close the mobile drawer on navigation. Without this it stays open over
     the page the user just chose, which feels like the tap did nothing. */
  useEffect(() => {
    setDrawerOpen(false);
  }, [location.pathname]);

  /* The unread badge. Polled rather than pushed: a websocket for a number
     that changes a few times a day is a lot of infrastructure, and a 60
     second poll is indistinguishable to the user. */
  useEffect(() => {
    let cancelled = false;

    async function loadCount() {
      try {
        const result = await api.notifications.unreadCount();
        if (!cancelled) setUnreadCount(result.unreadCount);
      } catch {
        // A failed count is not worth telling anyone about. The badge just
        // does not update.
      }
    }

    loadCount();
    const timer = window.setInterval(loadCount, 60_000);
    return () => {
      cancelled = true;
      window.clearInterval(timer);
    };
  }, [location.pathname]);

  return (
    <div className="shell">
      {/* First focusable element on the page. A keyboard user should not have
          to tab through twenty navigation links to reach the content. */}
      <a className="skip-link" href="#main">Skip to main content</a>

      <header className="shell__topbar">
        <button
          type="button"
          className="shell__menu-button"
          onClick={() => setDrawerOpen((open) => !open)}
          aria-expanded={drawerOpen}
          aria-controls="shell-nav"
          aria-label={drawerOpen ? 'Close the menu' : 'Open the menu'}
        >
          <span aria-hidden="true">{drawerOpen ? '✕' : '☰'}</span>
        </button>

        <Link to="/app" className="shell__brand">
          <span className="shell__brand-mark" aria-hidden="true">🧠</span>
          <span className="shell__brand-name">MindSpace</span>
        </Link>

        <div className="shell__topbar-actions">
          {/* The support link is permanently in the top bar, on every page.
              Somebody who needs it should never have to go looking, and it
              must not be buried in a menu. */}
          <Link to="/support" className="shell__support-link">
            Get support now
          </Link>

          {/* Same reasoning as the support link, for the same kind of reason.
              The full picker with descriptions is still in Settings, but a
              person who finds the current theme hard to read should not have
              to navigate three screens in it to change it. */}
          <ThemeSwitcher />

          <Link to="/app/notifications" className="shell__icon-link" aria-label={
            unreadCount > 0
              ? `Notifications, ${unreadCount} unread`
              : 'Notifications'
          }>
            <span aria-hidden="true">🔔</span>
            {unreadCount > 0 && (
              <span className="shell__badge" aria-hidden="true">
                {unreadCount > 9 ? '9+' : unreadCount}
              </span>
            )}
          </Link>

          {user && (
            <Link to="/app/settings" className="shell__account" aria-label="Your settings">
              <Avatar name={user.displayName} src={user.avatarUrl} size="sm" />
              <span className="shell__account-name">{user.displayName}</span>
            </Link>
          )}
        </div>
      </header>

      <div className="shell__body">
        <nav
          id="shell-nav"
          className={`shell__nav ${drawerOpen ? 'shell__nav--open' : ''}`}
          aria-label="Main navigation"
        >
          {sections.map((section, sectionIndex) => (
            <div className="shell__nav-section" key={section.title ?? `section-${sectionIndex}`}>
              {section.title && (
                <h2 className="shell__nav-title">{section.title}</h2>
              )}
              <ul className="shell__nav-list">
                {section.items.map((item) => (
                  <li key={item.to}>
                    <NavLink
                      to={item.to}
                      /* `end` on the dashboard only, so /app does not stay
                         highlighted while /app/mood is open. */
                      end={item.to === '/app'}
                      className={({ isActive }) =>
                        `shell__nav-link ${isActive ? 'shell__nav-link--active' : ''}`}
                    >
                      <span className="shell__nav-icon" aria-hidden="true">{item.icon}</span>
                      <span>{item.label}</span>
                    </NavLink>
                  </li>
                ))}
              </ul>
            </div>
          ))}

          <div className="shell__nav-footer">
            <button type="button" className="shell__signout" onClick={() => void signOut()}>
              Sign out
            </button>
          </div>
        </nav>

        <main id="main" className="shell__main">
          {/* AnimatePresence keyed on the path, so each route fades rather
              than snapping. `mode="wait"` would be smoother but delays the
              new page by the length of the exit animation, which makes
              navigation feel sluggish. */}
          <AnimatePresence mode="popLayout" initial={false}>
            <motion.div
              key={location.pathname}
              variants={pageTransition}
              initial="hidden"
              animate="visible"
              transition={respectMotion()}
            >
              <Outlet />
            </motion.div>
          </AnimatePresence>
        </main>
      </div>

      {/* A single-page app does not reload, so a screen reader is never told
          the page changed. This announces it. Visually hidden and polite, so
          it waits for a natural pause. */}
      <div className="sr-only" role="status" aria-live="polite">
        {`Navigated to ${document.title}`}
      </div>
    </div>
  );
}
