"""E10 dataset: synthetic size-chart captures that look like phone screenshots of shop apps.
Each case writes cases/NN.html, cases/NN.png and the expected reading in truth.json
(cm, width measurements as half/flat values, docs/SIZE-CHART.md §3)."""
import json, subprocess, pathlib

ROOT = pathlib.Path(__file__).parent
OUT = ROOT / "cases"
OUT.mkdir(exist_ok=True)
CHROME = pathlib.Path.home() / "Library/Caches/ms-playwright/chromium_headless_shell-1248/chrome-headless-shell-mac-arm64/chrome-headless-shell"
WIDTHS = {"CHEST", "WAIST", "HIP", "THIGH", "HEM"}

CSS = """body{margin:0;font-family:-apple-system,'Apple SD Gothic Neo',sans-serif;background:%(bg)s;color:%(fg)s}
.bar{height:44px;display:flex;align-items:center;justify-content:center;font-weight:600;border-bottom:1px solid #ddd}
.wrap{padding:16px}.ph{height:%(ph)spx;background:#c9b8a6;border-radius:6px;margin-bottom:12px}
h3{font-size:15px;margin:8px 0}table{width:100%%;border-collapse:collapse;font-size:%(fs)spx}
th,td{border:1px solid %(line)s;padding:7px 3px;text-align:center}th{background:%(th)s;font-weight:500}
.note{font-size:11px;color:#888;margin-top:10px;line-height:1.5}.tabs span{display:inline-block;padding:4px 10px;border:1px solid #ccc;border-radius:12px;font-size:12px;margin-right:4px}
.tabs .on{background:#111;color:#fff}"""

def page(title, table, note="", photo=0, style=None):
    s = {"bg": "#fff", "fg": "#111", "ph": photo, "fs": 13, "line": "#ddd", "th": "#f5f5f5"}
    s.update(style or {})
    ph = f'<div class="ph"></div>' if photo else ""
    return f"<html><head><meta charset='utf-8'><style>{CSS % s}</style></head><body><div class='bar'>{title}</div><div class='wrap'>{ph}{table}<div class='note'>{note}</div></div></body></html>"

def rows_table(cols, sizes, values, head="사이즈"):
    """sizes as rows"""
    h = "".join(f"<th>{c}</th>" for c in cols)
    body = "".join("<tr><td>%s</td>%s</tr>" % (s, "".join(f"<td>{v}</td>" for v in vals)) for s, vals in zip(sizes, values))
    return f"<table><tr><th>{head}</th>{h}</tr>{body}</table>"

def cols_table(cols, sizes, values, head="cm"):
    """sizes as columns (transposed)"""
    h = "".join(f"<th>{s}</th>" for s in sizes)
    body = "".join("<tr><td>%s</td>%s</tr>" % (c, "".join(f"<td>{values[i][j]}</td>" for i in range(len(sizes)))) for j, c in enumerate(cols))
    return f"<table><tr><th>{head}</th>{h}</tr>{body}</table>"

cases = []
def case(name, html, unit, basis, keys, sizes, values, owned=None):
    """keys: Measurement per column; basis: HALF/FULL for width columns; values as printed"""
    rows = []
    for s, vals in zip(sizes, values):
        m = {}
        for k, v in zip(keys, vals):
            if k is None:
                continue
            x = float(v) * (2.54 if unit == "INCH" else 1)
            if k in WIDTHS and basis == "FULL":
                x = x / 2
            m[k] = round(x, 1)
        rows.append({"label": s, "measurements": m})
    cases.append({"id": name, "unit": unit, "width_basis": basis, "rows": rows, "owned": owned})
    (OUT / f"{name}.html").write_text(html, encoding="utf-8")

