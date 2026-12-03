/**
 * Every route in the application.
 *
 * Laid out so the access rules are readable top to bottom: public pages
 * first, then authentication, then the signed-in app, then practitioner
 * pages, then staff. A reviewer asking "what can a signed-out person reach?"
 * should be able to answer it from this one file.
 *
 * WHY LAZY LOADING IS NOT USED HERE
 * React.lazy would shrink the first download. It also introduces a loading
 * state on every navigation, and this app is not large enough for that trade
 * to pay off - the whole bundle is smaller than a single photo in the feed.
 * If it grows, the staff and practitioner sections are the right things to
 * split out first, because most users never open them. There is a note about
 * this in README.md rather than a premature optimisation here.
 */
import { useEffect } from 'react';
import { Route, Routes } from 'react-router-dom';
import { AppShell } from './components/layout/AppShell';
import { ProtectedRoute } from './components/routing/ProtectedRoute';
import { warmBackend } from './lib/api';
import { PERMISSIONS } from './lib/permissions';

/* Public */
import { LandingPage } from './pages/LandingPage';
import { PricingPage } from './pages/PricingPage';
import { SupportPage } from './pages/SupportPage';
import { TermsPage } from './pages/TermsPage';
import { PrivacyPage } from './pages/PrivacyPage';
import { NotFound } from './pages/NotFound';

/* Authentication */
import { SignInPage } from './pages/SignInPage';
import { SignUpPage } from './pages/SignUpPage';
import { ForgotPasswordPage } from './pages/ForgotPasswordPage';

/* The signed-in app */
import { DashboardPage } from './pages/DashboardPage';
import { MoodPage } from './pages/MoodPage';
import { FeedPage } from './pages/FeedPage';
import { ExercisesPage } from './pages/ExercisesPage';
import { LibraryPage } from './pages/LibraryPage';
import { AssistantPage } from './pages/AssistantPage';
import { PsychiatristsPage } from './pages/PsychiatristsPage';
import { PsychiatristProfilePage } from './pages/PsychiatristProfilePage';
import { AppointmentsPage } from './pages/AppointmentsPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { SettingsPage } from './pages/SettingsPage';
import { BillingPage } from './pages/BillingPage';

/* Practitioner */
import { PractitionerDiaryPage } from './pages/practice/PractitionerDiaryPage';
import { AvailabilityPage } from './pages/practice/AvailabilityPage';
import { PractitionerProfilePage } from './pages/practice/PractitionerProfilePage';

/* Staff */
import { ModerationPage } from './pages/staff/ModerationPage';
import { SafetyPage } from './pages/staff/SafetyPage';
import { ContentReviewPage } from './pages/staff/ContentReviewPage';
import { ApplicationsPage } from './pages/staff/ApplicationsPage';

export function App() {
  useEffect(() => {
    void warmBackend();
  }, []);

  return (
    <Routes>
      {/* ---- Public. Reachable signed out. ---- */}
      <Route path="/" element={<LandingPage />} />
      <Route path="/pricing" element={<PricingPage />} />
      <Route path="/terms" element={<TermsPage />} />
      <Route path="/privacy" element={<PrivacyPage />} />
      {/* Support is public on purpose, and stays public. See SupportPage. */}
      <Route path="/support" element={<SupportPage />} />

      {/* ---- Authentication ---- */}
      <Route path="/login" element={<SignInPage />} />
      <Route path="/signup" element={<SignUpPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />

      {/* ---- The signed-in app ----

           The shell is the layout route: it draws the navigation and renders
           whichever child matched. Wrapping the shell rather than each page
           means the guard runs once, and the navigation is never briefly
           visible to a signed-out visitor. */}
      <Route
        path="/app"
        element={<ProtectedRoute><AppShell /></ProtectedRoute>}
      >
        <Route index element={<DashboardPage />} />
        <Route path="mood" element={<MoodPage />} />
        <Route path="feed" element={<FeedPage />} />
        <Route path="exercises" element={<ExercisesPage />} />
        <Route path="library" element={<LibraryPage />} />
        <Route path="assistant" element={<AssistantPage />} />
        <Route path="psychiatrists" element={<PsychiatristsPage />} />
        <Route path="psychiatrists/:profileId" element={<PsychiatristProfilePage />} />
        <Route path="appointments" element={<AppointmentsPage />} />
        <Route path="notifications" element={<NotificationsPage />} />
        <Route path="settings" element={<SettingsPage />} />
        <Route path="billing" element={<BillingPage />} />
      </Route>

      {/* ---- Practitioner ----

           Each of these names the permission it needs, rather than a role.
           That is what lets a permission be moved between roles in the
           database without editing this file. */}
      <Route
        path="/practice"
        element={<ProtectedRoute><AppShell /></ProtectedRoute>}
      >
        <Route
          path="diary"
          element={
            <ProtectedRoute requires={PERMISSIONS.APPOINTMENT_MANAGE_OWN}>
              <PractitionerDiaryPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="availability"
          element={
            <ProtectedRoute requires={PERMISSIONS.AVAILABILITY_WRITE_OWN}>
              <AvailabilityPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="profile"
          element={
            <ProtectedRoute requires={PERMISSIONS.PSYCHIATRIST_PROFILE_WRITE_OWN}>
              <PractitionerProfilePage />
            </ProtectedRoute>
          }
        />
      </Route>

      {/* ---- Staff ---- */}
      <Route
        path="/staff"
        element={<ProtectedRoute><AppShell /></ProtectedRoute>}
      >
        <Route
          path="moderation"
          element={
            <ProtectedRoute requires={PERMISSIONS.MODERATION_QUEUE_READ}>
              <ModerationPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="safety"
          element={
            <ProtectedRoute requires={PERMISSIONS.SAFETY_EVENTS_READ}>
              <SafetyPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="content"
          element={
            <ProtectedRoute requires={PERMISSIONS.CONTENT_REVIEW_USER_UPLOADS}>
              <ContentReviewPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="applications"
          element={
            <ProtectedRoute requires={PERMISSIONS.PSYCHIATRIST_VERIFICATION_DECIDE}>
              <ApplicationsPage />
            </ProtectedRoute>
          }
        />
      </Route>

      {/* Anything else. Must be last - it matches everything. */}
      <Route path="*" element={<NotFound />} />
    </Routes>
  );
}
