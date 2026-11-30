#!/bin/zsh
# Prints the ChatGPT plan usage last reported by Codex (needs a non-ephemeral run in the window).
files=($(ls -t ~/.codex/sessions/**/*.jsonl(N) | head -30))
(( ${#files} )) || { echo "no codex session yet"; exit 1; }
python3 - $files <<'PY'
import json, sys, datetime
rl = None
# newest session first; a run still in progress may not have reported yet
for path in sys.argv[1:]:
    for line in open(path):
        p = json.loads(line).get('payload')
        r = p.get('rate_limits') if isinstance(p, dict) else None
        # a refused run reports a "premium" bucket with no windows; skip it
        if r and r.get('primary') and r.get('secondary'):
            rl = r
    if rl:
        break
if not rl:
    sys.exit("no usage reported in the latest session")
t = lambda s: datetime.datetime.fromtimestamp(s).strftime('%m-%d %H:%M')
print(f"5h {rl['primary']['used_percent']:.0f}% (reset {t(rl['primary']['resets_at'])})  "
      f"week {rl['secondary']['used_percent']:.0f}% (reset {t(rl['secondary']['resets_at'])})")
PY
