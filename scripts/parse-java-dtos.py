"""
Generates the frontend's types.ts from the backend's Java DTO records.

Why from Java and not from OpenAPI: springdoc marks almost nothing as
"required", so an OpenAPI-driven generator makes every single field nullable.
That produces types that are technically safe and practically useless - the
frontend ends up wrapping every field in a null check that can never fire, and
the real nullable fields stop standing out.

A Java record declares the difference exactly:
  int / boolean / long   -> can never be null
  Integer / Boolean      -> can be null, that is the only reason to box it
  List<T> / Set<T>       -> always sent, possibly empty
Everything else is a reference type, and for those the record's own javadoc is
the source of truth: if the @param says it can be null, it is optional.
"""
import json
import pathlib
import re
import sys

# Resolved from this file's own location rather than hardcoded, so the same
# script runs from a developer's checkout and from a CI runner, where the
# repository is not at /data/mindspace.
ROOT = pathlib.Path(__file__).resolve().parent.parent
BACKEND = ROOT / 'backend/src/main/java/com/mindspace'

# Intermediate files. Kept in a build directory inside the repo instead of
# /tmp so that the two halves of the generator (this file and emit-types.py)
# agree on a location that exists on every platform and is gitignored.
BUILD = ROOT / 'scripts/build'
BUILD.mkdir(parents=True, exist_ok=True)
RECORDS_JSON = BUILD / 'records.json'
OPENAPI_JSON = BUILD / 'openapi.json'

PRIMITIVE_TO_TS = {
    'int': 'number', 'long': 'number', 'double': 'number', 'float': 'number',
    'short': 'number', 'byte': 'number', 'boolean': 'boolean', 'char': 'string',
}
BOXED_TO_TS = {
    'Integer': 'number', 'Long': 'number', 'Double': 'number', 'Float': 'number',
    'Short': 'number', 'Byte': 'number', 'Boolean': 'boolean',
    'BigDecimal': 'number', 'Character': 'string',
}
STRINGLIKE = {
    'String', 'UUID', 'Instant', 'LocalDate', 'LocalTime', 'LocalDateTime',
    'OffsetDateTime', 'ZonedDateTime', 'ZoneId', 'Duration',
}


def strip_annotations(text):
    """Removes @Annotation and @Annotation(...) including nested parentheses.

    Written as a scanner rather than a regex because annotation arguments nest
    - @Size(message = "a (b) c") - and a regex that handles arbitrary nesting
    is both unreadable and easy to get subtly wrong.
    """
    out = []
    index = 0
    while index < len(text):
        if text[index] == '@':
            index += 1
            while index < len(text) and (text[index].isalnum() or text[index] == '_'):
                index += 1
            # Skip whitespace between the name and an opening bracket.
            look = index
            while look < len(text) and text[look] in ' \t\n\r':
                look += 1
            if look < len(text) and text[look] == '(':
                depth = 0
                index = look
                while index < len(text):
                    if text[index] == '(':
                        depth += 1
                    elif text[index] == ')':
                        depth -= 1
                        if depth == 0:
                            index += 1
                            break
                    index += 1
            continue
        out.append(text[index])
        index += 1
    return ''.join(out)


def java_to_ts(java_type):
    """Returns (tsType, neverNull)."""
    java_type = java_type.strip()

    collection = re.match(r'(?:List|Set|Collection)<(.+)>$', java_type)
    if collection:
        inner, _ = java_to_ts(collection.group(1))
        return f'{inner}[]', True          # always sent, may be empty

    mapping = re.match(r'Map<\s*([^,]+),\s*(.+)>$', java_type)
    if mapping:
        key, _ = java_to_ts(mapping.group(1))
        value, _ = java_to_ts(mapping.group(2))
        key = key if key == 'string' else 'string'
        return f'Record<{key}, {value}>', True

    optional = re.match(r'Optional<(.+)>$', java_type)
    if optional:
        inner, _ = java_to_ts(optional.group(1))
        return inner, False

    if java_type in PRIMITIVE_TO_TS:
        return PRIMITIVE_TO_TS[java_type], True
    if java_type in BOXED_TO_TS:
        return BOXED_TO_TS[java_type], False
    if java_type in STRINGLIKE:
        return 'string', True
    if java_type.endswith('[]'):
        inner, _ = java_to_ts(java_type[:-2])
        return f'{inner}[]', True
    # A nested DTO or an enum. Enums arrive as strings.
    return java_type, True


NULL_HINT = re.compile(
    r'\bnull\b|\bor nothing\b|\bempty when\b|\bomitted\b|\bonly (?:set|filled|present)\b',
    re.IGNORECASE)


