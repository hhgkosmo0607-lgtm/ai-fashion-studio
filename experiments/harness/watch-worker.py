#!/usr/bin/env python3
"""Shows what the worker Claude is doing, live, in plain lines (docs/HARNESS.md §3).

usage: bash experiments/harness/watch-worker.sh   (follows reports/live.jsonl, which every run starts afresh)
Reads Claude Code's stream-json events from stdin; prints its words, each tool it uses, and how the run ended.
"""
import json
import sys
import time

GREY, BOLD, GREEN, RED, BLUE, RESET = "\033[90m", "\033[1m", "\033[32m", "\033[31m", "\033[34m", "\033[0m"


def short(value, limit=160):
    text = " ".join(str(value).split())
    return text if len(text) <= limit else text[: limit - 1] + "…"


def tool_line(name, args):
    # the one argument that says what the tool is doing
    for key in ("command", "file_path", "pattern", "path", "description", "url", "query"):
        if key in args:
            return f"{BLUE}▸ {name}{RESET} {short(args[key])}"
    return f"{BLUE}▸ {name}{RESET}"


for line in sys.stdin:
    line = line.strip()
    if not line:
        continue
    try:
        event = json.loads(line)
    except ValueError:
        print(GREY + short(line) + RESET, flush=True)
        continue
    kind = event.get("type")
    clock = time.strftime("%H:%M:%S")
    if kind == "system" and event.get("subtype") == "init":
        print(f"\n{BOLD}━━ {clock} 작업자 Claude 시작 ({event.get('model', '')}) — {event.get('cwd', '')}{RESET}", flush=True)
    elif kind == "assistant":
        for part in event.get("message", {}).get("content", []):
            if part.get("type") == "text" and part.get("text", "").strip():
                print(f"{GREY}{clock}{RESET} {part['text'].strip()}", flush=True)
            elif part.get("type") == "tool_use":
                print(f"{GREY}{clock}{RESET} {tool_line(part.get('name', ''), part.get('input', {}))}", flush=True)
    elif kind == "user":
        for part in event.get("message", {}).get("content", []) if isinstance(event.get("message", {}).get("content"), list) else []:
            if part.get("type") == "tool_result" and part.get("is_error"):
                content = part.get("content")
                text = content if isinstance(content, str) else " ".join(c.get("text", "") for c in content or [] if isinstance(c, dict))
                print(f"{GREY}{clock}{RESET}   {RED}✗ {short(text, 200)}{RESET}", flush=True)
    elif kind == "result":
        ok = event.get("subtype") == "success" and not event.get("is_error")
        mins = event.get("duration_ms", 0) / 60000
        color = GREEN if ok else RED
        print(f"{color}{BOLD}━━ {clock} 끝 ({'성공' if ok else '실패'}, {mins:.1f}분){RESET}\n", flush=True)
