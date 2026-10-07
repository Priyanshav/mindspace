#!/usr/bin/env python3
"""
Fails the build when a DTO field can be null but its javadoc does not say so.

WHY THIS CHECK EXISTS
The frontend's TypeScript types in frontend/src/lib/types.ts are generated
from these Java records. Java records carry no nullability information, so
the generator reads it out of the javadoc: an @param whose text mentions
"null" becomes `string | null`, and everything else becomes `string`.

That means a javadoc which forgets to mention null is not a documentation
nit. It produces a frontend type that promises a value is always present.
The UI then renders the word "null", or crashes on `value.trim()`, and
TypeScript cannot warn about it because it was told the field is a plain
string. Two real instances of this shipped into this repo before the check
existed, one of them on a clinical note body.

WHAT IT DOES
Two complementary rules, because the first one alone missed real bugs.

RULE 1 - literal nulls. For every record in a `dto` package, line up the
constructor calls found elsewhere in the source and report any argument
position passed a literal `null` while the matching @param never mentions
null.

RULE 2 - nullable entity getters. Rule 1 only sees the word `null` written
at the call site. But most nullable values arrive as `profile.getVerifiedAt()`
where the null lives in the database column, and that is invisible to rule 1.
So for arguments of the form `something.getFoo()`, look `foo` up in the
Flyway migrations. A column the schema does not mark NOT NULL can hold null,
so the @param has to say so.

Rule 2 is the one that caught PractitionerResponse.verifiedAt, which is
cleared when an application is rejected - a case no amount of reading the
call site would have revealed.

WHAT IT DELIBERATELY DOES NOT DO
It does not try to be a nullability analyser. It only understands calls
written one-argument-per-line, which is this codebase's style, and it only
looks at literal nulls - a method that happens to return null is invisible
to it. It is a cheap net for the specific mistake above, not a proof.

Run: python3 scripts/check-nullable-docs.py
Exit code 0 when clean, 1 when something needs a javadoc fix.
"""
import re
import sys
import pathlib
import collections

BACKEND = pathlib.Path(__file__).resolve().parent.parent / 'backend' / 'src' / 'main' / 'java'

# Primitives cannot hold null, so a null in their argument position is always
# our line-splitting being wrong rather than a real finding.
PRIMITIVES = {'boolean', 'int', 'long', 'double', 'float', 'short', 'byte', 'char'}


def read_nullable_columns():
    """
    Maps snake_case column name -> True when the schema lets it hold null.

    WHY THE MIGRATIONS AND NOT THE JPA ANNOTATIONS
    An earlier version of this check read `@Column(nullable = false)` off the
    entity classes. That produced nonsense: this codebase declares its
    constraints in the Flyway SQL and mostly leaves the JPA annotations bare,
    so almost every column looked nullable - including generated primary keys.
    A check that flags `id` on every response is a check somebody switches off.

    So the schema is the source of truth. A column is nullable unless the
    migration says NOT NULL, marks it PRIMARY KEY, or gives it a DEFAULT.

    Keyed by column name across all tables, because this check matches
    `x.getBio()` without knowing which table `x` came from. A name that is
    NOT NULL anywhere is treated as non-null everywhere, which biases towards
    silence rather than noise - the opposite bias would flood the output and
    get the whole check ignored.
    """
    migrations = BACKEND.parent / 'resources' / 'db' / 'migration'
    nullable = set()
    not_null = set()

    for path in sorted(migrations.glob('*.sql')):
        text = path.read_text()

        # Only look inside CREATE TABLE bodies. An UPDATE or a CHECK
        # elsewhere in the file would otherwise be read as a definition.
        for table in re.finditer(r'create\s+table[^(]*\((.*?)\n\);',
                                 text, re.S | re.I):
            for line in table.group(1).splitlines():
                line = line.strip().rstrip(',')
                if not line or line.startswith('--'):
                    continue
                # Skip table-level constraints, which start with a keyword
                # rather than a column name.
                if re.match(r'(primary|foreign|unique|constraint|check)\b',
                            line, re.I):
                    continue

                column = re.match(r'(\w+)\s+\S', line)
                if not column:
                    continue
                name = column.group(1)

                upper = line.upper()
                if ('NOT NULL' in upper
                        or 'PRIMARY KEY' in upper
                        or 'DEFAULT' in upper
                        or 'GENERATED' in upper):
                    not_null.add(name)
                else:
                    nullable.add(name)

    return nullable - not_null