# 01 Musinsa-like tee
c = ["총장", "어깨너비", "가슴단면", "소매길이"]; s = ["S", "M", "L", "XL"]
v = [[68, 46, 52, 21], [70, 48, 54.5, 22], [72, 50, 57, 23], [74, 52, 59.5, 24]]
case("01", page("실측 사이즈", "<h3>상의 실측 (cm)</h3>" + rows_table(c, s, v), "단면 기준, 측정 방법에 따라 1~3cm 오차가 있을 수 있습니다.", 120), "CM", "HALF", ["LENGTH", "SHOULDER", "CHEST", "SLEEVE"], s, v)
# 02 Zara-like coat, chest circumference
c = ["가슴둘레", "총장", "소매길이"]; s = ["XS", "S", "M", "L", "XL"]
v = [[104, 108, 62], [108, 110, 63], [112, 112, 64], [118, 114, 65], [124, 116, 66]]
case("02", page("사이즈 가이드", "<div class='tabs'><span class='on'>제품 치수</span><span>신체 치수</span></div><h3>코트 · cm</h3>" + rows_table(c, s, v), "치수는 제품을 평평하게 놓고 잰 값이 아닌 둘레 값입니다."), "CM", "FULL", ["CHEST", "LENGTH", "SLEEVE"], s, v)
# 03 Uniqlo-like pants in inches, full waist/hip
c = ["Waist", "Hip", "Rise", "Inseam"]; s = ["S", "M", "L", "XL"]
v = [[28.5, 38, 11, 30], [30.5, 40, 11.5, 30], [32.5, 42, 12, 30], [35, 44.5, 12.5, 30]]
case("03", page("Size chart", "<h3>Product measurements (inches)</h3>" + rows_table(c, s, v, "Size"), "Waist and hip are measured around (circumference)."), "INCH", "FULL", ["WAIST", "HIP", "RISE", "INSEAM"], s, v)
# 04 numeric Korean sizes, transposed
c = ["총기장", "어깨", "가슴(단면)", "소매"]; s = ["90", "95", "100", "105"]
v = [[66, 52, 60, 55], [68, 54, 62.5, 56], [70, 56, 65, 57], [72, 58, 67.5, 58]]
case("04", page("후드 집업", "<h3>사이즈 정보</h3>" + cols_table(c, s, v), "모델 키 181cm, 100 사이즈 착용", 150), "CM", "HALF", ["LENGTH", "SHOULDER", "CHEST", "SLEEVE"], s, v)
# 05 jeans
c = ["허리단면", "허벅지단면", "밑위", "밑단단면", "총장"]; s = ["28", "29", "30", "31", "32"]
v = [[37, 31, 28, 21, 102], [38, 32, 28.5, 21.5, 102], [39.5, 33, 29, 22, 103], [40.5, 34, 29.5, 22.5, 103], [42, 35, 30, 23, 104]]
case("05", page("데님 팬츠 실측", rows_table(c, s, v), "평평한 곳에 펼쳐 단면으로 측정했습니다.", style={"fs": 12}), "CM", "HALF", ["WAIST", "THIGH", "RISE", "HEM", "LENGTH"], s, v)
# 06 FREE size with photo and long notes
c = ["어깨", "가슴", "소매", "총장"]; s = ["FREE"]
v = [[58, 64, 52, 118]]
case("06", page("상품 상세", "<h3>SIZE (cm)</h3>" + rows_table(c, s, v), "가슴은 단면 기준입니다. 오버핏 롱코트로 여유 있게 나왔어요. 원단 특성상 1~2cm 오차가 있을 수 있습니다. 세탁 시 드라이클리닝을 권장합니다.", 260), "CM", "HALF", ["SHOULDER", "CHEST", "SLEEVE", "LENGTH"], s, v)
# 07 shirt with decimals
c = ["총장", "어깨", "가슴단면", "소매", "밑단단면"]; s = ["S", "M", "L"]
v = [[72.5, 44.5, 53.5, 61.5, 52], [74.5, 46, 56, 62.5, 54.5], [76.5, 47.5, 58.5, 63.5, 57]]
case("07", page("셔츠 사이즈", rows_table(c, s, v), "단위 cm"), "CM", "HALF", ["LENGTH", "SHOULDER", "CHEST", "SLEEVE", "HEM"], s, v)
# 08 skirt, full circumference
c = ["허리둘레", "엉덩이둘레", "총장"]; s = ["S", "M"]
v = [[64, 92, 78], [68, 96, 79]]
case("08", page("스커트", "<h3>실측 (둘레, cm)</h3>" + rows_table(c, s, v), "허리와 엉덩이는 둘레로 표기했습니다.", 100), "CM", "FULL", ["WAIST", "HIP", "LENGTH"], s, v)
# 09 English labels, numeric sizes 1 2 3, half chest
c = ["Length", "Shoulder", "Chest (1/2)", "Sleeve"]; s = ["1", "2", "3"]
v = [[70, 47, 56, 62], [72, 49, 58.5, 63], [74, 51, 61, 64]]
case("09", page("SIZE", rows_table(c, s, v, "Size"), "All measurements in cm, laid flat."), "CM", "HALF", ["LENGTH", "SHOULDER", "CHEST", "SLEEVE"], s, v)
# 10 cm/inch toggle with cm selected
c = ["총장", "어깨", "가슴단면", "소매"]; s = ["M", "L", "XL"]
v = [[68, 50, 58, 60], [70, 52, 60.5, 61], [72, 54, 63, 62]]
case("10", page("니트", "<div class='tabs'><span class='on'>cm</span><span>inch</span></div>" + rows_table(c, s, v), "", 140), "CM", "HALF", ["LENGTH", "SHOULDER", "CHEST", "SLEEVE"], s, v)
# 11 low contrast, small font
c = ["총장", "어깨", "가슴", "소매"]; s = ["S", "M", "L"]
v = [[64, 41, 47, 58], [66, 42.5, 49.5, 59], [68, 44, 52, 60]]
case("11", page("가디건 사이즈", "<h3>단면 실측 cm</h3>" + rows_table(c, s, v), "", style={"fs": 11, "fg": "#777", "line": "#eee", "th": "#fafafa", "bg": "#fcfbf8"}), "CM", "HALF", ["LENGTH", "SHOULDER", "CHEST", "SLEEVE"], s, v)
# 12 distractor rows (recommended height/weight) to ignore
c = ["권장 키", "권장 체중", "총장", "어깨", "가슴단면"]; s = ["M", "L", "XL"]
v = [["165~172", "55~65", 70, 49, 57], ["172~178", "65~75", 72, 51, 59.5], ["178~185", "75~85", 74, 53, 62]]
case("12", page("블레이저", rows_table(c, s, v), "모델 178cm / 70kg, L 착용"), "CM", "HALF", [None, None, "LENGTH", "SHOULDER", "CHEST"], s, v)

for c in cases:
    html = OUT / f"{c['id']}.html"
    png = OUT / f"{c['id']}.png"
    subprocess.run([str(CHROME), "--headless", "--hide-scrollbars", "--force-device-scale-factor=2", "--window-size=390,760",
                    f"--screenshot={png}", html.as_uri()], check=True, capture_output=True)
(ROOT / "truth.json").write_text(json.dumps(cases, ensure_ascii=False, indent=1), encoding="utf-8")
print(len(cases), "cases")
