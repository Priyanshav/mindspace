/**
 * The Monday-to-Sunday mood graph.
 *
 * WHY THIS IS HAND-DRAWN SVG AND NOT A CHART LIBRARY
 * A charting library would be fewer lines. It would also make the three things
 * that actually matter here difficult:
 *
 *   1. A missing day must look missing - not zero, and not interpolated.
 *      Almost every chart library either drops a null point and joins the line
 *      straight across the gap, or plots it at the baseline. Both are lies. A
 *      line drawn through a gap says "you were steady"; a bar at zero says
 *      "you felt nothing", when the truth is "you did not log that day, and
 *      that is fine". This draws an explicit empty slot instead.
 *
 *   2. Each bar's colour comes from the theme, and there are six themes -
 *      including a high-contrast one where the mood colours change from a
 *      cool-to-warm hue ramp to a light-to-dark luminance ramp. Theming a
 *      library's internals through six themes is more work than drawing
 *      seven rectangles.
 *
 *   3. The whole thing has to be readable by a screen reader. A canvas-based
 *      chart is a blank rectangle to assistive technology. This renders a real
 *      table underneath, visually hidden, so the data is genuinely available
 *      rather than approximated by an alt text.
 *
 * So: seven columns, plain SVG, about 200 lines, and no dependency.
 *
 * WHY THE WEEK STARTS ON MONDAY
 * Because the backend's week starts on Monday, and because the user asked for
 * Monday to Sunday. The server sends exactly seven days in order with the gaps
 * already included, so this component never does date arithmetic - it renders
 * what it is given. That is what keeps a user in Auckland and a server in
 * Virginia agreeing about which day is which.
 */

import { motion } from 'framer-motion';
import { moodBarVariants, prefersReducedMotion } from '../../lib/animations';
import type { WeeklyMoodResponse } from '../../lib/types';
import './MoodWeekGraph.css';

/**
 * The five moods, in words as well as colour.
 *
 * Colour is never the only signal: each bar gets a label and an emoji, and
 * the hidden table spells out the number. About one man in twelve has some
 * form of colour vision deficiency, and a chart that only encodes meaning in
 * hue is unreadable to them.
 */
const MOOD_LABELS: Record<number, { word: string; emoji: string }> = {
  1: { word: 'Very low', emoji: '😔' },
  2: { word: 'Low', emoji: '😕' },
  3: { word: 'Okay', emoji: '😐' },
  4: { word: 'Good', emoji: '🙂' },
  5: { word: 'Great', emoji: '😄' },
};

/** Graph geometry. Named constants because they appear in several places. */
const CHART_HEIGHT = 180;

/**
 * Height reserved for the day label under each bar.
 *
 * Shared with the CSS through a custom property rather than written in both
 * places. The two used to be separate 34s, and they had to agree for the
 * layout to work: the column reserves this much for its label, and the
 * gridlines are inset by the same amount so they stop at the baseline
 * instead of running through the labels.
 */
const DAY_LABEL_HEIGHT = 34;

/**
 * Width reserved on the left for the "Great" ... "Very low" scale.
 *
 * Also shared with the CSS. The labels are positioned back into this
 * padding, so if the two numbers disagree the labels land outside the card -
 * which is exactly what happened: the gridlines started at the chart's outer
 * edge rather than after the padding, so every label sat 76px further left
 * than intended and "Very low" was clipped off by the card boundary.
 */
const SCALE_LABEL_WIDTH = 76;
const MIN_SCORE = 1;
const MAX_SCORE = 5;

/**
 * Turns a 1-5 score into a bar height in pixels.
 *
 * Note the floor of 18%. A score of 1 mapped proportionally would be a 36px
 * bar next to a 180px one, which is visually fine but emotionally not: the
 * worst day of somebody's week should not be a barely-visible sliver. Giving
 * the lowest score a clear presence keeps the chart honest without making it
 * shout.
 */
function barHeightFor(score: number): number {
  const proportion = (score - MIN_SCORE) / (MAX_SCORE - MIN_SCORE); // 0 to 1
  const floor = 0.18;
  return CHART_HEIGHT * (floor + proportion * (1 - floor));
}

interface MoodWeekGraphProps {
  week: WeeklyMoodResponse;
  /** Called when a day is clicked, so the parent can show that day's note. */
  onSelectDay?: (date: string) => void;
  /** The currently highlighted day, if any. */
  selectedDate?: string | null;
}