def to_snake_case(camel):
    """Turns verifiedAt into verified_at to match the column name."""
    return re.sub(r'(?<!^)(?=[A-Z])', '_', camel).lower()


def getter_field_name(argument):
    """
    Turns `profile.getVerifiedAt()` into `verifiedAt`.

    Returns None for anything that is not exactly one getter call, so
    expressions with a fallback such as
    `profile.getVerifiedAt() == null ? x : y` are left to rule 1. Those have
    already handled the null and do not need documenting.
    """
    match = re.fullmatch(r'[\w.]*\.get([A-Z]\w*)\(\)', argument.strip())
    if not match:
        return None
    name = match.group(1)
    return name[0].lower() + name[1:]


def read_records():
    """Maps record name -> (component names in order, set documented nullable)."""
    records = {}
    for path in BACKEND.rglob('dto/*.java'):
        text = path.read_text()
        match = re.search(r'public record (\w+)\(([^)]*)\)', text, re.S)
        if not match:
            continue

        components = []
        for raw in match.group(2).split(','):
            raw = raw.strip()
            if not raw:
                continue
            parts = raw.split()
            # "List<String> reportReasons" -> type "List<String>", name "reportReasons"
            components.append((parts[-1], ' '.join(parts[:-1])))

        documented_nullable = set()
        for doc in re.finditer(r'@param\s+(\w+)\s+(.*?)(?=@param|\*/)', text, re.S):
            if 'null' in doc.group(2):
                documented_nullable.add(doc.group(1))

        records[match.group(1)] = (components, documented_nullable, path)
    return records


def strip_ternary_condition(argument):
    """
    Removes the condition from a ternary so only the returned values remain.

    `author == null ? "Someone" : author.getName()` returns a name in both
    branches - the null belongs to the test, not the result. Without this,
    every defensive null check in the codebase looks like a finding.
    """
    if '?' not in argument:
        return argument
    return argument.split('?', 1)[1]


def is_literal_null(argument):
    """True when this argument can actually evaluate to null."""
    candidate = strip_ternary_condition(argument)
    # Word-boundary match so `nullable` or `notNull` do not count.
    return re.search(r'(^|[:,\s(])null([,;)\s]|$)', candidate) is not None


def split_top_level_arguments(text):
    """
    Splits an argument list on the commas that separate arguments.

    A plain text.split(',') would also break apart `Map.of("a", 1)` and
    `List.of(x, y)`, shifting every position after it and turning the whole
    check into noise. So this walks the string and only splits on a comma
    that sits outside every bracket and outside every string literal.
    """
    arguments = []
    current = []
    depth = 0
    in_string = False
    index = 0

    while index < len(text):
        character = text[index]

        if in_string:
            current.append(character)
            if character == '\\':
                # Skip the escaped character so \" does not end the string.
                if index + 1 < len(text):
                    current.append(text[index + 1])
                    index += 1
            elif character == '"':
                in_string = False
            index += 1
            continue

        if character == '"':
            in_string = True
            current.append(character)
        elif character in '([<':
            depth += 1
            current.append(character)
        elif character in ')]>':
            depth -= 1
            current.append(character)
        elif character == ',' and depth == 0:
            arguments.append(''.join(current).strip())
            current = []
        else:
            current.append(character)
        index += 1

    tail = ''.join(current).strip()
    if tail:
        arguments.append(tail)
    return arguments