def parse_record(text, path):
    """Pulls the record name, its @param docs, and its components out of a file."""
    match = re.search(r'public record (\w+)\s*\(', text)
    if not match:
        return None
    name = match.group(1)

    # The class-level javadoc immediately before "public record".
    doc_block = ''
    doc = re.search(r'/\*\*(.*?)\*/\s*public record', text, re.DOTALL)
    param_docs = {}
    if doc:
        doc_block = doc.group(1)
        for pname, pdesc in re.findall(r'@param\s+(\w+)\s+([^\n]*(?:\n\s*\*(?!\s*@)[^\n]*)*)',
                                       doc_block):
            clean = re.sub(r'\n\s*\*\s*', ' ', pdesc).strip()
            param_docs[pname] = re.sub(r'\s+', ' ', clean)

    # Everything between the record's parentheses.
    start = match.end()
    depth = 1
    index = start
    while depth > 0 and index < len(text):
        if text[index] == '(':
            depth += 1
        elif text[index] == ')':
            depth -= 1
        index += 1
    body = text[start:index - 1]

    # Strip comments and annotations from the WHOLE component list before
    # splitting it, not afterwards. A validation annotation such as
    #   @Size(min = 12, max = 200, message = "...")
    # contains commas, so splitting first turns one field into four pieces of
    # nonsense. (It did exactly that on the first attempt.)
    body = re.sub(r'//[^\n]*', '', body)
    body = re.sub(r'/\*.*?\*/', '', body, flags=re.DOTALL)
    body = strip_annotations(body)

    # Split components on commas that are outside generics and parentheses.
    components = []
    depth = 0
    current = ''
    for ch in body:
        if ch in '<(':
            depth += 1
        elif ch in '>)':
            depth -= 1
        if ch == ',' and depth == 0:
            components.append(current)
            current = ''
        else:
            current += ch
    if current.strip():
        components.append(current)

    fields = []
    for component in components:
        parts = component.split()
        if len(parts) < 2:
            continue
        field_name = parts[-1]
        java_type = ' '.join(parts[:-1])
        ts_type, never_null = java_to_ts(java_type)
        description = param_docs.get(field_name, '')

        # A Java PRIMITIVE cannot hold null. That is a fact about the language,
        # not a documentation choice, so the javadoc is not allowed to override
        # it - only to inform the reference-type case.
        #
        # This ordering matters and it caught a real mistake. TodaysMoodResponse
        # declares `boolean logged` and its javadoc says "so the client never
        # has to consider a third, null state". The old rule scanned that text
        # for the word "null", found it, and emitted `logged: boolean | null` -
        # from a sentence whose entire purpose was to say the opposite. Every
        # call site would then have needed a null check that can never fire.
        #
        # The general lesson: a heuristic that looks for a word cannot tell
        # assertion from denial. So it is only consulted where it is the only
        # evidence available.
        if java_type.strip() in PRIMITIVE_TO_TS:
            nullable = False
        else:
            nullable = (not never_null) or bool(NULL_HINT.search(description))

        fields.append((field_name, ts_type, nullable, description, java_type))

    # The first paragraph of the class javadoc, as the interface's own comment.
    summary = ''
    if doc_block:
        first = doc_block.split('@param')[0]
        first = re.sub(r'<[^>]+>', '', first)
        first = re.sub(r'\{@\w+\s+#?([^}]+)\}', r'\1', first)
        lines = [re.sub(r'^\s*\*\s?', '', ln).strip() for ln in first.split('\n')]
        paragraphs, buffer = [], []
        for ln in lines:
            if not ln:
                if buffer:
                    paragraphs.append(' '.join(buffer))
                    buffer = []
            else:
                buffer.append(ln)
        if buffer:
            paragraphs.append(' '.join(buffer))
        summary = '\n\n'.join(paragraphs[:2])

    return {'name': name, 'fields': fields, 'summary': summary,
            'path': path.relative_to(BACKEND).as_posix()}


def wrap(text, width, indent):
    words, lines, current = text.split(), [], ''
    for word in words:
        if len(current) + len(word) + 1 > width:
            lines.append(current)
            current = word
        else:
            current = f'{current} {word}'.strip()
    if current:
        lines.append(current)
    return [f'{indent}{ln}' for ln in lines]


records = {}
for path in sorted(BACKEND.rglob('*.java')):
    text = path.read_text()
    if 'public record' not in text:
        continue
    parsed = parse_record(text, path)
    if parsed:
        records[parsed['name']] = parsed

json.dump(records, open(RECORDS_JSON, 'w'), indent=1)
print(f'parsed {len(records)} record DTOs')

# Cross-check against the running application's OpenAPI document, so a DTO
# cannot be silently missed by the regex above.
#
# Optional on purpose. Fetching it needs the backend running, and requiring
# that would mean the "are the committed types still in sync with the Java?"
# check in CI could only run in a job with a database. Skipping it costs one
# safety net and keeps the generator usable as a pure static tool - so it says
# loudly that it skipped, rather than quietly passing.
if OPENAPI_JSON.exists():
    spec = json.load(open(OPENAPI_JSON))
    missing = sorted(set(spec['components']['schemas']) - set(records) - {'LocalTime'})
    if missing:
        print('NOT PARSED FROM JAVA:', ', '.join(missing))
        sys.exit(1)
    print('cross-checked against the running API: every documented schema was parsed')
else:
    print(f'NOTE: {OPENAPI_JSON.name} not present, so the cross-check against the '
          f'running API was skipped. To include it: '
          f'curl -s localhost:8080/v3/api-docs > {OPENAPI_JSON}')
