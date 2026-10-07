/**
 * Loading placeholders.
 *
 * WHY SKELETONS AND NOT A SPINNER
 * A spinner says "something is happening". A skeleton says "something is
 * happening, and here is the shape of what is coming", which stops the page
 * jumping when the data lands. It also stops the eye hunting for where the
 * content will be.
 *
 * THE RULE THIS FILE FOLLOWS
 * A skeleton must occupy the same space as the real thing. If it does not, the
 * layout shifts on load, which is worse than no skeleton at all - the user
 * clicks a button that moves out from under their finger. So each skeleton
 * here is written next to the component it stands in for, and the heights are
 * taken from that component rather than guessed.
 */

import './Skeleton.css';

interface SkeletonProps {
  /** CSS width. Percentages are usually right here. */
  width?: string;
  height?: string;
  /** Use for text lines, so the corners match the type. */
  rounded?: 'sm' | 'md' | 'full';
  className?: string;
}

/**
 * A single shimmering block.
 *
 * aria-hidden, and the *container* carries the live region. Announcing forty
 * individual placeholders would flood a screen reader with noise; announcing
 * "Loading your feed" once is useful.
 */
export function Skeleton({ width = '100%', height = '1em', rounded = 'sm', className = '' }: SkeletonProps) {
  return (
    <span
      className={`skeleton skeleton--${rounded} ${className}`}
      style={{ width, height }}
      aria-hidden="true"
    />
  );
}

/**
 * Wraps a group of skeletons and announces the wait once.
 *
 * `label` should say what is loading, not just "Loading" - "Loading your mood
 * history" tells somebody using a screen reader which part of the page is not
 * ready yet.
 */
export function SkeletonGroup({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div role="status" aria-live="polite" aria-label={label} className="skeleton-group">
      {children}
      {/* Visible only to screen readers. The skeletons themselves are
          decorative, so this sentence is the whole announcement. */}
      <span className="sr-only">{label}</span>
    </div>
  );
}

/** Several lines of text, the last one short, the way a paragraph ends. */
export function SkeletonText({ lines = 3 }: { lines?: number }) {
  return (
    <span className="skeleton-text">
      {Array.from({ length: lines }, (_unused, index) => (
        <Skeleton
          key={index}
          height="0.9em"
          width={index === lines - 1 ? '62%' : '100%'}
        />
      ))}
    </span>
  );
}

/** Stands in for a PostCard. Heights match PostCard.css. */
export function SkeletonPostCard() {
  return (
    <div className="card skeleton-post">
      <div className="row" style={{ marginBottom: 'var(--space-4)' }}>
        <Skeleton width="40px" height="40px" rounded="full" />
        <span className="stack stack--tight" style={{ flex: 1 }}>
          <Skeleton width="128px" height="0.9em" />
          <Skeleton width="84px" height="0.75em" />
        </span>
      </div>
      <SkeletonText lines={3} />
    </div>
  );
}

/** Stands in for a ContentCard in the library grid. */
export function SkeletonContentCard() {
  return (
    <div className="card card--flush skeleton-content">
      {/* 16:9, the same ratio the real thumbnail uses. */}
      <Skeleton width="100%" height="0" className="skeleton--thumb" />
      <div className="stack stack--tight" style={{ padding: 'var(--space-4)' }}>
        <Skeleton width="76%" height="1em" />
        <Skeleton width="46%" height="0.8em" />
      </div>
    </div>
  );
}

/**
 * Stands in for the weekly mood graph.
 *
 * Seven bars at staggered heights rather than seven identical ones, because
 * identical bars read as a real chart of identical days - which for a mood
 * graph is a meaningful and wrong message.
 */
export function SkeletonMoodWeek() {
  const heights = ['48%', '72%', '36%', '84%', '60%', '90%', '54%'];
  return (
    <div className="skeleton-mood" aria-hidden="true">
      {heights.map((height, index) => (
        <span className="skeleton-mood__col" key={index}>
          <Skeleton width="100%" height={height} rounded="md" />
          <Skeleton width="60%" height="0.7em" />
        </span>
      ))}
    </div>
  );
}

/** Stands in for a table, keeping the column count so headers do not jump. */
export function SkeletonTable({ rows = 5, columns = 4 }: { rows?: number; columns?: number }) {
  return (
    <div className="skeleton-table" aria-hidden="true">
      {Array.from({ length: rows }, (_unusedRow, rowIndex) => (
        <div className="skeleton-table__row" key={rowIndex}>
          {Array.from({ length: columns }, (_unusedCell, cellIndex) => (
            <Skeleton key={cellIndex} height="0.9em" width={cellIndex === 0 ? '80%' : '55%'} />
          ))}
        </div>
      ))}
    </div>
  );
}
