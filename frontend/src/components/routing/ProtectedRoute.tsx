/**
 * A route that needs a signed-in user, and optionally a permission.
 *
 * ONE THING THIS HAS TO GET RIGHT
 * It must wait for `loading` before deciding. Without that check, a signed-in
 * user pressing reload is redirected to /login for the fraction of a second
 * before their session restores - and then bounced back. It looks exactly like
 * being randomly logged out, and it is the single most common bug in
 * client-side auth.
 *
 * And once more: this is routing, not security. The server re-checks every
 * request. Someone who forces their way past this sees a page that fails to
 * load its data with a 403.
 */
import { Navigate, useLocation } from 'react-router-dom';
import type { ReactNode } from 'react';
import { useAuth } from '../../context/AuthContext';
import { FullPageSpinner } from '../ui/FullPageSpinner';

interface ProtectedRouteProps {
  children: ReactNode;
  /** If set, the user must hold this permission as well as being signed in. */
  requires?: string;
}

export function ProtectedRoute({ children, requires }: ProtectedRouteProps) {
  const { user, loading, can } = useAuth();
  const location = useLocation();

  if (loading) {
    return <FullPageSpinner label="Getting things ready" />;
  }

  if (!user) {
    /* `state` carries where they were trying to go, so signing in returns
       them there instead of dumping them on the dashboard. `replace` keeps
       the failed URL out of history, so Back does not retry it. */
    return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  }

  if (requires && !can(requires)) {
    return <Navigate to="/app" replace />;
  }

  return <>{children}</>;
}
