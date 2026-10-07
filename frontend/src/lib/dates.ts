/**
 * The small amount of real date work the app does.
 *
 * WHY THERE IS SO LITTLE HERE
 * Almost all date logic lives on the server, on purpose. The backend knows
 * each user's time zone and decides what "today" and "this week" mean for
 * them, then sends dates already resolved. The frontend's job is to format
 * what it is given.
 *
 * That matters more than it sounds. A user in Auckland logging their mood at
 * 9am is on a different calendar day from the server in Virginia. If the
 * browser decided which day that was, their entry could land on the wrong day
 * and their streak could break for no visible reason. So: the server decides,
 * this file formats.
 *
 * The one exception is `weekStartFor`, which does week arithmetic so the mood
 * graph can page backwards without a round trip.
 */

/** Monday first, matching the mood graph and the backend's week. */
export const WEEKDAY_LABELS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'] as const;

/**
 * Formats an ISO instant as a short local time, e.g. "2:30 pm".
 *
 * Uses the browser's locale rather than a fixed format, so a user who expects
 * 14:30 sees 14:30.
 */
export function formatTime(isoInstant: string): string {
  return new Date(isoInstant).toLocaleTimeString(undefined, {
    hour: 'numeric',
    minute: '2-digit',
  });
}

/** e.g. "Tue 14 Jan". No year, for dates within a few months. */
export function formatShortDate(isoDate: string): string {
  return parseAsLocalDate(isoDate).toLocaleDateString(undefined, {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
  });
}

/** e.g. "Tuesday 14 January 2026". For headings and confirmations. */
export function formatLongDate(isoDate: string): string {
  return parseAsLocalDate(isoDate).toLocaleDateString(undefined, {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });
}

/** e.g. "Tue 14 Jan, 2:30 pm". For appointments. */
export function formatDateTime(isoInstant: string): string {
  const at = new Date(isoInstant);
  return `${at.toLocaleDateString(undefined, {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
  })}, ${formatTime(isoInstant)}`;
}

/**
 * Turns a YYYY-MM-DD string into a Date at local midnight.
 *
 * This exists because `new Date('2026-01-14')` parses as UTC midnight, which
 * in any negative-offset time zone is the *previous day* once formatted
 * locally. A user in Los Angeles would see every date shifted back by one.
 *
 * Splitting the string and using the numeric Date constructor avoids that,
 * because that form is always interpreted as local time.
 */
export function parseAsLocalDate(isoDate: string): Date {
  const [year, month, day] = isoDate.split('-').map(Number);
  return new Date(year ?? 1970, (month ?? 1) - 1, day ?? 1);
}

/** Today as YYYY-MM-DD in the browser's own zone. */
export function todayAsIsoDate(): string {
  const now = new Date();
  return toIsoDate(now);
}

/** Formats a Date as YYYY-MM-DD using local, not UTC, components. */
export function toIsoDate(date: Date): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

/**
 * The Monday of the week containing `isoDate`.
 *
 * JavaScript's getDay() returns 0 for Sunday, which makes Monday-first weeks
 * awkward: for Sunday we need to go back 6 days, not forward 1. Hence the
 * explicit remap rather than arithmetic that happens to work for six days out
 * of seven.
 */
export function weekStartFor(isoDate: string): string {
  const date = parseAsLocalDate(isoDate);
  const jsDay = date.getDay();               // 0 = Sunday ... 6 = Saturday
  const daysSinceMonday = jsDay === 0 ? 6 : jsDay - 1;
  date.setDate(date.getDate() - daysSinceMonday);
  return toIsoDate(date);
}

/** Shifts an ISO date by whole weeks. Negative goes back. */
export function addWeeks(isoDate: string, weeks: number): string {
  const date = parseAsLocalDate(isoDate);
  date.setDate(date.getDate() + weeks * 7);
  return toIsoDate(date);
}

/**
 * "3 hours ago", "yesterday", "2 weeks ago".
 *
 * Stops being relative after about a month, because "37 days ago" is harder
 * to read than the date itself.
 */
export function formatRelative(isoInstant: string): string {
  const then = new Date(isoInstant).getTime();
  const secondsAgo = Math.round((Date.now() - then) / 1000);

  if (secondsAgo < 45) return 'just now';
  if (secondsAgo < 90) return 'a minute ago';

  const minutes = Math.round(secondsAgo / 60);
  if (minutes < 60) return `${minutes} minutes ago`;

  const hours = Math.round(minutes / 60);
  if (hours < 24) return hours === 1 ? 'an hour ago' : `${hours} hours ago`;

  const days = Math.round(hours / 24);
  if (days === 1) return 'yesterday';
  if (days < 7) return `${days} days ago`;

  const weeks = Math.round(days / 7);
  if (days < 31) return weeks === 1 ? 'last week' : `${weeks} weeks ago`;

  return formatShortDate(toIsoDate(new Date(isoInstant)));
}

/** "50 min", "1 hr 20 min". For session lengths and audio durations. */
export function formatMinutes(totalMinutes: number): string {
  if (totalMinutes < 60) return `${totalMinutes} min`;
  const hours = Math.floor(totalMinutes / 60);
  const minutes = totalMinutes % 60;
  if (minutes === 0) return hours === 1 ? '1 hr' : `${hours} hrs`;
  return `${hours} hr ${minutes} min`;
}

/** "3:07" from a number of seconds. For a media player's timer. */
export function formatDuration(totalSeconds: number): string {
  const minutes = Math.floor(totalSeconds / 60);
  const seconds = Math.floor(totalSeconds % 60);
  return `${minutes}:${String(seconds).padStart(2, '0')}`;
}

/** True when the instant is in the past. */
export function isPast(isoInstant: string): boolean {
  return new Date(isoInstant).getTime() < Date.now();
}

/** Whole minutes from now until the instant. Negative once it has passed. */
export function minutesUntil(isoInstant: string): number {
  return Math.round((new Date(isoInstant).getTime() - Date.now()) / 60000);
}
