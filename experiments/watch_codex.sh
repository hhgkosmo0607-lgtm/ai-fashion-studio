#!/bin/zsh
# Phase 0: show what Codex is doing in the newest run folder, live, in plain words.
cd ${0:A:h}/runs/e0
last=""
while true; do
  d=$(ls -td */ 2>/dev/null | grep -v failed | head -1); d=${d%/}
  if [[ $d != $last && -f $d/events.jsonl ]]; then
    last=$d; print -P "\n%B== $d ($(date +%H:%M:%S)) 시작%b"
    tail -n +1 -F $d/events.jsonl 2>/dev/null | python3 -u -c '
import json,sys
for l in sys.stdin:
    try: e=json.loads(l)
    except: continue
    t=e.get("type",""); it=e.get("item",{}); k=it.get("type","")
    if t=="turn.started": print("  코덱스 작업 시작")
    elif k=="agent_message": print("  코덱스:", it.get("text","")[:200])
    elif k=="command_execution" and t=="item.started": print("  실행:", it.get("command","")[:160])
    elif t=="turn.completed": print("  완료. 토큰", e.get("usage",{}).get("input_tokens")); sys.exit()
    elif t in ("turn.failed","error"): print("  오류:", str(e.get("error") or e.get("message"))[:200])
' &
    tp=$!
  fi
  sleep 3
  [[ -n ${tp:-} ]] && ! kill -0 $tp 2>/dev/null && tp=""
done
