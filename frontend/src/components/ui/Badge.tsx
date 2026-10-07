/**
 * A small status label.
 *
 * `tone` is the colour, but the text always says the same thing in words -
 * a badge whose meaning is only its colour is invisible in the high-contrast
 * theme and to anybody with a colour vision deficiency.
 */
import type { ReactNode } from 'react';
import './Badge.css';

export type BadgeTone = 'neutral' | 'accent' | 'success' | 'warning' | 'danger' | 'info';

export function Badge({ tone = 'neutral', children }: { tone?: BadgeTone; children: ReactNode }) {
  return <span className={`badge badge--${tone}`}>{children}</span>;
}

/**
 * Maps an appointment status to a badge.
 *
 * Kept here rather than inline in each component so that the wording is the
 * same everywhere. "Cancelled" appearing as "Called off" in one place and
 * "Cancelled" in another makes the product feel unmaintained.
 */
export function statusTone(status: string): BadgeTone {
  if (status === 'CONFIRMED' || status === 'COMPLETED' || status === 'APPROVED') return 'success';
  if (status === 'REQUESTED' || status === 'PENDING') return 'warning';
  if (status === 'REJECTED' || status === 'CANCELLED' || status === 'NO_SHOW') return 'danger';
  return 'neutral';
}

/** Turns SCREAMING_SNAKE_CASE into "Screaming snake case" for display. */
export function humaniseStatus(status: string): string {
  const words = status.toLowerCase().replace(/_/g, ' ');
  return words.charAt(0).toUpperCase() + words.slice(1);
}
