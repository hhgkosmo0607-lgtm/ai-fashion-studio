#!/bin/zsh
# Web research on the worker account (globalfashion, ~/.claude-account2) instead of the desktop lead account
# (user, 2026-11-30: "가급적 다른 클로드 계정을 써라"). The worker may read the repository and the web, nothing else:
# no edits, no shell. The answer is written to the report file by this script, not by the worker.
#
# usage: run-research.sh <brief.md> <report.md>     e.g. run-research.sh docs/style-rules/FORMULA-BRIEF.md reports/x.md
#   WORKER_CLAUDE_DIR   settings folder of the worker account (default ~/.claude-account2)
#   CLAUDE_MODEL        model (default opus)
set -u
root=${0:A:h}/../..
brief=$1; report=$2
claude_dir=${WORKER_CLAUDE_DIR:-$HOME/.claude-account2}
reports=$root/experiments/harness/reports
mkdir -p $reports ${report:h}
[ -f $brief ] || { echo "no such brief: $brief"; exit 2; }
log=$reports/research-${report:t:r}.log

(cd $root && env -u ANTHROPIC_API_KEY CLAUDE_CONFIG_DIR=$claude_dir claude -p "$(cat $brief)" \
  --model ${CLAUDE_MODEL:-opus} --permission-prompts none \
  --allowedTools Read Glob Grep WebFetch WebSearch \
  --disallowedTools Edit Write NotebookEdit Bash \
  --append-system-prompt "In this run you are a research worker for the lead session: read files and the web only, write nothing, and put your whole answer in your final reply. Paraphrase sources; quote no more than a few words." \
  --output-format stream-json --verbose < /dev/null) 2>&1 | tee -a $reports/live.jsonl > $log

python3 -c 'import json,sys
out=""
for l in open(sys.argv[1]):
    try: e=json.loads(l)
    except ValueError: continue
    if e.get("type")=="result": out=e.get("result") or ""
print(out)' $log > $report
grep -qiE "usage limit|hit your .*limit" $log && { echo "LIMIT — $report"; exit 1; }
[ -s $report ] && echo "DONE — $report" || { echo "EMPTY — see $log"; exit 1; }
