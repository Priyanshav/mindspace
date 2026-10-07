#!/usr/bin/env python3
"""
Fails the build when the CSS uses a custom property nobody defines.

WHY THIS CHECK EXISTS
`color: var(--warning-text)` where `--warning-text` was never defined does
not error, does not warn, and does not show up in a build log. The property
just resolves to nothing and the element renders with whatever it inherited.
So a warning banner that was supposed to be amber comes out looking like
ordinary body text, and the only way to find out is for a human to look at
that exact screen in that exact theme.

Every one of these is a near-miss on a real name: --warning-surface for
--warning-subtle, --accent-strong for --accent-hover, --space-7 in a scale
that jumps from 6 to 8. They are the kind of mistake that is invisible in
review and obvious in a diff.

THEMES MAKE IT WORSE
This app has five themes, and each one redefines the palette. A variable
defined in only four of them is a screen that breaks in the fifth - so this
also reports variables that are missing from some themes but not others.

Run: python3 scripts/check-css-variables.py
Exit 0 when clean, 1 when something is undefined.
"""
import re
import sys
import pathlib
import collections

STYLES = pathlib.Path(__file__).resolve().parent.parent / 'frontend' / 'src'

# Properties the browser defines, or that come from a media query rather than
# a theme block.
BUILT_IN = set()


def find_definitions():
    """
    Maps property name -> set of selectors that define it.

    Keeping the selectors lets the check tell "nobody defines this" apart
    from "only the dark theme defines this", which are different bugs with
    different fixes.
    """
    definitions = collections.defaultdict(set)

    for path in STYLES.rglob('*.css'):
        text = path.read_text(encoding='utf-8')
        # Track which selector block we are inside so a variable defined only
        # under [data-theme="dark"] is recorded against that theme.
        current_selector = '(top level)'
        for line in text.splitlines():
            stripped = line.strip()

            selector = re.match(r'([^{}]+)\{\s*$', stripped)
            if selector:
                current_selector = selector.group(1).strip()
                continue
            if stripped == '}':
                current_selector = '(top level)'
                continue

            declaration = re.match(r'(--[\w-]+)\s*:', stripped)
            if declaration:
                definitions[declaration.group(1)].add(current_selector)

    # A component can set a property from an inline style, as in
    #   style={{ '--this-mood': `var(--mood-${score})` }}
    # That is a definition even though it is not in a stylesheet, and the CSS
    # file that reads it is correct to do so.
    for extension in ('*.tsx', '*.ts'):
        for path in STYLES.rglob(extension):
            for match in re.finditer(r"""['"](--[\w-]+)['"]\s*:""", path.read_text(encoding='utf-8')):
                definitions[match.group(1)].add(f'inline style in {path.name}')

    return definitions


def find_usages():
    """Maps property name -> set of "file:line" strings that read it."""
    usages = collections.defaultdict(set)

    for path in STYLES.rglob('*.css'):
        relative = path.relative_to(STYLES)
        for number, line in enumerate(path.read_text(encoding='utf-8').splitlines(), start=1):
            for match in re.finditer(r'var\(\s*(--[\w-]+)', line):
                if is_built_at_runtime(line, match):
                    continue
                usages[match.group(1)].add(f'{relative}:{number}')

    # Inline styles in the components use them too, and a typo there fails
    # exactly as silently.
    for extension in ('*.tsx', '*.ts'):
        for path in STYLES.rglob(extension):
            relative = path.relative_to(STYLES)
            for number, line in enumerate(path.read_text(encoding='utf-8').splitlines(), start=1):
                for match in re.finditer(r'var\(\s*(--[\w-]+)', line):
                    if is_built_at_runtime(line, match):
                        continue
                    usages[match.group(1)].add(f'{relative}:{number}')

    return usages


def is_built_at_runtime(line, match):
    """
    True when the name is assembled in code, such as `var(--mood-${score})`.

    Those cannot be checked statically - the whole point is that the suffix
    is a number chosen at render time. Reporting them as undefined would
    train people to ignore this check, which is worse than not covering
    them. The components that do this keep the full list of possible names
    in a comment next to the template string.
    """
    remainder = line[match.end():]
    return remainder.startswith('$') or remainder.startswith('{')


def theme_selectors(definitions):
    """
    The selectors that are theme palettes.

    Only `[data-theme="..."]` blocks count. `:root` holds the things that do
    not change between themes - the spacing scale, the type scale, the
    easing curves - so treating it as a sixth theme made the check report
    every colour as "missing from :root", which is exactly where a colour
    should not be.

    Worked out from the file rather than hardcoded, so adding a sixth theme
    is covered without touching this script.
    """
    found = set()
    for selectors in definitions.values():
        for selector in selectors:
            if 'data-theme' in selector:
                found.add(selector)
    return found


def main():
    definitions = find_definitions()
    usages = find_usages()

    undefined = {}
    for name, places in usages.items():
        if name in definitions or name in BUILT_IN:
            continue
        undefined[name] = places

    # A variable defined by some themes but not all is a screen that breaks
    # only when somebody switches theme.
    all_themes = theme_selectors(definitions)
    partial = {}
    for name, selectors in definitions.items():
        if name not in usages:
            continue
        defining_themes = {one for one in selectors if one in all_themes}
        # Only meaningful for variables that live in theme blocks at all.
        # A one-off defined inside .card is not a palette entry.
        if not defining_themes:
            continue
        missing = all_themes - defining_themes
        # A variable also defined at the top level or in :root has a
        # fallback for any theme that does not override it.
        if ':root' in selectors or '(top level)' in selectors:
            continue
        if missing:
            partial[name] = sorted(missing)

    if not undefined and not partial:
        print(f'PASS  {len(usages)} CSS custom properties used, all defined.')
        return 0

    if undefined:
        print('FAIL  These CSS custom properties are used but never defined.')
        print('      They resolve to nothing, so the style silently does not')
        print('      apply:\n')
        for name in sorted(undefined):
            print(f'      {name}')
            for place in sorted(undefined[name])[:4]:
                print(f'        {place}')
            close = suggest(name, definitions)
            if close:
                print(f'        did you mean {close}?')
        print()

    if partial:
        print('FAIL  These are defined by some themes but not others, so the')
        print('      screen using them breaks when the theme changes:\n')
        for name in sorted(partial):
            print(f'      {name} missing from: {", ".join(partial[name])}')
        print()

    return 1


def suggest(name, definitions):
    """
    Finds the closest defined name, since these are almost always near-misses.

    Compares on the words in the name rather than character distance, because
    --warning-surface and --warning-subtle differ by a lot of characters but
    share the part that matters.
    """
    words = set(name.strip('-').split('-'))
    best, best_overlap = None, 0
    for candidate in definitions:
        overlap = len(words & set(candidate.strip('-').split('-')))
        if overlap > best_overlap:
            best, best_overlap = candidate, overlap
    return best if best_overlap > 0 else None


if __name__ == '__main__':
    sys.exit(main())