def read_argument_list(lines, opening_line):
    """
    Returns the text between a constructor's parentheses.

    The caller has matched a line that ENDS with the opening paren, so the
    arguments always begin on the following line and we begin already one
    level deep. Reading it that way avoids an earlier bug in this script: it
    used to hunt for the first paren on the matched line, which for a call
    nested inside something like `.map(post -> new PostResponse(` locked onto
    the wrong bracket, swallowed the constructor name into argument zero and
    reported every field as suspect.

    Comment lines are dropped so a comment mentioning "null" cannot be
    mistaken for an argument.
    """
    collected = []
    depth = 1

    for line in lines[opening_line + 1:]:
        stripped = line.strip()
        if stripped.startswith('//') or stripped.startswith('*'):
            continue
        # A trailing end-of-line comment would otherwise join the argument.
        if '//' in stripped:
            stripped = stripped.split('//')[0]

        for character in stripped:
            if character == '(':
                depth += 1
            elif character == ')':
                depth -= 1
                if depth == 0:
                    return ''.join(collected)
            collected.append(character)
        collected.append(' ')

    return None


def find_null_positions(records):
    """
    Scans every constructor call once and returns two maps:

      literal_nulls    record name -> {argument position}
      getter_arguments record name -> {(argument position, entity field name)}
    """
    literal_nulls = collections.defaultdict(set)
    getter_arguments = collections.defaultdict(set)

    for path in BACKEND.rglob('*.java'):
        if '/dto/' in str(path):
            continue
        lines = path.read_text().splitlines()

        for index, line in enumerate(lines):
            opener = re.search(r'new (\w+)\s*\($', line.strip())
            if not opener or opener.group(1) not in records:
                continue

            argument_text = read_argument_list(lines, index)
            if argument_text is None:
                continue

            for position, argument in enumerate(split_top_level_arguments(argument_text)):
                if is_literal_null(argument):
                    literal_nulls[opener.group(1)].add(position)

                source_field = getter_field_name(argument)
                if source_field is not None:
                    getter_arguments[opener.group(1)].add((position, source_field))

    return literal_nulls, getter_arguments


def main():
    records = read_records()
    if not records:
        print('No DTO records found - is the backend path right?')
        return 1

    nullable_columns = read_nullable_columns()
    literal_nulls, getter_arguments = find_null_positions(records)

    problems = []

    for name, positions in sorted(literal_nulls.items()):
        components, documented, path = records[name]
        for position in sorted(positions):
            if position >= len(components):
                continue
            field, field_type = components[position]
            if field_type in PRIMITIVES or field in documented:
                continue
            problems.append((name, field, path, 'passed a literal null'))

    for name, positions in sorted(getter_arguments.items()):
        components, documented, path = records[name]
        for position, source_field in sorted(positions):
            if position >= len(components):
                continue
            field, field_type = components[position]
            if field_type in PRIMITIVES or field in documented:
                continue
            if to_snake_case(source_field) not in nullable_columns:
                continue
            problems.append((name, field, path,
                             f'reads "{to_snake_case(source_field)}", which the schema allows to be null'))

    if not problems:
        print(f'PASS  {len(records)} DTO records checked, '
              'every nullable field documents it.')
        return 0

    print('FAIL  These fields are passed null somewhere but their javadoc')
    print('      does not mention it, so the generated TypeScript type will')
    print('      wrongly promise a value is always present:\n')
    seen = set()
    for name, field, path, why in problems:
        if (name, field) in seen:
            continue
        seen.add((name, field))
        relative = path.relative_to(BACKEND)
        print(f'      {name}.{field}  -  {why}')
        print(f'        {relative}')
    print('\n      Fix the @param text to say when it is null, then')
    print('      regenerate frontend/src/lib/types.ts.')
    return 1


if __name__ == '__main__':
    sys.exit(main())
