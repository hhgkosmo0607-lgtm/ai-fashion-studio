# 조사 원본: 날씨에 맞는 옷 (2026-11-29)

> 총괄이 맡긴 조사 에이전트의 보고 (영문 요약, 숫자·표는 그대로). 규칙 정리본은 [../../STYLE-RULES.md](../../STYLE-RULES.md).

## Summary
- 기상청은 "기온별 옷차림" 표를 내지 않는다. 널리 도는 8단계 표는 원저자를 찾을 수 없는 민간 표준이다 (Daum 카페 2024-04-01, 2025-10 기사들이 같은 구간을 되풀이). 일본 Weathernews (2025-11)와 거의 같은 경계라 합의는 중~상.
- 옷별 clo 값(ASHRAE 표)은 믿을 만하지만, 실외 통근자의 "기온별 목표 clo" 곡선은 권위 있는 것이 없다. 아래 곡선은 에이전트가 한국 표와 ASHRAE 값으로 맞춘 조정값이다 (UTCI 기준점 20 °C에서 0.72 clo만 확인).
- Open-Meteo `apparent_temperature`는 기상청 체감온도와 다르다. Open-Meteo: AT = T + 0.348·e − 0.70·v₂ + 0.70·Q/(v₂+10) − 4.25 (v₂ = 0.75·10 m 풍속 m/s, e 수증기압 hPa, Q = max(0, 0.1·(SW−550))). 기상청 겨울은 JAG/TI 바람 체감, 여름은 습구 기반. 몇 °C 차이가 날 수 있어 규칙 묶음마다 하나만 쓴다.

Inputs: Tmin, Tmax, ATmin, ATmax, PoP_max, precip_sum, hourly mm/h, wind_max, gust_max, snowfall_sum. Swing = Tmax − Tmin. T_design = 외출 시간대(07–09, 18–20) 최저 체감온도, 없으면 ATmin.

