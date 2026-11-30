# SR-2 — 글→값 표: 옷 하나를 규칙 엔진이 계산할 값으로 (작업자 단위)

근거: [STYLE-RULES.md](../STYLE-RULES.md) §2.2 (2026-11-29 사용자 결정, 2026-11-30 "받아서 진행"). 이 단위는 **옷 한 벌**을 숫자로 바꾸는 순수 함수와 표까지다. 코디 점수·금지 규칙은 SR-3.
읽을 것: STYLE-RULES §2·§3, [격식·소재·패턴 원본](../style-rules/research/formality-texture-pattern.md) T1–T5, [색 원본](../style-rules/research/color.md) P1–P4, [날씨 원본](../style-rules/research/weather.md) Table 1, [THIRD-PARTY-NOTICES.md](../../THIRD-PARTY-NOTICES.md).

## 정한 것 (총괄)

- 새 패키지 `styling/domain/traits/` (순수 Java, ArchitectureTests의 domain 규칙을 그대로 받는다). 표 파일을 읽는 일만 `styling/application/StyleTables.java` (Spring `@Component`, 클래스패스 읽기)가 하고, 읽은 값을 domain 객체로 넘긴다. domain은 파일·리소스를 직접 읽지 않는다
- **숫자는 표 파일에 모은다** (STYLE-RULES §0 "한곳에 모으고 조정"): `backend/src/main/resources/style/*.csv`. 코드에는 표를 읽고 고르는 법만
- 키워드 매칭: 소문자, 부분 문자열, **긴 키워드 먼저**. 영어와 한국어 키워드를 같은 표에 (분석 v2는 세부 종류·소재를 영어로 쓰지만, 사용자가 앱에서 한국어로 고칠 수 있다)
- 모양 값 (`GarmentShape`)이 있으면 그것을 쓰고, 없는 필드만 글 (`fit`, `length`, `subtype`, `material`)에서 추측한다. 추측한 값과 읽은 값을 구분해 둔다 (`Provenance.READ | INFERRED | DEFAULT`) — SR-3이 "모르는 값으로 금지하지 않는다"를 지키려면 필요

## 만들 것

### 1. 색 (`styling/domain/traits/color/`)
- `Lab` record (`l`, `a`, `b`) + `Lab.fromHex("#RRGGBB")` (sRGB D65 → XYZ → CIELAB). 참고 원본: `experiments/style-rules/vendor/rgb-xyz-lab.java` (퍼블릭 도메인). `lch()` → `Lch(l, c, hDegrees)`
- `Ciede2000.deltaE(Lab, Lab)`: 참고 원본 `experiments/style-rules/vendor/ciede-2000.java`를 이식. **Sharma 시험 데이터와 맞추려면 원본 주석의 Sharma 쪽 줄을 쓴다** (`h_m += h_m < Math.PI ? Math.PI : -Math.PI;`). 클래스 머리 주석에 출처와 "public domain" 표시
- `RybHue.fromHsvHue(double)`: 0–60 → 0–120, 60–120 → 120–180, 120–240 → 180–240, 240–360 → 240–360 (구간 선형)
- `ColorTraits` record: hex, 역할 (PRIMARY/SECONDARY/ACCENT), `Lab`, `Lch`, RYB 색상, `ColorClass` (ACHROMATIC · FASHION_NEUTRAL · CHROMATIC), 중립 계열 `Neutral` (BLACK, WHITE, GREY, NAVY, DENIM, CAMEL, BEIGE, BROWN, OLIVE, KHAKI 또는 null), 채도 단계 (MUTED C* < 30, VIVID C* > 50), 온도 (WARM RYB 0–150°, COOL 그 밖, 무채색은 C* < 5면 null)
  - 분류 기준은 색 원본 P2 그대로 (ACHROMATIC C* < 10 또는 이름이 black·white·grey·charcoal·ivory·cream·검정·흰·회색·차콜·아이보리·크림; NAVY L* < 35 · h 250–300 · C* < 45; DENIM = 재질에 denim/데님 + 파랑; CAMEL·BEIGE·KHAKI h 50–95 · C* 10–40 · L* 40–85 (이름으로 셋을 가름, 이름이 없으면 BEIGE); BROWN h 30–80 · L* < 45 · C* < 40; OLIVE h 95–120 · C* < 35 · L* < 55). 경계값은 `style/color-classes.csv`에
- `ColorNames.nearest(Lab)`: `style/xkcd-color-names.txt` (CC0, 954개) 중 ΔE00가 가장 작은 영어 이름. 표는 `StyleTables`가 읽어 넘긴다

