/**
 * "Today" - the page most users open and then close again.
 *
 * WHAT IT IS FOR
 * One question, answered in one screen: how am I doing, and is there anything
 * waiting for me? The check-in is at the top because it is the daily habit the
 * rest of the product depends on.
 *
 * WHY THE REQUESTS RUN IN PARALLEL
 * Four independent calls, fired together with Promise.allSettled rather than
 * awaited in sequence. `allSettled` and not `all`, because these must fail
 * independently: if the appointments service is down, the mood check-in still
 * has to work. With `all`, one rejection empties the whole page.
 */
import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { motion } from 'framer-motion';
import api from '../lib/endpoints';
import { cardIn, respectMotion } from '../lib/animations';
import { formatDateTime, minutesUntil } from '../lib/dates';
import { useAuth } from '../context/AuthContext';
import { PERMISSIONS } from '../lib/permissions';
import { MoodCheckIn } from '../components/mood/MoodCheckIn';
import { MoodWeekGraph } from '../components/mood/MoodWeekGraph';
import { Badge, humaniseStatus, statusTone } from '../components/ui/Badge';
import { EmptyState } from '../components/ui/EmptyState';
import { LinkButton } from '../components/ui/Button';
import { SkeletonGroup, SkeletonMoodWeek, SkeletonText } from '../components/ui/Skeleton';
import type {
  AppointmentResponse,
  MoodEntryResponse,
  MoodInsightsResponse,
  WeeklyMoodResponse,
} from '../lib/types';
import './DashboardPage.css';

/** Splits the day into three, for the greeting. */
function greetingFor(hour: number): string {
  if (hour < 12) return 'Good morning';
  if (hour < 18) return 'Good afternoon';
  return 'Good evening';
}

