/**
 * Theme selection.
 *
 * HOW A THEME IS APPLIED
 * By setting one attribute on <html>:  data-theme="lavender-dusk". Every colour
 * in the app is a CSS custom property defined under that selector in
 * styles/themes.css, so the whole page re-colours with no React re-render and
 * without a single component knowing which theme is active.
 *
 * WHERE THE CHOICE IS STORED
 * In two places, deliberately:
 *
 *   - localStorage, read by an inline script in index.html before React mounts.
 *     This is what stops a dark-theme user seeing a white flash on every page
 *     load while the bundle downloads.
 *   - the user's profile on the server, so the choice follows them to another
 *     device.
 *
 * localStorage is the source of truth for *rendering*; the server is the source
 * of truth for *the account*. On sign-in the server's value wins and is written
 * to localStorage. That ordering matters: the reverse would mean signing in on
 * a friend's laptop silently overwrites your saved theme with theirs.
 */

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import api from '../lib/endpoints';
import { getStoredRefreshToken } from '../lib/api';
import type { ThemeName } from '../lib/types';

/**
 * The six themes, in the order they are offered in the picker.
 *
 * The swatch colours are duplicated from themes.css on purpose: the picker has
 * to paint a preview of a theme that is not currently applied, so it cannot
 * read the live custom properties. scripts/check-contract-drift.py compares
 * this list against the CSS blocks, the Java enum, the SQL constraint and the
 * generated TypeScript union, so the six places cannot separate again.
 */
export const THEMES: ReadonlyArray<{
  name: ThemeName;
  label: string;
  description: string;
  /** Two representative colours, for the swatch in the picker. */
  swatch: [string, string];
}> = [
  {
    name: 'LIGHT',
    label: 'Light',
    description: 'Warm linen and eucalyptus. The default.',
    swatch: ['#f1efe9', '#3f7a63'],
  },
  {
    name: 'DARK',
    label: 'Dark',
    description: 'Warm near-black. Easier on the eyes at night.',
    swatch: ['#1f2421', '#82bb9f'],
  },
  {
    name: 'TEAL_CALM',
    label: 'Teal calm',
    description: 'Sea glass. Cool and quiet, low saturation.',
    swatch: ['#e9f1ef', '#1d716a'],
  },
  {
    name: 'LAVENDER_DUSK',
    label: 'Lavender dusk',
    description: 'Soft and dusk-lit. The gentlest of the six.',
    swatch: ['#f1eef6', '#66509b'],
  },
  {
    name: 'WARM_SAND',
    label: 'Warm sand',
    description: 'Sand and clay. The warmest of the six.',
    swatch: ['#f4ede2', '#975c31'],
  },
  {
    name: 'HIGH_CONTRAST',
    label: 'High contrast',
    description: 'Maximum contrast, no decoration. Also turns off animation.',
    swatch: ['#ffffff', '#000000'],
  },
];

const STORAGE_KEY = 'mindspace.theme';
const DEFAULT_THEME: ThemeName = 'LIGHT';

/**
 * Converts a theme name to the attribute value used in CSS.
 *
 * The backend stores LAVENDER_DUSK (a database enum, upper snake case); CSS
 * wants lavender-dusk. Doing the conversion in one function means neither side
 * has to change its conventions to suit the other.
 */
function toAttributeValue(theme: ThemeName): string {
  return theme.toLowerCase().replace(/_/g, '-');
}

/**
 * Makes sure we only ever apply a theme the CSS actually has.
 *
 * WHY THIS GUARD EARNS ITS KEEP
 * An unknown value in `data-theme` does NOT fall back to anything. There is
 * no matching `[data-theme="..."]` block, so every colour custom property
 * resolves to empty: text goes browser-default black, surfaces and borders
 * disappear, buttons lose their fill. On a white page the result looks close
 * enough to the light theme to pass a glance, which is exactly how it
 * survived review here - the backend's fifth theme was WARM_SAND, the CSS
 * only ever had high-contrast, and any account on WARM_SAND browsed with no
 * palette at all.
 *
 * The names agree now, and a CI check compares all six places. This is the
 * belt as well as the braces: if a future backend adds a seventh theme before
 * the CSS does, users get the light theme and a console warning rather than
 * an unstyled page.
 */