### 2. 보온 (`styling/domain/traits/Warmth...`)
- `style/clo-garments.csv` (이미 있음, ASHRAE 55 via pythermalcomfort, MIT)를 바탕으로 **종류 × 두께 → clo** 표 `style/clo-by-kind.csv`를 만든다: 열 `slot,keyword,thin,medium,thick`. 예: TOP tee 0.08/0.17/0.25, TOP shirt 0.19/0.25/0.36, TOP sweatshirt·hoodie –/0.34/0.40, MID cardigan·sweater 0.20/0.28/0.36, OUTER jacket 0.25/0.36/0.48, OUTER coat –/0.60/0.75, OUTER puffer·padding –/0.70/0.90, BOTTOM trousers·jeans 0.15/0.24/0.32, BOTTOM shorts 0.06/0.08/–, BOTTOM skirt 0.14/0.23/–, DRESS 0.23/0.33/0.47, SHOES sandal 0.02 · shoe 0.04 (양말 포함) · boot 0.10. 값의 출처를 열 `source`에 (`ASHRAE` 또는 `est` — STYLE-RULES 날씨 원본 Table 1의 추정값)
- 소재 배수 (날씨 원본 Table 1 아래): linen·seersucker·mesh 0.8, chiffon·silk 0.85, cotton·poly·denim 1.0, wool·cashmere 1.15, fleece·기모 1.2, down·padding 1.3 → `style/materials.csv`의 열 하나
- `clo = 표[종류][두께] × 소재 배수`. 두께는 `shape.warmth` → 없으면 기존 `Thickness.of(...)` 결과 → 없으면 MEDIUM (DEFAULT)
- `Targets.targetClo(double designTempC)`: STYLE-RULES W2 곡선 (28 이상 0.30, 20–28 0.30 + 0.044·(28 − T), 그 아래 0.65 + 0.055·(20 − T), 0.25–2.6로 자름)
- `Targets.indoorClo(double tempC)`: pythermalcomfort `clo_tout` (Schiavon 2013, ASHRAE 55 Fig. 5-1): t < −5 → 1.0; t < 5 → 0.818 − 0.0364·t; t < 26 → 10^(−0.1635 − 0.0066·t); 그 밖 0.46; 소수 둘째 자리 반올림. **시험 기대값만**으로 쓴다 (실외 목표가 실내보다 낮으면 안 된다는 교차 검사)

### 3. 격식·소재·무늬·스타일 (`style/*.csv` + `styling/domain/traits/`)
- `style/formality.csv`: 열 `slot,keyword,formality,evening`. 격식 원본 **T1 표 전부** (한국어·영어 키워드 모두). 모르면 슬롯 기본값 (TOP 2, BOTTOM 2.5, SHOES 2.5, OUTER 2.5, DRESS 3, BAG 2.5, ACCESSORY 2.5)
- `style/formality-modifiers.csv`: 열 `field,keyword,delta` (field = material·pattern·details·color·denim). 원본 **T2 전부**. 결과는 1–5로 자름, 0.25 단위 반올림
- `style/materials.csv`: 열 `keyword,weight,texture,sheen,season,cloFactor,technical`. 원본 **T3 전부** (texture: SMOOTH·BRUSHED·ROUGH·NAPPED·RIBBED·FUZZY·QUILTED·PILE·TWILL·TEXTURED, season: ALL·SS·SS_ONLY·AW·AW_ONLY·W_ONLY·EVENING). 여러 키워드가 맞으면 가장 긴 것 하나 (혼방 "linen blend", "린넨혼방"은 키워드로 따로 두고 season ALL)
- `style/patterns.csv`: 열 `keyword,type,scale,loudness,direction`. 원본 **T4 전부**. 무늬 글이 비었거나 solid·plain·무지면 SOLID. `shape.patternScale`이 있으면 크기는 그것
- `style/style-families.csv`: 열 `keyword,family`. 원본 **T5 전부**. 옷의 스타일 키워드 (가중 1.0)와 세부 종류 (0.6)에서 계열 점수 맵
- 데님 워시 (T6): `style/formality-modifiers.csv`의 denim 행으로 (raw·dark·indigo·생지·진청 = 5 … bleach·아이스 = 1, black·grey = BLACK 트랙)
- `GarmentTraits` record (한 벌의 모든 값): 슬롯, 격식 (double), `evening`, 핏·기장·바지/치마 모양·라이즈·목선·앞트임·방수·신발 부피 (각 값 + Provenance), 두께, clo, 소재 (무게 1–5, 질감, 광택 0–3, 계절, technical), 무늬 (종류, 크기, 소란함 0–3, 방향), 스타일 계열 맵, 색 목록 (`ColorTraits`), `tuckable`, `distressed`, `bigLogo`
- `GarmentTraits.of(GarmentCategory, GarmentAttributes, TraitTables)` — `TraitTables`는 위 표들을 담는 domain record (StyleTables가 만든다)
- 글에서 모양 추측 (모양 값이 null일 때만): fit 글 → Fit (`slim/skinny/fitted/슬림` → SLIM, `regular/standard/레귤러` → REGULAR, `relaxed/loose/boxy/semi/루즈/세미` → RELAXED, `oversized/over/big/오버/빅` → OVERSIZED), length 글 → 기장 단계 (STYLE-RULES §2.3과 실루엣 원본 §0 A의 글 기본값: cropped/크롭 2, waist 2, hip 4, long 5, tunic 6, mini 7, knee/무릎 8, midi/미디 10, ankle/9부/앵클 11, full/maxi 11.5→11, floor/바닥 12), 세부 종류 → 바지 모양 (skinny·slim·tapered·straight/일자·bootcut·flare·wide/와이드·baggy·cargo(→ WIDE)), 치마 모양 (pencil·a-line·pleated/플리츠·flare·tiered), tuckable (shirt·blouse·tee·fine knit 예, hoodie·sweatshirt·tunic·peplum·overshirt 아니오). 표 `style/shape-words.csv` (열 `field,keyword,value`)