export function MoodWeekGraph({ week, onSelectDay, selectedDate }: MoodWeekGraphProps) {
  const reduceMotion = prefersReducedMotion();

  return (
    <figure className="mood-graph">
      {/* ---- The visual chart ----------------------------------------

          aria-hidden, because the accessible version is the real table at
          the bottom of this component. Marking the visual chart as hidden
          and providing a table is far more useful than trying to describe
          seven bars in an aria-label. */}
      <div
        className="mood-graph__chart"
        aria-hidden="true"
        /* The two layout numbers are handed to the CSS here so there is one
           source for each. See their definitions at the top of this file. */
        style={{
          '--day-label-height': `${DAY_LABEL_HEIGHT}px`,
          '--scale-label-width': `${SCALE_LABEL_WIDTH}px`,
        } as React.CSSProperties}
      >
        {/* Gridlines at each of the five scores. Drawn first so the bars
            sit on top of them. */}
        <div className="mood-graph__grid">
          {[5, 4, 3, 2, 1].map((score) => (
            <div className="mood-graph__gridline" key={score}>
              <span className="mood-graph__gridlabel">
                {MOOD_LABELS[score]?.word}
              </span>
            </div>
          ))}
        </div>

        <div
          className="mood-graph__columns"
          /*
           * Tall enough for a full-height bar AND its label.
           *
           * This was CHART_HEIGHT alone. A score of 5 produces a bar of
           * exactly CHART_HEIGHT, and the column below it still needs
           * DAY_LABEL_HEIGHT for the day name - so the column grew to
           * 214px inside a 180px box and overflowed by precisely the label
           * height, pushing every day name down on top of the caption
           * underneath. The numbers looked right in isolation, which is why
           * it took a screenshot to see.
           */
          style={{ height: CHART_HEIGHT + DAY_LABEL_HEIGHT }}
        >
          {week.days.map((day, index) => {
            const hasEntry = day.moodScore !== null;
            const isSelected = selectedDate === day.date;

            /* Three genuinely different states, and they must not be
               confused with each other:
                 - logged        : a coloured bar
                 - future        : an empty slot, no judgement implied
                 - missed        : a dashed outline, so the gap is visible
               A missed day is information, not an error, and the styling
               says so - dashed and grey, not red. */
            const state = hasEntry ? 'logged' : day.isFuture ? 'future' : 'missed';

            return (
              <div
                className={[
                  'mood-graph__column',
                  `mood-graph__column--${state}`,
                  day.isToday ? 'mood-graph__column--today' : '',
                  isSelected ? 'mood-graph__column--selected' : '',
                ].filter(Boolean).join(' ')}
                key={day.date}
              >
                <div className="mood-graph__bar-area">
                  {hasEntry ? (
                    <motion.button
                      type="button"
                      className="mood-graph__bar"
                      style={{
                        height: barHeightFor(day.moodScore as number),
                        // The colour comes from a per-score CSS variable, so
                        // all six themes restyle it without touching this file.
                        background: `var(--mood-${day.moodScore})`,
                      }}
                      variants={moodBarVariants(index)}
                      initial="hidden"
                      animate="visible"
                      onClick={() => onSelectDay?.(day.date)}
                      title={`${day.dayLabel}: ${day.moodLabel ?? ''}`}
                      tabIndex={-1}
                    >
                      <span className="mood-graph__emoji">
                        {MOOD_LABELS[day.moodScore as number]?.emoji}
                      </span>
                      {/* A dot marks a day that has a written note, so it is
                          discoverable without opening every day in turn. */}
                      {day.note && <span className="mood-graph__note-dot" />}
                    </motion.button>
                  ) : (
                    <div
                      className="mood-graph__empty"
                      style={{
                        // A short placeholder rather than full height, so an
                        // empty day never looks like a logged one.
                        height: reduceMotion ? 28 : 28,
                      }}
                    />
                  )}
                </div>

                <div className="mood-graph__day">
                  <span className="mood-graph__day-label">{day.dayLabel}</span>
                  {day.isToday && <span className="mood-graph__today-dot" />}
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {/* ---- The accessible version ----------------------------------

          A real table, visually hidden. Screen readers can navigate it cell
          by cell, which is genuinely better than any description of a chart.
          It is also what a user gets if CSS fails to load, and what appears
          if they print the page. */}
      <table className="sr-only">
        <caption>
          Mood from {week.weekStart} to {week.weekEnd}.
          {week.daysLogged} of 7 days logged.
          {week.averageScore !== null && ` Average ${week.averageScore.toFixed(1)} out of 5.`}
        </caption>
        <thead>
          <tr>
            <th scope="col">Day</th>
            <th scope="col">Mood</th>
            <th scope="col">Note</th>
          </tr>
        </thead>
        <tbody>
          {week.days.map((day) => (
            <tr key={day.date}>
              <th scope="row">{day.dayLabel} {day.date}</th>
              <td>
                {day.moodScore !== null
                  ? `${day.moodScore} out of 5, ${day.moodLabel}`
                  : day.isFuture
                    ? 'Still to come'
                    : 'No check-in'}
              </td>
              <td>{day.note ?? 'No note'}</td>
            </tr>
          ))}
        </tbody>
      </table>

      <figcaption className="mood-graph__caption">
        {week.daysLogged === 0 ? (
          /* The empty state is written carefully. "You have not logged
             anything" reads as a telling-off; this does not. */
          <span className="muted">
            No check-ins this week yet. One tap is enough.
          </span>
        ) : (
          <span className="muted">
            {week.daysLogged} of 7 days logged
            {week.averageScore !== null && (
              <> &middot; average {week.averageScore.toFixed(1)} out of 5</>
            )}
          </span>
        )}
      </figcaption>
    </figure>
  );
}
