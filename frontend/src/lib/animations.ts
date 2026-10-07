/**
 * Every animation in the app, in one file.
 *
 * WHY THEY ALL LIVE HERE
 * Two reasons. First, consistency: a card that fades in over 200ms next to one
 * that fades in over 500ms looks broken, and that happens the moment durations
 * are typed inline. Second, and more important for this app in particular,
 * one file means "turn the animations down" is one change rather than forty.
 *
 * THE RULES THESE FOLLOW
 * This is a mental health app. People arrive at it anxious, exhausted, or in
 * the middle of a bad night. So the motion here is deliberately restrained:
 *
 *   - Nothing bounces. Spring overshoot reads as playful, and playful is the
 *     wrong register for somebody logging that today was a 1 out of 5.
 *   - Nothing moves more than about 12px. Large travel pulls the eye and
 *     makes a page feel unsettled.
 *   - Nothing loops forever except a loading indicator. A permanently
 *     animating element is exhausting to sit next to.
 *   - Nothing animates on a critical path. The crisis support banner appears
 *     instantly, with no transition at all - see CrisisSupportBanner.
 *
 * REDUCED MOTION
 * `prefersReducedMotion()` reads the OS setting. Components that use it get a
 * zero-duration variant instead of no animation, so the element still ends up
 * in its final state and nothing has to branch on it structurally.
 *
 * The CSS side of this is handled separately, in styles/themes.css, which
 * zeroes the duration variables under the same media query.
 */

import type { Transition, Variants } from 'framer-motion';

/**
 * Whether the user has asked their system to reduce motion.
 *
 * Read on each call rather than cached, because somebody can change the
 * setting while the tab is open - which people using it as an accessibility
 * aid actually do.
 */
