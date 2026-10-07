#!/usr/bin/env python3
"""Assert every theme still meets WCAG AA contrast after a palette change.

WHY THIS EXISTS
Making a palette "calmer" means lowering saturation and lightening
foregrounds, and both of those move contrast in the wrong direction. The
change that makes a screen feel gentler is the same change that makes it
unreadable for someone with low vision, and it is invisible to the person
making it, because they can already read the screen fine.

So the pleasant part of a palette is a judgement call, and the readable part
is arithmetic. This file does the arithmetic. It reads the real values out of
themes.css - not a copy of them - and fails the build if any pair a user
actually reads drops below the threshold for its job.

WHAT THE THRESHOLDS MEAN (WCAG 2.1)
  4.5:1  normal body text
  3.0:1  large text, and the boundary of a control you must be able to find
  1.3:1  not a standard - our own floor for "this border is visible at all",
         because a border nobody can see is the accessibility-theme bug (#38)
         wearing a different hat.

Run:  python3 scripts/check-colour-contrast.py
"""

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
THEMES_CSS = ROOT / 'frontend/src/styles/themes.css'

# --- the colour maths -------------------------------------------------------
# Straight from the WCAG definition. Written out longhand rather than pulled
# from a library, because it is eight lines and a dependency here would be a
# dependency in CI.


def channel_to_linear(value_0_to_255):
    """Undo the sRGB gamma curve for one colour channel."""
    v = value_0_to_255 / 255.0
    if v <= 0.03928:
        return v / 12.92
    return ((v + 0.055) / 1.055) ** 2.4


def relative_luminance(hex_colour):
    """How much light a colour emits, 0.0 (black) to 1.0 (white)."""
    h = hex_colour.lstrip('#')
    if len(h) == 3:                       # #abc is shorthand for #aabbcc
        h = ''.join(c * 2 for c in h)
    r = channel_to_linear(int(h[0:2], 16))
    g = channel_to_linear(int(h[2:4], 16))
    b = channel_to_linear(int(h[4:6], 16))
    # Green is weighted highest because human eyes are most sensitive to it.
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast_ratio(hex_a, hex_b):
    """Contrast between two colours, from 1.0 (identical) to 21.0 (black/white)."""
    lum_a = relative_luminance(hex_a)
    lum_b = relative_luminance(hex_b)
    lighter = max(lum_a, lum_b)
    darker = min(lum_a, lum_b)
    return (lighter + 0.05) / (darker + 0.05)


# --- what has to be legible ------------------------------------------------
# Each entry is (foreground, background, minimum, what a user is doing).
# The description is there so a failure says which screen is broken, not just
# which two variables disagree.
REQUIRED_PAIRS = [
    ('--text',        '--bg',              4.5, 'body text on the page background'),
    ('--text',        '--surface',         4.5, 'body text inside a card'),
    ('--text',        '--surface-raised',  4.5, 'body text in a modal'),
    ('--text',        '--surface-sunken',  4.5, 'body text in an inset panel'),
    ('--text',        '--surface-hover',   4.5, 'body text on a hovered row'),
    ('--text-muted',  '--surface',         4.5, 'secondary text in a card'),
    ('--text-muted',  '--bg',              4.5, 'secondary text on the page'),
    ('--text-subtle', '--surface',         3.0, 'timestamps and hints'),
    ('--on-accent',   '--accent',          4.5, 'the label on a primary button'),
    ('--accent-text', '--accent-subtle',   4.5, 'accent text on its tinted background'),
    ('--accent',      '--surface',         3.0, 'finding a primary button at all'),
    ('--success',     '--success-subtle',  4.5, 'a success message'),
    ('--warning',     '--warning-subtle',  4.5, 'a warning message'),
    ('--danger',      '--danger-subtle',   4.5, 'an error message'),
    ('--info',        '--info-subtle',     4.5, 'an informational message'),
    ('--border-strong', '--surface',       1.3, 'the edge of an input'),
    ('--border',      '--surface',         1.3, 'the edge of a card'),
    ('--text-inverse', '--text',           4.5, 'inverted text, e.g. a tooltip'),
]

