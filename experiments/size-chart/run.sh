#!/bin/zsh
# E10: read each synthetic size chart with the production prompt and schema (docs/SIZE-CHART.md §6).
# usage: run.sh [model]   results land in runs/<case>/
set -u
here=${0:A:h}
prompts=$here/../../backend/src/main/resources/prompts
model=${1:-gpt-6-astra}
runs=${2:-runs}
for img in $here/cases/*.png; do
  id=${img:t:r}
  out=$here/$runs/$id
  mkdir -p $out
  [ -s $out/last-message.txt ] && continue
  start=$(date +%s)
  env -u OPENAI_API_KEY codex exec --skip-git-repo-check -s read-only -m $model -c model_reasoning_effort=medium \
    -C $out --output-schema $prompts/size-chart.schema.json -o $out/last-message.txt \
    "$(cat $prompts/size-chart-v1.txt)" -i $img < /dev/null > $out/stdout.txt 2> $out/stderr.txt
  echo "$id exit=$? seconds=$(( $(date +%s) - start ))"
done