## Rules
- WX-01 체감온도 사용 (Open-Meteo AT; 없고 T ≤ 10, V ≥ 1.3 m/s면 기상청 JAG/TI 13.12 + 0.6215T − 11.37V^0.16 + 0.3965V^0.16·T, V km/h; 그다음 기온). High. https://github.com/open-meteo/open-meteo , https://open-meteo.com/en/docs , https://data.kma.go.kr/climate/windChill/selectWindChillChart.do?pgmNo=111
- WX-02 전체 옷은 T_design에 맞추고, 벗을 수 있는 겹은 ATmax로 판단 (WX-14). Medium-high. 매일신문 2026-10-01 https://www.imaeil.com/page/view/2026100117530392549 ; tenki.jp https://tenki.jp/indexes/dress/1/3/1800/1693/
- WX-03 targetClo(T): T ≥ 28 → 0.30; 20–28 → 0.30 + 0.044·(28 − T); −15–20 → 0.65 + 0.055·(20 − T); clamp 0.25–2.6. Penalty w·max(0, |clo − target| − 0.10)/0.15, w = 3; 얇게 입음 ×1.3 (T < 12), 두껍게 입음 ×1.3 (T > 24). Medium (calibrated). UTCI anchor https://www.jniosh.johas.go.jp/en/indu_hel/doc/IH_51_1_16.pdf ; https://en.wikipedia.org/wiki/Clothing_insulation
- WX-04 clo = Σ garment clo (ASHRAE 55 summation) + 0.04 (속옷·양말). 선택: Icl = 0.835·Σ + 0.161 (미확인). 걷기 보정 ×(0.6 + 0.4/M). High (sum). https://www.ashrae.org/File%20Library/Technical%20Resources/Standards%20and%20Guidelines/Standards%20Addenda/55_2010_h_Final.pdf
- WX-05 T_design ≤ 11 → 겉옷 필수 (HARD). High. Daum 표 https://m.cafe.daum.net/dlaehddns.com/b5cr/624 ; Weathernews https://weathernews.jp/news/202511/300056/
- WX-06 12–16 → 겉옷 또는 앞이 열리는 중간 겹(가디건), w = 2. High. 코메디 https://kormedi.com/2758038/
- WX-07 ≤ 4 → THICK 겉옷 필수, 5–8 → MEDIUM 이상 (HARD). High. 뉴스와 https://news-wa.com/article/life/health/2025/10/20/20251020500019
- WX-08 T_design ≥ 17 또는 ATmax ≥ 22 → THICK 겉옷 거절; 12–16 soft w = 2. Medium.
- WX-09 반바지·미니(스타킹 없이): Tmax < 20 거절; 20–22 w = 1.5; 23+ 허용. 스타킹 있는 치마는 9 °C까지. Medium.
- WX-10 반팔·민소매가 맨 바깥: T_design ≤ 16 거절; 17–22 w = 1. High.
- WX-11 린넨·시어서커·메시·시폰: Tmax < 15 거절; 15–21 w = 1.5; ≥ 26 보너스 1. Medium.
- WX-12 THICK 또는 기모·플리스·다운: ATmax ≥ 25 거절; THICK 중간 겹 Tmax ≥ 20 w = 1.5. High.
- WX-13 ATmax ≥ 28: 목표 ≤ 0.35, 린넨·면 +1, 루즈 +0.5, 상의 3겹 이상 −0.5, 햇볕(SW > 500 W/m²)에 어두운 색 −0.5 (색은 contested). FASHIONSNAP https://www.fashionsnap.com/dictionary/28-degrees-outfit-guide-clo-value/ ; https://www.frontiersin.org/articles/10.3389/fenvs.2022.992503/full
- WX-14 일교차 ≥ 10: 벗을 수 있는 겹 R 필수 — 전체가 targetClo(T_design) ±0.15, R을 벗으면 ≤ targetClo(ATmax) + 0.20. 옷장에 대안이 있으면 HARD, 없으면 w = 2.5. High (겹쳐 입기), medium (10 °C는 기상청 관행). 쿠키뉴스 https://www.kukinews.com/article/view/kuk201910090062
- WX-15 일교차 7–9: 벗을 겹 보너스 1. Low.
- WX-16 T_design 5–16, 일교차 ≥ 8: 같은 clo면 얇은 3겹이 두꺼운 1벌보다 +1. Medium-high. REI https://www.rei.com/learn/expert-advice/layering-basics.html
- WX-17 비 등급: LIKELY = PoP ≥ 60 또는 외출 시간 ≥ 1 mm; POSSIBLE = 30–59; HEAVY = ≥ 15 mm/h 또는 ≥ 30 mm/일. 기상청 강도: 약한 비 1–3, 비 3–15, 강한 비 15–30, 매우 강한 비 ≥ 30 mm/h; 강수확률은 0.1 mm 이상. 강도는 공식, PoP 경계는 관행. https://www.weather.go.kr/w/forecast/guide/fct-term-exp.do
- WX-18 스웨이드·누벅 신발: LIKELY 거절, POSSIBLE w = 2; 캔버스·메시 LIKELY w = 2, HEAVY w = 3; 밝은 천 신발 w = 1. High (스웨이드). Permanent Style https://www.permanentstyle.com/2020/04/shoes-in-wet-weather-the-best-ways-to-prevent-rain-damage.html ; 위키트리 https://www.wikitree.co.kr/articles/1144449
- WX-19 LIKELY: 와이드·플레어·맥시·바닥 길이 −1.5; 크롭·앵클·테이퍼드·무릎 치마 +0.5. Medium-high. PureWow https://www.purewow.com/fashion/rainy-day-fashion-rules
- WX-20 LIKELY: 시폰·실크·린넨 −1, 두꺼운 면 100% −1, 스웨이드·가죽 겉옷 −1.5, 폴리·나일론·고어텍스·왁스 +1. Medium (면은 contested).
- WX-21 LIKELY: 흰색·밝은 회색 하의 −0.5. Medium-low.
- WX-22 LIKELY, T_design ≤ 22: 방수 겉옷 +1.5; T_design ≤ 12면 목표 clo +0.10 (추정). REI.
- WX-23 HEAVY: 레인부츠·방수화 +2, 가죽 구두·트인 신발 −2, 스웨이드 거절. Medium. 얼루어 코리아 https://www.allurekorea.com/?p=107567
- WX-24 바람 ≥ 5 m/s, T_design ≤ 15: 방풍 겉옷 +1; 니트 겉옷 −0.1 clo. Medium.
- WX-25 돌풍 ≥ 9 m/s: 흩날리는 시폰 치마·챙 넓은 모자 −0.5. Low.
- WX-26 ≤ 4: 목도리 +1; 바람 체감 ≤ −10: +2. High.
- WX-27 체감 ≤ −10 또는 Tmin ≤ −12 (한파주의보): THICK 겉옷 + 총 clo ≥ 2.0 (HARD), 부츠 +1, 목도리 +2. High. https://www.canada.ca/en/services/environment/weather/severeweather/wind-chill-index.html ; https://www.weather.go.kr/w/forecast/guide/standard.do
- WX-28 ATmax ≥ 33 (폭염주의보): THIN 외 겉옷 거절, 총 clo > 0.45 거절, 통기 소재 보너스 두 배. High. https://www.weather.go.kr/w/hazard/heatwave/safety-guide.do
- WX-29 ATmax ≥ 28: 냉방용 얇은 가디건·셔츠 +0.5. Low-medium. 경향신문 https://www.khan.co.kr/article/202607261045001/
- WX-30 샌들·오픈토: T_design ≤ 14 거절, 15–19 w = 1, 비(LIKELY)면 고무·방수 아니면 soft; 부츠 ATmax ≥ 25 −1. Medium.
- WX-31 눈 또는 T ≤ 1 °C 강수: 접지력 부츠 +2, 스웨이드 거절, 매끈한 가죽창 −1. Medium.
- WX-32 원피스 T_design ≤ 16: 타이츠·레깅스 필요 (≤ 11 HARD). Medium.
- WX-33 계절 태그 soft만: 평균기온 < 5 겨울, 5–20 봄(3–6월)/가을(8–11월), ≥ 20 여름 (기상청 9일 이동평균). 경계 ±2 °C면 이웃 계절 허용. 태그만으로 거절하지 않는다. https://www.newsis.com/view/NISX20190510_0000647204
- WX-34 개인 추위 민감도 −3/0/+3 °C를 T_design에. Medium.
- WX-35 모르는 속성은 거절하지 않는다 (재질 모르면 두께만으로 clo, 방수 모르면 NONE). Design rule.