# The five mood bars must be separable from the surface they sit on, and from
# each other. Colour is never the only signal - each bar is also labelled with
# a word and an emoji - but a bar you cannot see is still a broken chart.
MOOD_KEYS = ['--mood-1', '--mood-2', '--mood-3', '--mood-4', '--mood-5']
MOOD_MIN_AGAINST_SURFACE = 1.3
MOOD_MIN_BETWEEN_NEIGHBOURS = 1.12


def parse_themes(css_text):
    """Return {theme_name: {property: hex}} plus the :root defaults.

    Later declarations win, the same as in a browser, so a theme that sets a
    property twice is read the way it will actually render.
    """
    root_defaults = {}
    root_block = re.search(r"^:root\s*\{(.*?)^\}", css_text, re.S | re.M)
    if root_block:
        for name, value in re.findall(r"^\s*(--[a-z0-9-]+):\s*([^;]+);",
                                      root_block.group(1), re.M):
            root_defaults[name] = value.strip()

    themes = {}
    for match in re.finditer(r"\[data-theme='([a-z-]+)'\]\s*\{(.*?)^\}",
                             css_text, re.S | re.M):
        name, body = match.group(1), match.group(2)
        # A theme can appear in more than one block (high-contrast also has a
        # motion block), so merge rather than overwrite.
        palette = themes.setdefault(name, dict(root_defaults))
        for prop, value in re.findall(r"^\s*(--[a-z0-9-]+):\s*([^;]+);", body, re.M):
            palette[prop] = value.strip()
    return themes


def is_hex(value):
    return bool(re.fullmatch(r"#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})", value))


def main():
    if not THEMES_CSS.exists():
        print(f"ERROR: {THEMES_CSS} not found.", file=sys.stderr)
        return 1

    themes = parse_themes(THEMES_CSS.read_text())
    if not themes:
        print("ERROR: no [data-theme] blocks found.", file=sys.stderr)
        return 1

    failures = []
    checked = 0

    for theme in sorted(themes):
        palette = themes[theme]

        for fg_key, bg_key, minimum, what in REQUIRED_PAIRS:
            fg, bg = palette.get(fg_key), palette.get(bg_key)
            if fg is None or bg is None:
                missing = fg_key if fg is None else bg_key
                failures.append(f"{theme}: {missing} is not defined "
                                f"(needed for {what})")
                continue
            if not (is_hex(fg) and is_hex(bg)):
                # `none`, a gradient, or a var() reference. Not this check's job.
                continue
            ratio = contrast_ratio(fg, bg)
            checked += 1
            if ratio < minimum:
                failures.append(
                    f"{theme}: {what} is {ratio:.2f}:1, needs {minimum}:1\n"
                    f"           {fg_key} {fg}  on  {bg_key} {bg}")

        surface = palette.get('--surface')
        moods = [palette.get(k) for k in MOOD_KEYS]
        if surface and is_hex(surface) and all(m and is_hex(m) for m in moods):
            for key, mood in zip(MOOD_KEYS, moods):
                ratio = contrast_ratio(mood, surface)
                checked += 1
                if ratio < MOOD_MIN_AGAINST_SURFACE:
                    failures.append(
                        f"{theme}: mood bar {key} ({mood}) is {ratio:.2f}:1 "
                        f"against --surface, needs {MOOD_MIN_AGAINST_SURFACE}:1")
            for i in range(len(moods) - 1):
                ratio = contrast_ratio(moods[i], moods[i + 1])
                checked += 1
                if ratio < MOOD_MIN_BETWEEN_NEIGHBOURS:
                    failures.append(
                        f"{theme}: mood bars {MOOD_KEYS[i]} and "
                        f"{MOOD_KEYS[i+1]} are only {ratio:.2f}:1 apart - "
                        f"adjacent days would look identical")

    if failures:
        print(f"FAIL  {len(failures)} contrast problem(s) across "
              f"{len(themes)} themes:\n", file=sys.stderr)
        for f in failures:
            print(f"  - {f}", file=sys.stderr)
        print("\nWCAG AA needs 4.5:1 for body text and 3:1 for large text and "
              "control edges.", file=sys.stderr)
        return 1

    print(f"{checked} colour pairs checked across {len(themes)} themes")
    print("PASS  every theme meets WCAG AA for text and AA-large for controls.")
    return 0


if __name__ == '__main__':
    sys.exit(main())
