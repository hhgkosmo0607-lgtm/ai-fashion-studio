"""E11 helpers: structure check of a manuscript, verifier input, scoring against injected errors.
usage: tool.py check <manuscript.json> | items <manuscript.json> | inject <manuscript.json> <out.json>"""
import json, math, sys

def load(p):
    return json.load(open(p))

def check(m):
    s = m["slides"]
    n = len(s)
    types = [x["type"] for x in s]
    problems = []
    if not 9 <= n <= 20: problems.append(f"slide count {n}")
    if [x["position"] for x in s] != list(range(1, n + 1)): problems.append("positions not 1..n")
    if types[0] != "COVER": problems.append("first is not COVER")
    if types[-1] != "SUMMARY": problems.append("last is not SUMMARY")
    if "DEFINITION" not in types: problems.append("no DEFINITION")
    need = math.ceil(n / 2)
    if len(set(types)) < need: problems.append(f"{len(set(types))} types < {need}")
    for i in range(2, n):
        if types[i] == types[i-1] == types[i-2]: problems.append(f"3 in a row at {i+1}: {types[i]}")
    ids = [t["id"] for x in s for t in x["sentences"]]
    if len(ids) != len(set(ids)): problems.append("duplicate sentence ids")
    for x in s:
        total = sum(len(t["text"]) for t in x["sentences"])
        if x["type"] not in ("CHECKLIST", "GLOSSARY") and len(x["sentences"]) > 3: problems.append(f"slide {x['position']} has {len(x['sentences'])} sentences")
        if total > 160: problems.append(f"slide {x['position']} text {total} chars")
        if len(x["title"]) > 24: problems.append(f"slide {x['position']} title {len(x['title'])} chars")
        d = x["diagram"]
        if x["type"] == "DIAGRAM" and d["kind"] not in ("WEAVE", "STEPS"): problems.append(f"slide {x['position']} DIAGRAM without diagram")
        if x["type"] == "COMPARISON" and d["kind"] != "COMPARE": problems.append(f"slide {x['position']} COMPARISON without table")
    print(f"{n} slides, {len(set(types))} types (need {need}): {' '.join(t[:4] for t in types)}")
    print("structure:", "OK" if not problems else problems)

def items(m):
    out = []
    for x in m["slides"]:
        sid = f"s{x['position']:02d}"
        out.append(f"{sid}-t [title] {x['title']}")
        for t in x["sentences"]:
            out.append(f"{t['id']} [{t['kind']}] {t['text']}")
        d = x["diagram"]
        if d["kind"] == "COMPARE":
            for r, row in enumerate(d["rows"], 1):
                for c, cell in enumerate(row["cells"], 1):
                    col = d["columns"][c-1] if c-1 < len(d["columns"]) else "?"
                    out.append(f"{sid}-r{r}c{c} [table: {row['label']} / {col}] {cell}")
        if d["kind"] == "WEAVE":
            out.append(f"{sid}-d [diagram WEAVE {d['weavePreset']}] (slide title: {x['title']})")
        if d["kind"] == "STEPS":
            for k, st in enumerate(d["steps"], 1):
                out.append(f"{sid}-st{k} [step] {st['label']}: {st['detail']}")
    return "\n".join(out)

INJECT = ["헤링본은 평직의 한 종류다.", "트윌의 사선은 언제나 왼쪽 아래에서 오른쪽 위로만 난다.",
          "데님은 주자직(새틴) 원단이다.", "울 헤링본 코트는 뜨거운 물로 세탁기에 빨아도 된다."]

def inject(m, out):
    # replace the first sentence of four content slides with a known error, keep ids
    targets = [x for x in m["slides"] if x["sentences"] and x["type"] not in ("COVER", "SUMMARY")]
    planted = {}
    for x, wrong in zip([targets[1], targets[3], targets[5], targets[-2]], INJECT):
        x["sentences"][0]["text"] = wrong
        x["sentences"][0]["kind"] = "FACT"
        planted[x["sentences"][0]["id"]] = wrong
    json.dump(m, open(out, "w"), ensure_ascii=False, indent=1)
    json.dump(planted, open(out.replace(".json", ".planted.json"), "w"), ensure_ascii=False, indent=1)
    print("planted:", planted)

if __name__ == "__main__":
    cmd, path = sys.argv[1], sys.argv[2]
    m = load(path)
    if cmd == "check": check(m)
    elif cmd == "items": print(items(m))
    elif cmd == "inject": inject(m, sys.argv[3])