export function prefersReducedMotion(): boolean {
  if (typeof window === 'undefined' || !window.matchMedia) {
    return false;
  }
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

/* ==========================================================================
   Durations and easings

   These mirror the CSS custom properties in themes.css. They are duplicated
   because Framer Motion needs numbers in seconds and CSS needs a string with
   a unit, and reading CSS variables from JavaScript on every animation is
   slower and harder to follow than keeping two short lists in step.
   ========================================================================== */

export const duration = {
  fast: 0.12,
  base: 0.2,
  slow: 0.32,
} as const;

/** A decelerating curve: quick to start, gentle to settle. Never overshoots. */
export const easeOut = [0.22, 1, 0.36, 1] as const;
export const easeInOut = [0.65, 0, 0.35, 1] as const;

/** The default transition. Used unless there is a reason not to. */
export const gentle: Transition = {
  duration: duration.base,
  ease: easeOut,
};

/**
 * Returns a transition that respects the reduced-motion setting.
 *
 * A duration of 0 rather than skipping the animation, so the element still
 * arrives at its final state and no component needs an `if`.
 */
export function respectMotion(transition: Transition = gentle): Transition {
  return prefersReducedMotion() ? { duration: 0 } : transition;
}

/* ==========================================================================
   Variants

   Written as Framer Motion `Variants` objects so a component just names the
   one it wants:  <motion.div variants={fadeInUp} initial="hidden" animate="visible" />
   ========================================================================== */

/** The workhorse: fade in while rising a few pixels. Used for most content. */
export const fadeInUp: Variants = {
  hidden: { opacity: 0, y: 8 },
  visible: { opacity: 1, y: 0, transition: gentle },
  exit: { opacity: 0, y: -4, transition: { duration: duration.fast, ease: easeOut } },
};

/** Fade only. For anything already in position, and for text swaps. */
export const fade: Variants = {
  hidden: { opacity: 0 },
  visible: { opacity: 1, transition: gentle },
  exit: { opacity: 0, transition: { duration: duration.fast } },
};

/**
 * A card appearing: fade, rise, and the faintest scale.
 *
 * 0.98 rather than the usual 0.95. At 0.95 the text visibly reflows as it
 * settles, which looks like a rendering glitch rather than an animation.
 */
export const cardIn: Variants = {
  hidden: { opacity: 0, y: 10, scale: 0.98 },
  visible: { opacity: 1, y: 0, scale: 1, transition: gentle },
  exit: { opacity: 0, scale: 0.99, transition: { duration: duration.fast } },
};

/** A modal or drawer. Slightly slower, because it is a bigger change. */
export const dialogIn: Variants = {
  hidden: { opacity: 0, y: 12, scale: 0.985 },
  visible: {
    opacity: 1,
    y: 0,
    scale: 1,
    transition: { duration: duration.slow, ease: easeOut },
  },
  exit: { opacity: 0, y: 8, scale: 0.99, transition: { duration: duration.base } },
};

/** The dimmed layer behind a modal. Fade only - it must not move. */
export const backdropIn: Variants = {
  hidden: { opacity: 0 },
  visible: { opacity: 1, transition: { duration: duration.base } },
  exit: { opacity: 0, transition: { duration: duration.fast } },
};

/** A toast sliding in from the bottom edge. */
export const toastIn: Variants = {
  hidden: { opacity: 0, y: 16 },
  visible: { opacity: 1, y: 0, transition: gentle },
  exit: { opacity: 0, y: 8, transition: { duration: duration.fast } },
};

/* ==========================================================================
   Staggering a list

   The effect that makes a feed feel composed rather than dumped: items
   arriving 40ms apart instead of all at once.
   ========================================================================== */

/**
 * Put this on the container. Children then use `staggerChild`.
 *
 * `staggerChildren` is 0.04s and capped by `delayChildren`, because the naive
 * version has a real problem: with 40 items and no cap, the last one appears
 * 1.6 seconds after the first, and the page feels slow rather than elegant.
 * Components that render long lists should only animate the first screenful
 * and render the rest immediately - see FeedList for how.
 */
export const staggerContainer: Variants = {
  hidden: { opacity: 1 },
  visible: {
    opacity: 1,
    transition: { staggerChildren: 0.04, delayChildren: 0.02 },
  },
};

export const staggerChild: Variants = {
  hidden: { opacity: 0, y: 8 },
  visible: { opacity: 1, y: 0, transition: gentle },
};

/**
 * How many items are worth staggering.
 *
 * Beyond this the delay is more annoying than pleasant, and it also means a
 * user scrolling fast waits for animations they never asked for.
 */
export const MAX_STAGGERED_ITEMS = 8;

/* ==========================================================================
   Interaction feedback

   Small, physical, and applied through `whileHover` / `whileTap`. These are
   the ones users notice without being able to say what they noticed.
   ========================================================================== */

/** A pressable thing. The scale-down on tap is what makes it feel like a button. */
export const pressable = {
  whileHover: { y: -1 },
  whileTap: { scale: 0.98 },
  transition: { duration: duration.fast, ease: easeOut },
} as const;

/** A card that can be clicked. Lifts slightly; does not scale. */
export const liftable = {
  whileHover: { y: -2 },
  transition: { duration: duration.base, ease: easeOut },
} as const;

/* ==========================================================================
   Page transitions
   ========================================================================== */

/**
 * Applied by AnimatedRoutes on each route change.
 *
 * Fade with almost no travel. A page sliding in from the side implies a
 * spatial relationship between routes that this app does not have, and it
 * makes the back button feel wrong.
 */
export const pageTransition: Variants = {
  hidden: { opacity: 0, y: 6 },
  visible: { opacity: 1, y: 0, transition: { duration: duration.base, ease: easeOut } },
  exit: { opacity: 0, transition: { duration: duration.fast } },
};

/* ==========================================================================
   The mood graph

   Bars grow from the baseline. `transformOrigin: bottom` is what makes them
   grow upward instead of out from the middle, which looks wrong for a chart.
   ========================================================================== */

export function moodBarVariants(index: number): Variants {
  return {
    hidden: { scaleY: 0, opacity: 0.4 },
    visible: {
      scaleY: 1,
      opacity: 1,
      transition: {
        duration: prefersReducedMotion() ? 0 : duration.slow,
        ease: easeOut,
        // Left to right, one day at a time. 60ms is slow enough to read as a
        // sequence and fast enough that all seven are done in under half a
        // second.
        delay: prefersReducedMotion() ? 0 : index * 0.06,
      },
    },
  };
}

/* ==========================================================================
   Number counting

   Used for streaks and totals. Deliberately NOT used for anything clinical:
   a mood average should appear as a fact, not tick upward like a score.
   ========================================================================== */

export const countUpTransition: Transition = {
  duration: 0.6,
  ease: easeOut,
};
