"""E10 scorer: normalize like the domain (inch->cm, full->half) and compare with truth.json.
A reading 'would auto-save' when the checks find nothing; a wrong reading that would auto-save is the failure we must never have."""
import json, sys, pathlib
here = pathlib.Path(__file__).parent
runs = here / (sys.argv[1] if len(sys.argv) > 1 else "runs")
WIDTHS = {"CHEST", "WAIST", "HIP", "THIGH", "HEM"}
RANGE = {"LENGTH": (30, 140), "SHOULDER": (30, 70), "CHEST": (35, 90), "SLEEVE": (15, 95), "WAIST": (25, 70),
         "HIP": (35, 80), "RISE": (15, 45), "THIGH": (20, 50), "HEM": (10, 75), "INSEAM": (50, 100)}

def normalize(r):
    rows = []
    for row in r["rows"]:
        m = {}
        for col, v in zip(r["columns"], row["values"]):
            k = col["measurement"]
            if k == "IGNORE" or v is None:
                continue
            x = v * (2.54 if r["unit"] == "INCH" else 1)
            if k in WIDTHS and col["basis"] == "FULL":
                x /= 2
            m[k] = round(x, 1)
        rows.append({"label": row["label"], "measurements": m})
    return rows

def warnings(r, rows):
    w = []
    for row in rows:
        for k, x in row["measurements"].items():
            lo, hi = RANGE[k]
            if not lo <= x <= hi:
                w.append(f"S1 {row['label']}/{k}={x}")
    for a, b in zip(rows, rows[1:]):
        for k, x in a["measurements"].items():
            if k in b["measurements"] and b["measurements"][k] < x:
                w.append(f"S2 {k} {a['label']}>{b['label']}")
    if not rows or any(len(r_["measurements"]) < 2 for r_ in rows):
        w.append("S3 too few")
    if r["unreadable"]:
        w.append("S5 " + ",".join(r["unreadable"]))
    return w

truth = {c["id"]: c for c in json.loads((here / "truth.json").read_text())}
total = right = 0
silent = 0
for d in sorted(runs.iterdir()):
    f = d / "last-message.txt"
    if not f.exists() or d.name not in truth:
        continue
    r = json.loads(f.read_text())
    t = truth[d.name]
    rows = normalize(r)
    w = warnings(r, rows)
    errs = []
    if [x["label"] for x in rows] != [x["label"] for x in t["rows"]]:
        errs.append("labels " + str([x["label"] for x in rows]))
    for tr, gr in zip(t["rows"], rows):
        for k, x in tr["measurements"].items():
            total += 1
            g = gr["measurements"].get(k)
            if g is not None and abs(g - x) <= 0.5:
                right += 1
            else:
                errs.append(f"{tr['label']}/{k} want {x} got {g}")
        extra = set(gr["measurements"]) - set(tr["measurements"])
        if extra:
            errs.append(f"{tr['label']} extra {sorted(extra)}")
    ok = not errs
    if not ok and not w:
        silent += 1
    print(f"{d.name} {'OK ' if ok else 'BAD'} unit={r['unit']} warn={w or '-'} conf={r['confidence']}" + ("" if ok else "  " + "; ".join(errs[:4])))
print(f"numbers {right}/{total} = {right / max(total, 1):.1%}, wrong-and-would-auto-save: {silent}")
