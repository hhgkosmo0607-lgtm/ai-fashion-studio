#!/bin/zsh
# Read-only architecture review by Codex; the answer lands in codex-review.md next to this script.
cd ${0:A:h}/../..
env -u OPENAI_API_KEY codex exec --skip-git-repo-check -m gpt-6-astra -c 'model_reasoning_effort="medium"' \
  --disable apps --disable browser_use --disable computer_use -s read-only -C "$PWD" \
  -o experiments/reviews/codex-review.md "$(cat experiments/reviews/codex-review-prompt.txt)" < /dev/null
echo "== Codex review finished (exit $?)"
