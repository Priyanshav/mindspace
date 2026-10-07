#!/usr/bin/env python3
"""
Checks that every internal link in every Markdown file resolves.

WHY THIS EXISTS

Documentation rot is silent in exactly the way the rest of this project's bugs
were silent: a link to a file that moved, or to a heading that was reworded,
renders as a perfectly normal blue link and 404s only when somebody clicks it -
usually the person who most needed it, during a deploy.

Two real breakages this caught on its first run:
  - README.md linked TEST_USERS.md at the repository root, after the docs had
    been moved into docs/
  - a heading anchor that no longer matched its heading

Both were written by someone who had just read both files.

NOTE ON THE ANCHOR RULES. GitHub's slug algorithm is: lowercase, strip
everything that is not a letter, number, hyphen, underscore or space, then turn
spaces into hyphens. UNDERSCORES ARE KEPT. An earlier version of this script
stripped them, so it reported
"SECURITY.md#what-a-super_admin-cannot-do - no such heading" for a link that
was perfectly correct - a false positive, which is the failure mode that gets a
checker switched off. Getting the character class right matters here for the
same reason it mattered in check-contract-drift.py, where a missing hyphen made
the permissions check agree with itself while both sides were wrong.

Run: python3 scripts/check-doc-links.py
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent


def slugs_in(text):
    """Every heading in the document, as GitHub would slugify it."""
    found = set()
    for heading in re.findall(r'^#+\s+(.+?)\s*$', text, re.MULTILINE):
        # Strip inline markdown that does not appear in the slug: `code`,
        # **bold**, [links](...).
        plain = re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', heading)
        plain = plain.replace('`', '').replace('*', '').replace('_', '_')
        slug = re.sub(r'[^a-z0-9\-_ ]', '', plain.lower()).strip().replace(' ', '-')
        found.add(slug)
    return found


problems = []
links_checked = 0
files_checked = 0

for path in sorted(ROOT.rglob('*.md')):
    if 'node_modules' in path.parts or 'target' in path.parts:
        continue
    files_checked += 1
    text = path.read_text(encoding='utf-8')
    own_slugs = slugs_in(text)
    relative = path.relative_to(ROOT)

    for label, target in re.findall(r'\[([^\]]+)\]\(([^)]+)\)', text):
        # External links are not checked. Doing so would make this depend on
        # the network, which turns a fast local check into a flaky one.
        if target.startswith(('http://', 'https://', 'mailto:')):
            continue
        links_checked += 1
        file_part, _, anchor = target.partition('#')

        if not file_part:
            if anchor and anchor not in own_slugs:
                problems.append(f'{relative}: "#{anchor}" is not a heading in this file')
            continue

        resolved = (path.parent / file_part).resolve()
        if not resolved.exists():
            problems.append(f'{relative}: "{label}" points at {file_part}, which does not exist')
            continue

        if anchor and resolved.suffix == '.md':
            if anchor not in slugs_in(resolved.read_text(encoding='utf-8')):
                problems.append(
                    f'{relative}: "{label}" points at {file_part}#{anchor}, '
                    f'but that file has no such heading')

print(f'{links_checked} internal links across {files_checked} Markdown files')
print()
if problems:
    for problem in problems:
        print('FAIL:', problem)
    sys.exit(1)
print('PASS  every internal documentation link resolves.')
