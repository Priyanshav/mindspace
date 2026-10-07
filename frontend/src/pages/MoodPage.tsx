/**
 * Mood history: one week at a time, with the ability to page backwards.
 *
 * WHY IT PAGES BY WEEK RATHER THAN SCROLLING A LONG CHART
 * Because a week is the unit people think in, and because a chart of six
 * months compressed into 800 pixels tells you nothing you can act on. Paging
 * also makes the free plan's history limit expressible as a wall you hit
 * rather than a graph that silently thins out.
 */
import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../lib/api';
import api from '../lib/endpoints';
import { formatLongDate } from '../lib/dates';
import { MoodWeekGraph } from '../components/mood/MoodWeekGraph';
import { Button, LinkButton } from '../components/ui/Button';
import { SkeletonGroup, SkeletonMoodWeek } from '../components/ui/Skeleton';
import { EmptyState } from '../components/ui/EmptyState';
import type { WeeklyMoodResponse } from '../lib/types';

export function MoodPage() {
  const [week, setWeek] = useState<WeeklyMoodResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [limitReached, setLimitReached] = useState(false);
  const [selectedDate, setSelectedDate] = useState<string | null>(null);

  /** Loads a week. `weekOf` is any date in it; the server snaps to Monday. */
  const load = useCallback(async (weekOf?: string) => {
    setLoading(true);
    setError(null);
    try {
      const loaded = await api.mood.week(weekOf);
      setWeek(loaded);
      setSelectedDate(null);
      setLimitReached(false);
    } catch (caught) {
      if (caught instanceof ApiError && caught.needsUpgrade) {
        // Paging back past the free plan's window. Not an error - a limit,
        // and it deserves a different message from a failure.
        setLimitReached(true);
      } else {
        setError(caught instanceof ApiError
          ? caught.message
          : 'We could not load that week.');
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const selectedDay = week?.days.find((day) => day.date === selectedDate) ?? null;

  return (
    <div className="page page--narrow">
      <header className="page-header">
        <h1>Your mood</h1>
        <p className="page-header__subtitle">
          Monday to Sunday. Days you did not log stay as gaps, because a gap is
          honest and a guess is not.
        </p>
      </header>

      <section className="card">
        <div className="row row--between" style={{ marginBottom: 'var(--space-5)' }}>
          <Button
            variant="secondary"
            size="sm"
            onClick={() => week && void load(week.previousWeekStart)}
            disabled={loading || !week}
          >
            &larr; Earlier
          </Button>

          <span style={{ fontWeight: 650, textAlign: 'center' }}>
            {week ? `${formatLongDate(week.weekStart)} – ${formatLongDate(week.weekEnd)}` : ' '}
          </span>

          <Button
            variant="secondary"
            size="sm"
            onClick={() => week?.nextWeekStart && void load(week.nextWeekStart)}
            /* Disabled rather than hidden when there is no next week, so the
               layout does not shift as you page back and forth. */
            disabled={loading || !week?.nextWeekStart}
          >
            Later &rarr;
          </Button>
        </div>

        {loading ? (
          <SkeletonGroup label="Loading that week">
            <SkeletonMoodWeek />
          </SkeletonGroup>
        ) : limitReached ? (
          <EmptyState
            icon="🔒"
            title="That is further back than your plan keeps"
            description="The free plan keeps the last two weeks. Premium keeps everything, for as long as you want it."
            action={<LinkButton to="/app/billing" size="sm">See plans</LinkButton>}
          />
        ) : error ? (
          <p className="field__error" role="alert">{error}</p>
        ) : week ? (
          <MoodWeekGraph
            week={week}
            selectedDate={selectedDate}
            onSelectDay={(date) =>
              /* Clicking the selected day again closes the note, so the
                 control is a toggle rather than a one-way door. */
              setSelectedDate((current) => (current === date ? null : date))}
          />
        ) : null}
      </section>

      {/* The selected day's note, below the graph rather than in a tooltip.
          A tooltip is unreachable by touch and disappears while you read. */}
      {selectedDay && (
        <section className="card" style={{ marginTop: 'var(--space-5)' }}>
          <h2 style={{ fontSize: 'var(--text-lg)', marginBottom: 'var(--space-2)' }}>
            {formatLongDate(selectedDay.date)}
          </h2>
          <p className="muted" style={{ marginBottom: 'var(--space-3)' }}>
            {selectedDay.moodLabel ?? 'No check-in that day'}
          </p>
          {selectedDay.note
            ? <p>{selectedDay.note}</p>
            : <p className="subtle">No note for this day.</p>}
        </section>
      )}
    </div>
  );
}