## Table 1: clo per garment (ASHRAE 2005 via Wikipedia + Engineering Toolbox; est = estimate)

| Category | THIN | MEDIUM | THICK |
|---|---|---|---|
| TOP | sleeveless 0.12; short-sleeve knit 0.17; short-sleeve dress shirt 0.19 | long-sleeve dress shirt 0.25 | flannel shirt / sweatshirt 0.34 |
| TOP base | T-shirt 0.08 | thermal top 0.20 | — |
| MID_LAYER | thin sweater 0.20–0.25; thin vest 0.13 | thin turtleneck 0.26; fleece ≈0.30 est | thick sweater 0.35–0.36; thick turtleneck 0.37; thick vest 0.22 |
| OUTER | light jacket 0.25; jacket 0.35; thin suit jacket 0.36 | thick suit jacket 0.44–0.48; trench ≈0.45 est; coat 0.60 | parka 0.70; down 0.55 (modern puffer 0.8–1.0 est); heavy wool coat ≈0.75 est |
| BOTTOM | short shorts 0.06; walking shorts 0.08; thin skirt 0.14; thin trousers 0.15 | thick skirt 0.23; thick trousers/jeans 0.24 | sweatpants 0.28; 기모 trousers ≈0.32 est; long underwear +0.15 |
| DRESS | sleeveless thin 0.23; short-sleeve shirtdress 0.29 | sleeveless thick 0.27; long-sleeve thin 0.33 | long-sleeve thick 0.47 |
| SHOES (+socks) | sandals 0.02; shoes 0.02 + socks 0.02 | calf socks 0.03 | boots 0.05–0.10; knee socks 0.06 |
| SCARF | ≈0.02 est | ≈0.04 est | ≈0.06 est |
| Hosiery | pantyhose 0.02 | thick tights ≈0.05 est | leggings ≈0.08 est |

Material multipliers (low consensus): linen/mesh/seersucker 0.8; chiffon/silk 0.85; cotton/poly 1.0; denim 1.0; wool/cashmere 1.15; fleece/기모 1.2; down/padding 1.3. Wikipedia "commercial" per-garment values (fleece 1.11, light down 2.72) are not whole-body and must not be mixed in.

## Table 2: target clo vs T_design (walking city commuter, 10–30 min per leg)

