"""Merge the formula research reports into one checked file (docs/style-rules/formulas/formulas.jsonl).

Reads every `{"id":...}` line in docs/style-rules/formulas/raw/*.md, fills keys the reports left out, checks the
enums against FORMULA-BRIEF.md, marks near-duplicates (same slots, types and colours) and prints a summary.
Run: python3 -I experiments/style-rules/build_formulas.py
"""
import collections
import glob
import json
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
RAW = os.path.join(ROOT, 'docs', 'style-rules', 'formulas', 'raw')
OUT = os.path.join(ROOT, 'docs', 'style-rules', 'formulas', 'formulas.jsonl')

OCCASIONS = {'DAILY', 'OFFICE_BC', 'OFFICE_BUSINESS', 'DATE', 'WEEKEND', 'TRAVEL', 'WEDDING_GUEST', 'FORMAL',
             'LOUNGE', 'FUNERAL'}
STYLES = {'MINIMAL', 'CLASSIC', 'PREPPY', 'STREET', 'SPORTY', 'WORKWEAR', 'GORPCORE', 'CITYBOY', 'ROMANTIC', 'BOHO',
          'ROCK', 'VINTAGE'}
SLOTS = {'OUTER', 'TOP', 'MID_LAYER', 'BOTTOM', 'DRESS', 'SHOES', 'BAG', 'ACCESSORY', 'SCARF', 'EYEWEAR'}
ENUMS = {
    'fit': {'SLIM', 'REGULAR', 'RELAXED', 'OVERSIZED'},
    'legShape': {'SKINNY', 'SLIM', 'TAPERED', 'STRAIGHT', 'BOOTCUT', 'FLARE', 'WIDE', 'BAGGY'},
    'skirtShape': {'PENCIL', 'STRAIGHT', 'A_LINE', 'PLEATED', 'FLARE', 'TIERED'},
    'warmth': {'THIN', 'MEDIUM', 'THICK'},
    'tuck': {'NONE', 'FRONT', 'FULL'},
}
ITEM_KEYS = ['slot', 'type', 'color', 'fit', 'lengthLevel', 'legShape', 'skirtShape', 'warmth', 'tuck', 'optional']


def norm(text):
    return re.sub(r'[^a-z0-9]+', ' ', (text or '').lower()).strip()


def main():
    formulas, problems = [], []
    for path in sorted(glob.glob(os.path.join(RAW, '*.md'))):
        source = os.path.basename(path)[:-3]
        for n, line in enumerate(open(path, encoding='utf-8'), 1):
            line = line.strip()
            if not line.startswith('{"id"'):
                continue
            try:
                f = json.loads(line)
            except json.JSONDecodeError as e:
                problems.append(f'{source}:{n} JSON {e}')
                continue
            f['segment'] = source
            # Funerals were filed under FORMAL by one report before FUNERAL existed (lead decision 2026-11-30).
            if f['id'].startswith('F-FUN-'):
                f['occasion'] = 'FUNERAL'
            if f.get('occasion') not in OCCASIONS:
                problems.append(f"{f['id']} occasion {f.get('occasion')}")
            f['style'] = [s for s in f.get('style', []) if s in STYLES or problems.append(f"{f['id']} style {s}")]
            items = []
            for item in f.get('items', []):
                item = {k: item.get(k) for k in ITEM_KEYS} | {'optional': bool(item.get('optional'))}
                if item['slot'] not in SLOTS:
                    problems.append(f"{f['id']} slot {item['slot']}")
                for key, allowed in ENUMS.items():
                    if item[key] is not None and item[key] not in allowed:
                        problems.append(f"{f['id']} {key} {item[key]} -> null")
                        item[key] = None
                level = item['lengthLevel']
                if level is not None and not (isinstance(level, int) and 1 <= level <= 12):
                    problems.append(f"{f['id']} lengthLevel {level} -> null")
                    item['lengthLevel'] = None
                items.append(item)
            f['items'] = items
            formulas.append(f)

    # ids are unique per report, not across them
    seen = collections.Counter(f['id'] for f in formulas)
    for f in formulas:
        if seen[f['id']] > 1:
            f['id'] = f"{f['id']}-{f['segment']}"

    # Near-duplicates: the same required slots with the same type and colour words, from different reports.
    groups = collections.defaultdict(list)
    for f in formulas:
        key = tuple(sorted((i['slot'], norm(i['type']), norm(i['color'])) for i in f['items'] if not i['optional']))
        groups[key].append(f)
    for group in groups.values():
        for f in group[1:]:
            f['duplicateOf'] = group[0]['id']

    # Source check (docs/style-rules/formulas/verify/verdicts.tsv, 2026-11-30): formulas the collectors called HIGH
    # are re-graded by what their sources actually show; unlisted checked ones are PARTIAL.
    verdicts = {}
    vpath = os.path.join(ROOT, 'docs', 'style-rules', 'formulas', 'verify', 'verdicts.tsv')
    if os.path.exists(vpath):
        for line in open(vpath, encoding='utf-8'):
            if line.startswith('#') or not line.strip():
                continue
            part = line.rstrip('\n').split('\t')
            verdicts.setdefault(part[1], part[2])
    for f in formulas:
        if f.get('consensus') == 'HIGH' and f.get('expected') != 'BAD':
            f['verified'] = verdicts.get(f['id'], 'PARTIAL')
            f['consensus'] = {'CONFIRMED': 'HIGH', 'PARTIAL': 'MEDIUM'}.get(f['verified'], 'LOW')

    with open(OUT, 'w', encoding='utf-8') as out:
        for f in formulas:
            out.write(json.dumps(f, ensure_ascii=False) + '\n')

    count = lambda key: collections.Counter(f.get(key) for f in formulas)
    print('formulas', len(formulas), 'duplicates', sum('duplicateOf' in f for f in formulas))
    print('by segment', dict(count('segment')))
    print('by occasion', dict(count('occasion')))
    print('by gender', dict(count('gender')))
    print('by consensus', dict(count('consensus')))
    print('by style', dict(collections.Counter(s for f in formulas for s in f['style'])))
    temps = collections.Counter()
    for f in formulas:
        lo, hi = (f.get('temp_c') or [None, None])[:2]
        for band, (a, b) in {'≤4': (-30, 4), '5–11': (5, 11), '12–16': (12, 16), '17–22': (17, 22), '23+': (23, 40)}.items():
            if lo is not None and hi is not None and lo <= b and hi >= a:
                temps[band] += 1
    print('by temperature band', dict(temps))
    print('problems', len(problems))
    for p in problems:
        print('  ', p)
    return 0


if __name__ == '__main__':
    sys.exit(main())