function knownThemeOr(candidate: string, fallback: ThemeName): ThemeName {
  if (THEMES.some((one) => one.name === candidate)) {
    return candidate as ThemeName;
  }
  // Deliberately noisy. A theme the CSS does not have is a deployment
  // mismatch between the API and this bundle, and it should be findable.
  console.warn(
    `[theme] The server sent "${candidate}", which this build has no CSS for. `
    + `Using ${fallback}. The API and the frontend are probably different versions.`,
  );
  return fallback;
}

/** Reads the saved theme, falling back to the default. */
function readStoredTheme(): ThemeName {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved && THEMES.some((candidate) => candidate.name === saved)) {
      return saved as ThemeName;
    }
  } catch {
    /* Private browsing can make localStorage throw. Use the default. */
  }
  return DEFAULT_THEME;
}

interface ThemeContextValue {
  theme: ThemeName;
  /** Changes the theme for this browser only. */
  setTheme: (theme: ThemeName) => void;
  /**
   * Applies a theme that came from the server, without saving it back.
   *
   * Used once, on sign-in. Kept separate from `setTheme` so that loading the
   * account's saved theme cannot be mistaken for the user choosing one - which
   * would trigger a pointless write back to the server on every sign-in.
   */
  applyServerTheme: (theme: ThemeName) => void;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

export function ThemeProvider({ children }: { children: ReactNode }) {
  const [theme, setThemeState] = useState<ThemeName>(readStoredTheme);

  // Keep <html data-theme> in step with the state. This also covers the very
  // first render: the inline script in index.html has usually set it already,
  // but setting it again is harmless and covers the case where it could not.
  useEffect(() => {
    document.documentElement.setAttribute('data-theme', toAttributeValue(theme));
  }, [theme]);

  const setTheme = useCallback((next: ThemeName) => {
    // Applied immediately, before the network call. Waiting for a round trip
    // to recolour the page would feel broken, and the request is not
    // something the user needs to know succeeded.
    setThemeState(next);
    try {
      localStorage.setItem(STORAGE_KEY, next);
    } catch {
      /* The theme still applies for this session; it just will not persist. */
    }

    /*
     * Save it server-side so the choice follows the user to another device.
     *
     * Fire and forget on purpose, and the failure is genuinely ignorable:
     * localStorage above already keeps it working on this browser, so the
     * only thing lost is the cross-device part. Showing an error toast for
     * that would be noise, and blocking the UI on it would be worse.
     *
     * Signed-out visitors can still change theme on the landing and pricing
     * pages, and for them there is no account to save to - hence the guard.
     */
    if (getStoredRefreshToken()) {
      void api.users.updateSettings({ theme: next, reducedMotion: null })
        .catch(() => {
          /* Kept on this device only. See above. */
        });
    }
  }, []);

  const applyServerTheme = useCallback((next: ThemeName) => {
    // The value came off the wire, so it is untrusted even though the type
    // says ThemeName - TypeScript cannot check what a server sent.
    const safe = knownThemeOr(next, DEFAULT_THEME);
    setThemeState(safe);
    try {
      localStorage.setItem(STORAGE_KEY, safe);
    } catch {
      /* Same as above. */
    }
  }, []);

  const value = useMemo(
    () => ({ theme, setTheme, applyServerTheme }),
    [theme, setTheme, applyServerTheme]);

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export function useTheme(): ThemeContextValue {
  const context = useContext(ThemeContext);
  if (!context) {
    // A clear error beats `undefined.theme` three components deeper.
    throw new Error('useTheme must be used inside a ThemeProvider.');
  }
  return context;
}
