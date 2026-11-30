#!/bin/zsh
# One harness lap for a work unit (docs/HARNESS.md §3): worktree → worker → CHECK lines → one fix attempt → report.
#
# The worker is the worker Claude first: the Claude Code CLI signed in to a second account kept in its own settings
# folder (WORKER_CLAUDE_DIR), so the desktop app's account is never touched. Codex is short on quota (user,
# 2026-11-29: "가급적 다른 클로드 계정을 써라"), so it takes the unit only when the worker Claude says its usage limit is
# reached. Neither worker commits; the lead (desktop Claude) reviews the worktree and merges.
#
# usage: run-unit.sh <unit-file-name> [codex-model] [effort]      e.g. run-unit.sh CL-5-wear-photo.md
#   WORKER=auto (default: Claude, then Codex on a Claude limit) | claude | codex
#   WORKER_CLAUDE_DIR   settings folder of the worker account (default ~/.claude-account2)
#   CLAUDE_MODEL        model for the worker Claude (default opus)
#   CODEX_BIN / CLAUDE_BIN / WT   for the self-test only
set -u
root=${0:A:h}/../..
unit=$1; model=${2:-gpt-6-sol}; effort=${3:-medium}
slug=${unit:r}; branch=codex/${slug:l}
wt=$root/../${WT:-ai-fashion-studio-codex}
reports=$root/experiments/harness/reports
report=$reports/$slug.md
worker=${WORKER:-auto}
claude_dir=${WORKER_CLAUDE_DIR:-$HOME/.claude-account2}
codex_bin=${CODEX_BIN:-codex}
claude_bin=${CLAUDE_BIN:-claude}
usage() { $root/experiments/codex_usage.sh 2>/dev/null | grep -o '5h [0-9]*%' }
mkdir -p $reports

[ -f $root/docs/work-units/$unit ] || { echo "no such unit: docs/work-units/$unit"; exit 2; }
cd $root
git worktree prune
if [ ! -d $wt ]; then
  # a branch left from an earlier lap of the same unit is reused, not recreated
  if git show-ref -q --verify refs/heads/$branch; then
    git worktree add -q $wt $branch || exit 2
  else
    git worktree add -q $wt -b $branch || exit 2
  fi
fi
[ -d $wt/web ] && [ ! -e $wt/web/node_modules ] && ln -s $root/web/node_modules $wt/web/node_modules
[ -d $wt/mobile ] && [ ! -e $wt/mobile/node_modules ] && [ -d $root/mobile/node_modules ] && ln -s $root/mobile/node_modules $wt/mobile/node_modules

task="You are implementing exactly one work unit in this repository. Read AGENTS.md and docs/work-units/$unit first, plus any design doc it links (for a review file, also the work unit it reviews), then do exactly what it asks and nothing else. Only create or edit files listed in its scope. Match the existing code style and conventions of nearby code; keep short 'why' comments. Run the checks the unit lists. When done, reply with a short summary: files, what you checked, anything you were unsure about."

# Both workers' limit messages: Codex "You've hit your usage limit", Claude Code "You've hit your 5-hour limit".
hit_limit() { grep -qiE "usage limit|hit your .*limit" $1 }

run_codex() { # $1 prompt, $2 log
  (cd $wt && env -u OPENAI_API_KEY $codex_bin exec --skip-git-repo-check -m $model -c "model_reasoning_effort=\"$effort\"" \
    --disable apps --disable browser_use --disable computer_use -s workspace-write -C $wt \
    --add-dir $HOME/.gradle -o $reports/$slug.summary.md "$1" < /dev/null) > $2 2>&1
}

