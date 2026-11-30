#!/bin/zsh
# Follows the worker Claude live (docs/HARNESS.md §3). Leave it open: each new run shows up below the last one.
live=${0:A:h}/reports/live.jsonl
mkdir -p ${live:h}; touch $live
echo "작업자 Claude를 기다리는 중… (Ctrl-C로 닫기)"
tail -n +1 -F $live 2>/dev/null | python3 -u ${0:A:h}/watch-worker.py
