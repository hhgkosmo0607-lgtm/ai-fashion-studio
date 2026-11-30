#!/bin/zsh
# E11 trial: write (sol) and verify (astra) one explainer with the production prompts.
# usage: run.sh write <slug> "<topic>"   |   run.sh verify <slug> <manuscript.json>
set -u
here=${0:A:h}; p=$here/../../backend/src/main/resources/prompts/explainer
cmd=$1; slug=$2; out=$here/runs/$slug; mkdir -p $out
if [[ $cmd == write ]]; then
  env -u OPENAI_API_KEY codex exec --skip-git-repo-check -s read-only -m gpt-6-sol -c model_reasoning_effort=medium -C $out \
    --output-schema $p/manuscript-v1.schema.json -o $out/manuscript.json "$(cat $p/write-v${V:-1}.txt)

TOPIC: $3" < /dev/null > $out/write.log 2>&1
  echo "write exit=$?"
else
  m=$3; name=${m:t:r}
  vm=${VM:-gpt-6-astra}; ve=${VE:-medium}; ws=${WS:-live}; tag=${TAG:-}
  env -u OPENAI_API_KEY codex exec --skip-git-repo-check -s read-only -m $vm -c model_reasoning_effort=$ve -c web_search=\"$ws\" -C $out \
    --output-schema $p/verification-v1.schema.json -o $out/verify-$name$tag.json "$(cat $p/verify-v${V:-1}.txt)

ITEMS TO CHECK:
$(python3 $here/tool.py items $m)" < /dev/null > $out/verify-$name$tag.log 2>&1
  echo "verify exit=$?"
fi