| T_design | Target clo | Typical |
|---|---|---|
| ≥ 28 | ≤ 0.30 | sleeveless + shorts + sandals |
| 23–27 | 0.35–0.50 | short sleeves + thin trousers/shorts |
| 20–22 | 0.55–0.70 | long sleeves + trousers |
| 17–19 | 0.70–0.85 | thin knit/sweatshirt + jeans |
| 12–16 | 0.85–1.10 | shirt + jacket/cardigan + jeans |
| 9–11 | 1.10–1.30 | knit + trench/field jacket + jeans |
| 5–8 | 1.30–1.50 | thermal + knit + wool coat |
| 0–4 | 1.55–1.75 | thermal + knit + padding + scarf |
| −10 to −1 | 1.8–2.3 | + long underwear, thick down, boots |
| < −10 | ≥ 2.3 | WX-27 |

Cross-checks: UTCI 0.72 at 20 °C; Schiavon/ASHRAE 55 indoor 1.0 (≤ −5 °C) to 0.46 (≥ 26 °C) (https://pythermalcomfort.readthedocs.io/en/latest/_modules/pythermalcomfort/models/clo_tout.html); Chinese ICL 0.7–1.3 cool, 1.5–1.8 winter; FASHIONSNAP 1.11 at 20 °C (method unstated).

## Table 3: 기온별 옷차림 (folk table, author unknown; verified ≤ 4 to 27 from Daum 카페 2024-04-01, partial from 코메디 2025-10-21, 뉴스와 2025-10-20; 28+ row unverified)

| 구간 | 옷 |
|---|---|
| 28 °C 이상 | 민소매, 반팔, 반바지, 짧은 치마·원피스, 린넨 |
| 23–27 | 반팔, 얇은 셔츠, 반바지, 면바지 |
| 20–22 | 얇은 가디건, 긴팔, 면바지, 청바지 |
| 17–19 | 얇은 니트, 맨투맨, 가디건, 청바지 |
| 12–16 | 재킷, 가디건, 야상, 스타킹, 청바지, 면바지 |
| 9–11 | 재킷, 트렌치코트, 야상, 니트, 청바지, 스타킹 (기모 바지) |
| 5–8 | 코트, 가죽 재킷, 히트텍, 니트, 레깅스 |
| 4 이하 | 패딩, 두꺼운 코트, 목도리, 기모 |

표는 어떤 기온(현재/평균/최저)인지 말하지 않는다. 엔진은 T_design을 쓴다.

## Table 4: 계절 (기상청 기후학적 정의, 9일 이동평균)
< 5 °C 겨울 · 5–20 °C 봄(3–6월)/가을(8–11월), 간절기 옷은 10–20 · ≥ 20 °C 여름 (20–22면 봄·가을 태그도).

## Table 5: 비·바람
Rain possible PoP 30–59 (soft ½) · Rain likely PoP ≥ 60 or ≥ 1 mm (WX-18..22) · Heavy ≥ 15 mm/h or ≥ 30 mm/일 (WX-23) · Windy ≥ 5 m/s (WX-24) · Strong gust ≥ 9 m/s (WX-25).

## Conflicts
1 체감온도 공식 (하나만) · 2 한국 vs 일본 경계 (일본이 약 1 °C 따뜻) · 3 반바지 20 vs 23 °C · 4 비 오는 날 면 · 5 비 오는 날 린넨 · 6 다운 clo 0.55 (낮음) · 7 더위에 어두운 색 · 8 PoP 경계 · 9 20 °C 목표 (FASHIONSNAP 1.11, UTCI 0.72, 이 문서 0.65).

## Missing attributes
warmthClo/warmthScore, waterproof (NONE/WATER_RESISTANT/WATERPROOF), windproof, insulated/lined/기모/fillType, sleeveLength, legWidth + hemLength, openFront, shoe upperMaterial/openToe/soleGrip/waterproof, colorLightness, quickDry/breathable, materialClass, hosiery.

## Implement first
WX-01 → WX-02 → WX-04 + WX-03 → WX-05 → WX-07 → WX-08 → WX-09 → WX-12 → WX-14 → WX-18 (with WX-17); then WX-33.

## Not verified
ISO 9920/7730 tables (paywalled); UTCI clothing equation; original author of the Korean table; a blog claim that 기상청 체감온도 생활지수 ended 2026-05-11; whether the strong-wind advisory is still 14 m/s.
