/**
 * What appears in the navigation, and for whom.
 *
 * WHY THIS IS DATA AND NOT JSX
 * The navigation is the same list in three places: the sidebar on a desktop,
 * a drawer on a phone, and the footer. Written as JSX it would be three
 * copies that drift apart - and the one that drifts is always the mobile one,
 * because it is the one nobody tests.
 *
 * As data it is also readable as a specification: you can see at a glance who
 * gets what, which is exactly the question that comes up when a role is added.
 *
 * AND, ONE MORE TIME, BECAUSE IT MATTERS
 * These `requires` fields decide what is *rendered*. They are not security.
 * A user who edits their JavaScript can make every link appear, click it, and
 * get a 403 from the server - which is the control that actually matters. The
 * point of hiding a link is to keep the interface honest, not to keep anyone
 * out.
 */

import { PERMISSIONS } from '../../lib/permissions';
import type { Permission } from '../../lib/permissions';
import type { RoleCode } from '../../lib/types';

export interface NavItem {
  label: string;
  to: string;
  /** A short emoji. Decorative - the label always carries the meaning. */
  icon: string;
  /** Shown only if the user holds this permission. */
  requires?: Permission;
  /** Shown only if the user holds one of these roles. */
  requiresAnyRole?: RoleCode[];
  /** A one-line description, used in the mobile drawer. */
  hint?: string;
}

export interface NavSection {
  /** Null for the first section, which needs no heading. */
  title: string | null;
  items: NavItem[];
}

/**
 * The signed-in navigation.
 *
 * Ordered by how often it is used, not by importance. "Today" is first
 * because it is the daily habit the whole product depends on; billing is last
 * because people visit it twice a year.
 */
export const APP_NAVIGATION: NavSection[] = [
  {
    title: null,
    items: [
      {
        label: 'Today',
        to: '/app',
        icon: '🌤️',
        hint: 'Your check-in and this week at a glance',
      },
      {
        label: 'Mood',
        to: '/app/mood',
        icon: '📈',
        requires: PERMISSIONS.MOOD_READ_OWN,
        hint: 'Your history, week by week',
      },
      {
        label: 'Exercises',
        to: '/app/exercises',
        icon: '🧘',
        requires: PERMISSIONS.EXERCISE_READ,
        hint: 'Short guided practices',
      },
      {
        label: 'Library',
        to: '/app/library',
        icon: '🎧',
        requires: PERMISSIONS.CONTENT_READ_PUBLISHED,
        hint: 'Audio and video to listen to',
      },
    ],
  },
  {
    title: 'Community',
    items: [
      {
        label: 'Feed',
        to: '/app/feed',
        icon: '💬',
        requires: PERMISSIONS.FEED_READ_PUBLIC,
        hint: 'What people are sharing',
      },
      {
        label: 'Assistant',
        to: '/app/assistant',
        icon: '✨',
        requires: PERMISSIONS.CHATBOT_MESSAGE,
        hint: 'Someone to think out loud with',
      },
    ],
  },
  {
    title: 'Care',
    items: [
      {
        label: 'Find a psychiatrist',
        to: '/app/psychiatrists',
        icon: '🔎',
        requires: PERMISSIONS.PSYCHIATRIST_DIRECTORY_READ,
        hint: 'Browse verified practitioners',
      },
      {
        label: 'Appointments',
        to: '/app/appointments',
        icon: '📅',
        requires: PERMISSIONS.APPOINTMENT_READ_OWN,
        hint: 'Your upcoming and past sessions',
      },
    ],
  },
  {
    /* Practitioner-only. The heading itself disappears when the section is
       empty - see `visibleSections` below - so a patient never sees an
       orphaned "Practice" label. */
    title: 'Practice',
    items: [
      {
        label: 'My diary',
        to: '/practice/diary',
        icon: '🗓️',
        requires: PERMISSIONS.APPOINTMENT_MANAGE_OWN,
        hint: 'Requests to confirm, and today\u2019s sessions',
      },
      {
        label: 'Availability',
        to: '/practice/availability',
        icon: '⏰',
        requires: PERMISSIONS.AVAILABILITY_WRITE_OWN,
        hint: 'The hours you can be booked',
      },
      {
        label: 'My listing',
        to: '/practice/profile',
        icon: '🪪',
        requires: PERMISSIONS.PSYCHIATRIST_PROFILE_WRITE_OWN,
        hint: 'How you appear in the directory',
      },
    ],
  },
  {
    title: 'Staff',
    items: [
      {
        label: 'Moderation',
        to: '/staff/moderation',
        icon: '🛡️',
        requires: PERMISSIONS.MODERATION_QUEUE_READ,
        hint: 'Reports and flagged content',
      },
      {
        label: 'Safety',
        to: '/staff/safety',
        icon: '🚨',
        requires: PERMISSIONS.SAFETY_EVENTS_READ,
        hint: 'Crisis signals needing a look',
      },
      {
        label: 'Content review',
        to: '/staff/content',
        icon: '📼',
        requires: PERMISSIONS.CONTENT_REVIEW_USER_UPLOADS,
        hint: 'Submissions waiting for review',
      },
      {
        label: 'Applications',
        to: '/staff/applications',
        icon: '📋',
        requires: PERMISSIONS.PSYCHIATRIST_VERIFICATION_DECIDE,
        hint: 'Practitioners asking to be verified',
      },
    ],
  },
  {
    title: 'You',
    items: [
      {
        label: 'Settings',
        to: '/app/settings',
        icon: '⚙️',
        hint: 'Theme, time zone, password, your data',
      },
      {
        label: 'Plan and billing',
        to: '/app/billing',
        icon: '💳',
        requires: PERMISSIONS.BILLING_SELF_MANAGE,
        hint: 'What you are on and what it costs',
      },
    ],
  },
];

/**
 * Filters the navigation down to what this user can see.
 *
 * Returns only sections that still have items, which is what stops a heading
 * appearing above nothing. That empty-heading bug is easy to write and looks
 * broken rather than merely untidy.
 */
export function visibleSections(
  can: (permission: string) => boolean,
  hasAnyRole: (...roles: RoleCode[]) => boolean,
): NavSection[] {
  return APP_NAVIGATION
    .map((section) => ({
      title: section.title,
      items: section.items.filter((item) => {
        if (item.requires && !can(item.requires)) return false;
        if (item.requiresAnyRole && !hasAnyRole(...item.requiresAnyRole)) return false;
        return true;
      }),
    }))
    .filter((section) => section.items.length > 0);
}
