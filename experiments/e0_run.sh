#!/bin/zsh
# Phase 0 E0: run one Codex CLI image generation on the ChatGPT plan (no API key).
# usage: e0_run.sh <test-id> <prompt-file> [reference-image ...]
set -u
id=$1; prompt_file=$2; shift 2
root=${0:A:h}/runs/e0/$id
mkdir -p "$root"
cp "$prompt_file" "$root/prompt.txt"
img_args=()
for f in "$@"; do cp "$f" "$root/"; img_args+=(-i "$root/${f:t}"); done
start=$(date +%s)
env -u OPENAI_API_KEY codex exec --skip-git-repo-check --ephemeral -s workspace-write \
  -C "$root" --json -o "$root/last-message.txt" "$(cat "$root/prompt.txt")" "${img_args[@]}" \
  < /dev/null > "$root/events.jsonl" 2> "$root/stderr.txt"
code=$?
echo "$id exit=$code seconds=$(( $(date +%s) - start ))" | tee "$root/result.txt"
cat "$root/last-message.txt"; echo
for p in "$root"/*.png(N); do sips -g pixelWidth -g pixelHeight "$p" | tail -2 | tr '\n' ' '; echo " ${p:t}"; done | tee -a "$root/result.txt"
grep -o '"usage":{[^}]*}' "$root/events.jsonl" | tail -1 | tee -a "$root/result.txt"
