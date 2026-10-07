/**
 * The theme button that lives in the header, on every page.
 *
 * WHY THIS EXISTS SEPARATELY FROM THE PICKER IN SETTINGS
 * Settings has the full list with descriptions, because choosing a theme is a
 * real accessibility decision in this app - one of the six exists for low
 * vision. But burying it there meant that changing theme took four taps from
 * anywhere in the product, and a person who finds the current theme hard to
 * read is exactly the person who should not have to navigate three screens in
 * it first.
 *
 * So this is the same choice, one tap from anywhere, including for signed-out
 * visitors on the landing page.
 *
 * WHY A MENU AND NOT A LIGHT/DARK TOGGLE
 * There are six themes, not two. A toggle would have to pick two of them and
 * hide the rest, and the one it would hide is the accessibility theme.
 *
 * ACCESSIBILITY NOTES
 * It is a real <button> that opens a real menu. Escape closes it, clicking
 * outside closes it, focus returns to the trigger, and the current theme is
 * marked with aria-checked rather than only a tick, so a screen reader
 * announces which one is active.
 */
import { useEffect, useRef, useState } from 'react';
import { THEMES, useTheme } from '../../context/ThemeContext';
import './ThemeSwitcher.css';

export function ThemeSwitcher() {
  const { theme, setTheme } = useTheme();
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);

  const active = THEMES.find((one) => one.name === theme) ?? THEMES[0];

  // Close on Escape and on any click outside. Both are registered only while
  // the menu is open, so there is no listener running for the whole session.
  useEffect(() => {
    if (!open) return;

    function onKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setOpen(false);
        // Send focus back to the button. Without this, focus is left on a
        // node that no longer exists and the next Tab starts from the top of
        // the page.
        triggerRef.current?.focus();
      }
    }

    function onPointerDown(event: MouseEvent) {
      if (!containerRef.current?.contains(event.target as Node)) {
        setOpen(false);
      }
    }

    document.addEventListener('keydown', onKeyDown);
    document.addEventListener('mousedown', onPointerDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      document.removeEventListener('mousedown', onPointerDown);
    };
  }, [open]);

  function choose(name: typeof THEMES[number]['name']) {
    setTheme(name);
    setOpen(false);
    triggerRef.current?.focus();
  }

  return (
    <div className="theme-switcher" ref={containerRef}>
      <button
        ref={triggerRef}
        type="button"
        className="theme-switcher__trigger"
        aria-haspopup="true"
        aria-expanded={open}
        // The label names the current theme so a screen reader user knows the
        // state without opening the menu.
        aria-label={`Appearance: ${active?.label ?? 'Light'}. Change theme`}
        onClick={() => setOpen((wasOpen) => !wasOpen)}
      >
        <span className="theme-switcher__swatch" aria-hidden="true">
          <span style={{ background: active?.swatch[0] }} />
          <span style={{ background: active?.swatch[1] }} />
        </span>
        {/* Hidden on narrow screens by CSS, so the header stays usable on a
            phone without removing the control itself. */}
        <span className="theme-switcher__label">{active?.label}</span>
      </button>

      {open && (
        <div className="theme-switcher__menu" role="menu" aria-label="Theme">
          <p className="theme-switcher__heading">Appearance</p>
          {THEMES.map((option) => (
            <button
              key={option.name}
              type="button"
              role="menuitemradio"
              aria-checked={theme === option.name}
              className={
                'theme-switcher__option'
                + (theme === option.name ? ' theme-switcher__option--on' : '')
              }
              onClick={() => choose(option.name)}
            >
              <span className="theme-switcher__swatch" aria-hidden="true">
                <span style={{ background: option.swatch[0] }} />
                <span style={{ background: option.swatch[1] }} />
              </span>
              <span className="theme-switcher__text">
                <span className="theme-switcher__name">{option.label}</span>
                <span className="theme-switcher__desc">{option.description}</span>
              </span>
              {/* Decorative: aria-checked above is what actually conveys state. */}
              <span className="theme-switcher__tick" aria-hidden="true">
                {theme === option.name ? '✓' : ''}
              </span>
            </button>
          ))}
          <p className="theme-switcher__footnote">
            Saved to your account when you are signed in, so it follows you to
            another device.
          </p>
        </div>
      )}
    </div>
  );
}