export function DashboardPage() {
  const { user, can } = useAuth();

  const [week, setWeek] = useState<WeeklyMoodResponse | null>(null);
  const [todaysEntry, setTodaysEntry] = useState<MoodEntryResponse | null>(null);
  const [insights, setInsights] = useState<MoodInsightsResponse | null>(null);
  const [appointments, setAppointments] = useState<AppointmentResponse[]>([]);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    /*
     * Only ask for what this user is allowed to have.
     *
     * A moderator has no appointment permissions, so calling
     * /api/appointments/mine for them was a guaranteed 403 on every single
     * dashboard load. Promise.allSettled swallowed it and the page looked
     * fine, which is exactly the problem: the browser console filled with
     * red on a normal page view, so a genuine 403 had nowhere to stand out.
     *
     * Firing a request you already know will be refused also trains people
     * to ignore permission errors in the logs.
     */
    const canSeeAppointments = can(PERMISSIONS.APPOINTMENT_READ_OWN);

    const [weekResult, todayResult, insightsResult, appointmentsResult] =
      await Promise.allSettled([
        api.mood.week(),
        api.mood.today(),
        api.mood.insights(),
        canSeeAppointments ? api.appointments.mine() : Promise.resolve([]),
      ]);

    if (weekResult.status === 'fulfilled') setWeek(weekResult.value);
    if (insightsResult.status === 'fulfilled') setInsights(insightsResult.value);
    if (appointmentsResult.status === 'fulfilled') setAppointments(appointmentsResult.value);

    /* GET /api/mood/today answers with an object that either holds the entry
       or says there is not one, so the empty case is a normal 200 rather than
       a 404 the client has to treat as success. */
    if (todayResult.status === 'fulfilled') {
      /* No cast. This used to be `as { logged?: boolean; entry?: ... }`,
         which is the client guessing at a shape the server never declared -
         and a cast silences the compiler whether the guess is right or not.
         TodaysMoodResponse is generated from the Java record now. */
      const payload = todayResult.value;
      setTodaysEntry(payload.logged && payload.entry ? payload.entry : null);
    }

    setLoading(false);
  }, [can]);

  useEffect(() => {
    void load();
  }, [load]);

  /** After a check-in, refresh the week and the insights so the graph moves. */
  function handleSaved(entry: MoodEntryResponse) {
    setTodaysEntry(entry);
    void api.mood.week().then(setWeek).catch(() => {
      /* The entry saved; a stale graph is a cosmetic problem, and the next
         page load fixes it. Not worth an error message. */
    });
    void api.mood.insights().then(setInsights).catch(() => { /* as above */ });
  }

  /* Only sessions that are still to come, soonest first. A past appointment
     on a page called "Today" is clutter. */
  const upcoming = appointments
    .filter((appointment) =>
      appointment.startsAt !== null
      && minutesUntil(appointment.startsAt) > -60
      && (appointment.status === 'CONFIRMED' || appointment.status === 'REQUESTED'))
    .sort((left, right) => (left.startsAt ?? '').localeCompare(right.startsAt ?? ''));

  return (
    <div className="page">
      <header className="page-header">
        <h1>
          {greetingFor(new Date().getHours())}
          {user?.displayName ? `, ${user.displayName.split(' ')[0]}` : ''}
        </h1>
        <p className="page-header__subtitle">
          {todaysEntry
            ? 'You have checked in today. Here is your week.'
            : 'One tap is all a check-in takes.'}
        </p>
      </header>

      <div className="dashboard">
        {/* ---- The check-in ---- */}
        <motion.section
          className="card dashboard__checkin"
          variants={cardIn}
          initial="hidden"
          animate="visible"
          transition={respectMotion()}
          aria-label="Today's check-in"
        >
          <MoodCheckIn existingEntry={todaysEntry} onSaved={handleSaved} />
        </motion.section>

        {/* ---- The week ---- */}
        <motion.section
          className="card dashboard__week"
          variants={cardIn}
          initial="hidden"
          animate="visible"
          transition={respectMotion()}
          aria-label="This week"
        >
          <div className="row row--between" style={{ marginBottom: 'var(--space-5)' }}>
            <h2>This week</h2>
            <Link to="/app/mood" className="subtle">See all history</Link>
          </div>

          {loading ? (
            <SkeletonGroup label="Loading this week's mood history">
              <SkeletonMoodWeek />
            </SkeletonGroup>
          ) : week ? (
            <MoodWeekGraph week={week} />
          ) : (
            <p className="muted">
              We could not load your week just now. Your check-in above still saves.
            </p>
          )}
        </motion.section>

        {/* ---- Streak and averages ---- */}
        <motion.section
          className="card dashboard__insights"
          variants={cardIn}
          initial="hidden"
          animate="visible"
          transition={respectMotion()}
          aria-label="Your patterns"
        >
          <h2 style={{ marginBottom: 'var(--space-4)' }}>Patterns</h2>

          {loading ? (
            <SkeletonGroup label="Loading your patterns"><SkeletonText lines={3} /></SkeletonGroup>
          ) : insights && insights.totalEntries > 0 ? (
            <dl className="dashboard__stats">
              <div className="dashboard__stat">
                <dt>Current streak</dt>
                <dd>
                  {insights.currentStreakDays}
                  <span className="dashboard__stat-unit">
                    {insights.currentStreakDays === 1 ? ' day' : ' days'}
                  </span>
                </dd>
              </div>
              <div className="dashboard__stat">
                <dt>Best streak</dt>
                <dd>
                  {insights.longestStreakDays}
                  <span className="dashboard__stat-unit">
                    {insights.longestStreakDays === 1 ? ' day' : ' days'}
                  </span>
                </dd>
              </div>
              <div className="dashboard__stat">
                <dt>This week</dt>
                <dd>
                  {insights.thisWeekAverage !== null
                    ? insights.thisWeekAverage.toFixed(1)
                    : '—'}
                  <span className="dashboard__stat-unit"> / 5</span>
                </dd>
              </div>
            </dl>
          ) : (
            <p className="muted">
              A few days of check-ins and there will be something to see here.
            </p>
          )}

          {/* The week-over-week line is worded carefully. A drop is stated as
              a fact with no interpretation attached - "you are getting worse"
              is not something a bar chart gets to say to somebody. */}
          {insights?.weekOverWeekChange !== null
            && insights?.weekOverWeekChange !== undefined
            && Math.abs(insights.weekOverWeekChange) >= 0.3 && (
            <p className="dashboard__delta muted">
              {insights.weekOverWeekChange > 0
                ? `On average this week is ${insights.weekOverWeekChange.toFixed(1)} higher than last week.`
                : `On average this week is ${Math.abs(insights.weekOverWeekChange).toFixed(1)} lower than last week.`}
            </p>
          )}
        </motion.section>

        {/* ---- What is next ---- */}
        <motion.section
          className="card dashboard__next"
          variants={cardIn}
          initial="hidden"
          animate="visible"
          transition={respectMotion()}
          aria-label="Coming up"
        >
          <h2 style={{ marginBottom: 'var(--space-4)' }}>Coming up</h2>

          {loading ? (
            <SkeletonGroup label="Loading your appointments"><SkeletonText lines={2} /></SkeletonGroup>
          ) : upcoming.length === 0 ? (
            <EmptyState
              title="Nothing booked"
              description="You can browse verified psychiatrists and see their real availability."
              action={<LinkButton to="/app/psychiatrists" size="sm" variant="secondary">
                Find a psychiatrist
              </LinkButton>}
            />
          ) : (
            <ul className="dashboard__appointments">
              {upcoming.slice(0, 3).map((appointment) => (
                <li key={appointment.id} className="dashboard__appointment">
                  <div className="stack stack--tight">
                    <span className="dashboard__appointment-when">
                      {appointment.startsAt ? formatDateTime(appointment.startsAt) : 'Time to be confirmed'}
                    </span>
                    <span className="subtle">with {appointment.psychiatristName}</span>
                  </div>
                  <div className="row">
                    <Badge tone={statusTone(appointment.status)}>
                      {humaniseStatus(appointment.status)}
                    </Badge>
                    {/* The join button only appears when the backend says the
                        session is close enough to start. The link itself is
                        withheld until then - see AppointmentResponse. */}
                    {appointment.canJoinNow && appointment.videoJoinUrl && (
                      <a
                        className="btn btn--primary btn--sm"
                        href={appointment.videoJoinUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                      >
                        Join now
                      </a>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </motion.section>
      </div>
    </div>
  );
}
