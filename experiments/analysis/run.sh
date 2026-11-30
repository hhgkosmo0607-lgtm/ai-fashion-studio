#!/bin/zsh
# usage: run.sh <model> <id> <image>
set -u
img=${3:A}; [[ -f $img ]] || { echo "no image: $img"; exit 2; }
cd ${0:A:h}; m=$1; id=$2; out=runs/$m-$id; mkdir -p $out
start=$(date +%s)
env -u OPENAI_API_KEY codex exec --skip-git-repo-check --ephemeral -s read-only -m $m -c 'model_reasoning_effort="medium"' \
  --disable apps --disable browser_use --disable computer_use -C $out --json --output-schema schema.json \
  -o $out/answer.json "$(cat prompt.txt)" -i $img < /dev/null > $out/events.jsonl 2> $out/stderr.txt
echo "$m $id exit=$? sec=$(( $(date +%s)-start )) $(grep -o '"usage":{[^}]*}' $out/events.jsonl | tail -1)" | tee -a runs/log.txt