### 4. 앱 쪽 계산이 필요하면 하지 않는다 (서버만)

## 범위 (이 파일들만)

- 새 `backend/src/main/java/com/aifashion/styling/domain/traits/**`
- 새 `backend/src/main/java/com/aifashion/styling/application/StyleTables.java`
- 새 `backend/src/main/resources/style/{color-classes,clo-by-kind,formality,formality-modifiers,materials,patterns,style-families,shape-words}.csv`
- 기존 `backend/src/main/resources/style/{clo-garments.csv,xkcd-color-names.txt}` 는 고치지 않는다 (원본 표)
- 새 테스트 `backend/src/test/java/com/aifashion/styling/domain/traits/**`, `backend/src/test/java/com/aifashion/styling/application/StyleTablesTest.java`
- `backend/src/test/resources/style/ciede2000-sharma.tsv` 는 이미 있음 (고치지 않음)

## 시험 (실제 외부 호출 없음)

- `Ciede2000Test`: Sharma 34쌍 모두 |계산 − 기대| < 1e-4
- `LabTest`: #FFFFFF → L 100 (±0.01), a·b 0 (±0.01); #000000 → 0; #FF0000 → L 53.24 a 80.09 b 67.20 (±0.05); #808080 → L 53.59 (±0.05)
- `ColorTraitsTest`: 네이비 #1F2A44 → FASHION_NEUTRAL·NAVY, 카멜 #C19A6B (이름 camel) → CAMEL, 검정 → ACHROMATIC, #E53935 → CHROMATIC·VIVID·WARM, 회청색 → COOL
- `ColorNamesTest`: #FFFFFF → "white", #000000 → "black", #15B01A → "green" (xkcd 표의 정확한 값)
- `TargetsTest`: targetClo(28) 0.30, (20) 0.65, (0) 1.75, (−40) 2.6; indoorClo(27) 0.46, (25) 0.47 (pythermalcomfort `tests/test_clo_tout.py`와 같은 값), 그리고 −5..30 °C 모든 정수에서 targetClo ≥ indoorClo
- `CloTest`: `clo-garments.csv`의 ENSEMBLE 행 "Trousers, long-sleeve shirt" (0.61), "Walking shorts, short-sleeve shirt" (0.36), "Jacket, Trousers, long-sleeve shirt" (0.96)을 우리 표 (종류 × 두께 MEDIUM, 신발·양말·속옷 0.04 포함)로 더해 ±0.12 안
- `FormalityTest`: hoodie 1.5, oxford button-down shirt 3, blazer 4, derby 4, running shoe 1, 후드티 1.5, 슬랙스 4, ripped jeans (details distressed) ≤ 1.5, 모르는 종류 → 슬롯 기본값
- `FormulaCoverageTest`: `docs/style-rules/formulas/formulas.jsonl` (테스트에서 상대 경로로 읽음, 없으면 건너뜀)의 consensus HIGH 공식에 나오는 옷 `type` 글 중 **85% 이상**이 formality.csv의 키워드에 걸려야 한다 (기본값으로 떨어지지 않음). 못 맞힌 종류 목록을 실패 메시지에
- `GarmentTraitsTest`: 모양 값이 있으면 그 값 (READ), 없으면 글에서 추측 (INFERRED), 둘 다 없으면 DEFAULT; 린넨 셔츠 → season SS_ONLY, 트위드 재킷 → AW_ONLY, 혼방 린넨 → ALL; 글렌 체크 → CHECK·MEDIUM
- `StyleTablesTest`: 모든 표가 읽히고 열 수가 맞다 (주석 줄 `#` 무시)
- 기존: `ArchitectureTests`, `ModularityTests`

CHECK: cd backend && ./gradlew test --tests '*traits*' --tests '*StyleTables*' --tests '*ArchitectureTests' --tests '*ModularityTests' --tests '*Closet*'

## 하지 않는 것

- 코디 점수, 금지 규칙, 조합 만들기 (SR-3). 기존 AI 코디 경로 변경
- API·DB·앱 변경
- 표에 없는 새 숫자를 지어내지 않는다: 원본에 없는 값이 필요하면 `est`로 표시하고 요약에 목록으로
