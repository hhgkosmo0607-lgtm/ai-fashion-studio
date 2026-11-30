"""Token use of the newest Codex session whose cwd is the given folder (cost proxy that other apps cannot disturb)."""
import glob, json, os, sys
cwd = os.path.abspath(sys.argv[1])
files = sorted(glob.glob(os.path.expanduser('~/.codex/sessions/**/*.jsonl'), recursive=True), key=os.path.getmtime, reverse=True)[:40]
for f in files:
    txt = open(f).read()
    if f'"cwd":"{cwd}"' not in txt:
        continue
    last = None; searches = txt.count('"type":"search"')
    for line in txt.splitlines():
        if '"total_token_usage"' in line:
            last = json.loads(line)['payload']['info']['total_token_usage']
    print(f"input {last['input_tokens']} (cached {last.get('cached_input_tokens',0)}) output {last['output_tokens']} searches {searches}")
    break
