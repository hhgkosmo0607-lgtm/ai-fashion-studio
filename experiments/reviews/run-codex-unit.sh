#!/bin/zsh
# Codex implements one work unit in the codex worktree; output is shown live.
# usage: run-codex-unit.sh <work-unit-file-name> [model] [effort]  (default gpt-6-sol medium)
set -u
wt=${0:A:h}/../../../${WT:-ai-fashion-studio-codex}
cd $wt
prompt="You are implementing exactly one work unit in this repository. Read AGENTS.md and docs/work-units/$1 first, plus any design doc it links (for a review file, also the work unit it reviews), then do exactly what it asks and nothing else. Only create or edit files listed in its scope. Match the existing code style and conventions of nearby code; keep short 'why' comments. Run the checks the unit lists (Gradle with --offline; tests that need Docker/Testcontainers cannot run in your sandbox, so make them compile and leave them for the reviewer). When done, reply with a short summary: files, what you checked, anything you were unsure about."
env -u OPENAI_API_KEY codex exec --skip-git-repo-check -m "${2:-gpt-6-sol}" -c "model_reasoning_effort=\"${3:-medium}\"" \
  --disable apps --disable browser_use --disable computer_use -s workspace-write -C "$PWD" \
  --add-dir $HOME/.gradle -o /Users/oddnoise/01vscode/ai-fashion-studio/experiments/reviews/codex-$1.summary.md "$prompt" < /dev/null
echo "== Codex finished $1 (exit $?)"