# The worker Claude may read and edit files and run the project's build and test commands, nothing else: no commits,
# no branch changes, no network tools. Anything outside the list is refused instead of asked (no one is there to answer).
run_claude() { # $1 prompt, $2 log
  (cd $wt && env -u ANTHROPIC_API_KEY CLAUDE_CONFIG_DIR=$claude_dir $claude_bin -p "$1" \
    --model ${CLAUDE_MODEL:-opus} --permission-mode acceptEdits --permission-prompts none \
    --allowedTools Read Edit Write Glob Grep "Bash(./gradlew *)" "Bash(cd *)" "Bash(npx tsc *)" "Bash(npx vitest *)" \
      "Bash(npx expo lint*)" "Bash(npm run *)" "Bash(git status*)" "Bash(git diff*)" "Bash(ls *)" \
    --disallowedTools "Bash(git commit*)" "Bash(git push*)" "Bash(git checkout*)" "Bash(git reset*)" "Bash(git branch*)" \
      WebFetch WebSearch \
    --append-system-prompt "In this run you are a worker, not the lead: CLAUDE.md's lead role (design decisions, ADRs, merging) does not apply. Stay inside the work unit's scope, never commit, and if the unit is unclear or needs a decision, stop and say so in your summary instead of deciding." \
    --add-dir $HOME/.gradle --output-format stream-json --verbose < /dev/null) 2>&1 | tee -a $reports/live.jsonl > $2
  # events stream into live.jsonl for watch-worker.sh; the run's own log keeps them too, and its final answer is the summary
  python3 -c 'import json,sys
out=""
for l in open(sys.argv[1]):
    try: e=json.loads(l)
    except ValueError: continue
    if e.get("type")=="result": out=e.get("result") or ""
print(out)' $2 > $reports/$slug.summary.md
}

before=$(usage)
note=""
if [[ $worker == codex ]]; then
  used=codex; run_codex "$task" $reports/$slug.codex.log
  hit_limit $reports/$slug.codex.log && { used=none; note="Codex 한도"; }
else
  used=claude; run_claude "$task" $reports/$slug.claude.log
  if hit_limit $reports/$slug.claude.log; then
    if [[ $worker == claude ]]; then
      used=none; note="작업자 Claude 한도 (WORKER=claude라 넘기지 않음)"
    else
      # each worker stops at its limit and is never pushed past it (E0); the unit moves to the other one instead
      used=codex; note="작업자 Claude 한도 → Codex로 넘김"
      run_codex "Another worker started this unit and stopped at its usage limit; its partial changes may already be in this worktree (check git status and git diff before you start). $task" $reports/$slug.codex.log
      hit_limit $reports/$slug.codex.log && { used=none; note="$note — Codex도 한도"; }
    fi
  fi
fi

run_checks() {
  local log=$1; : > $log
  grep '^CHECK:' $root/docs/work-units/$unit | sed 's/^CHECK: *//' | while read -r cmd; do
    echo "\$ $cmd" >> $log
    (cd $wt && eval "$cmd") >> $log 2>&1
    echo "exit $?" >> $log
  done
  grep -q 'exit [1-9]' $log && return 1 || return 0
}

checks=$reports/$slug.checks.log
if [[ $used == none ]]; then
  : > $checks
  result="BLOCKED(한도)"
elif [ -z "$(cd $wt && git status --porcelain)" ]; then
  # the worker stopped without changing anything (usually a scope question): passing checks would mean nothing
  : > $checks
  result="BLOCKED (작업자가 아무것도 바꾸지 않음 — 요약 확인)"
elif run_checks $checks; then result=PASS; else
  # one fix attempt with the failure log, by the worker that did the unit (struggle limit)
  tail -80 $checks > $wt/.harness-failure.txt
  fix="The checks for work unit docs/work-units/$unit failed. The log is in .harness-failure.txt. Fix the cause inside the unit's scope only, then stop. Reply with a short summary."
  if [[ $used == claude ]]; then run_claude "$fix" $reports/$slug.fix.log; else run_codex "$fix" $reports/$slug.fix.log; fi
  rm -f $wt/.harness-failure.txt
  if run_checks $checks; then result="PASS (after 1 fix)"; else result=BLOCKED; fi
fi
after=$(usage)

{
  echo "# $slug — $result"
  echo
  echo "- worker: $used${note:+ ($note)}"
  echo "- codex: $model / $effort, quota: $before → $after"
  [[ $used == claude ]] && echo "- worker Claude: ${CLAUDE_MODEL:-opus}, settings ${claude_dir/#$HOME/~}"
  echo "- branch: $branch (worktree $wt)"
  echo
  echo "## Worker summary"
  cat $reports/$slug.summary.md 2>/dev/null
  echo
  echo "## Changed files"
  (cd $wt && git status --short)
  echo
  echo "## Checks"
  echo '```'
  grep -E '^\$|^exit|FAILED|BUILD|Tests|error' $checks | head -60
  echo '```'
} > $report
echo "$result — $report"
[[ "$result" == BLOCKED* ]] && exit 1 || exit 0
