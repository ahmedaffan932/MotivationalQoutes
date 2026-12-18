"""Builds app/src/main/assets/newyear_2027.json from tools/newyear/texts/<group>.txt.

Run:  python -I tools/newyear/build_seed.py [version]

One text per line; a line that starts with # is a note and is skipped. In classic.txt a line is
"quote | author"; " / " marks where a line of verse ends in the source. On a phone a line of verse is
wider than the card, so the app shows verse as running text and the mark becomes a space. Every text gets:
- a fixed negative id: the group's base minus the text's number in its file. Phones keep favourites by id,
  so after a release only ADD lines at the end of a file; to change a text keep its place, and raise the
  version.
- a Popularity that sorts the "All" list as one text from each group in turn, best first.
- a card background (0..15 = ny_bg_01..16) from the group's own short list.
"""
import io
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ASSET = os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'assets', 'newyear_2027.json')
CATEGORY = 'new year'
BACKGROUNDS = 16
MAX_LENGTH = 220

# tag, id base, backgrounds that suit the group (index into ny_bg_01..16)
GROUPS = [
    ('everyone', -1000, [0, 7, 11, 12, 2, 13, 5, 1]),
    ('family', -2000, [10, 1, 4, 3, 0, 8]),
    ('friends', -3000, [14, 12, 5, 6, 2, 10]),
    ('love', -4000, [15, 8, 3, 5, 1]),
    ('colleagues', -5000, [6, 4, 1, 7, 2]),
    ('funny', -6000, [14, 2, 12, 5]),
    ('status', -7000, [11, 7, 0, 13, 15, 9]),
    ('motivation', -8000, [9, 4, 6, 0, 1, 10]),
    ('resolutions', -9000, [9, 4, 13, 7, 6]),
    ('classic', -10000, [3, 13, 8, 1, 0, 4]),
]
# The order inside one round of the "All" list.
ROUND = ['everyone', 'family', 'friends', 'love', 'status', 'motivation', 'funny', 'colleagues',
         'resolutions', 'classic']
ALLOWED = set(' !"\'(),-.:;?' + '0123456789' + 'abcdefghijklmnopqrstuvwxyz' + 'ABCDEFGHIJKLMNOPQRSTUVWXYZ')


def main():
    version = int(sys.argv[1]) if len(sys.argv) > 1 else 1
    items, seen, problems = [], {}, []
    for tag, base, walls in GROUPS:
        path = os.path.join(HERE, 'texts', tag + '.txt')
        lines = [ln.strip() for ln in io.open(path, encoding='utf-8').read().splitlines()]
        lines = [ln for ln in lines if ln and not ln.startswith('#')]
        for n, line in enumerate(lines):
            quote, author = line, ''
            if tag == 'classic':
                quote, _, author = (part.strip() for part in line.rpartition('|'))
                if not quote or not author:
                    problems.append('%s text %d: expected "quote | author"' % (tag, n + 1))
                quote = quote.replace(' / ', ' ')   # see the note at the top: verse is shown as running text
            where = '%s text %d' % (tag, n + 1)
            if len(quote) > MAX_LENGTH:
                problems.append('%s: %d characters' % (where, len(quote)))
            odd = sorted(set(quote + author) - ALLOWED)
            if odd:
                problems.append('%s: unexpected characters %r' % (where, odd))
            key = quote.lower()
            if key in seen:
                problems.append('%s: same text as %s' % (where, seen[key]))
            seen[key] = where
            items.append({
                'id': base - (n + 1),
                'Quote': quote,
                'Author': author,
                'Tags': [tag],
                'Popularity': float(100000 - n * 10 - ROUND.index(tag)),
                'Category': CATEGORY,
                'wall': walls[n % len(walls)],
            })
            assert 0 <= items[-1]['wall'] < BACKGROUNDS
    if problems:
        sys.exit('\n'.join(problems))
    assert len({i['id'] for i in items}) == len(items)
    items.sort(key=lambda i: -i['Popularity'])
    body = ',\n'.join('    ' + json.dumps(i, ensure_ascii=True, separators=(',', ':')) for i in items)
    text = '{\n  "version": %d,\n  "items": [\n%s\n  ]\n}\n' % (version, body)
    io.open(ASSET, 'w', encoding='utf-8', newline='\n').write(text)
    counts = {tag: sum(1 for i in items if i['Tags'] == [tag]) for tag, _, _ in GROUPS}
    print(len(items), 'texts, version', version, counts)


if __name__ == '__main__':
    main()
