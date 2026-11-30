# SR-3 — 코디 규칙 엔진: 금지 · 점수 · 고르기 · 설명 (작업자 단위)

근거: [STYLE-RULES.md](../STYLE-RULES.md) §1 (구조), §3 (규칙 표 H·C·S·F·T·W·P·N), [FORMULAS.md](../style-rules/FORMULAS.md) §3–4 (공식에서 고친 것과 N1–N11). 2026-11-30 사용자 "계속 쭉 하면서 완료되면 합치고".
입력은 SR-2의 `styling/domain/traits/GarmentTraits` (옷 한 벌의 값). 이 단위는 **순수 도메인 엔진과 시험까지**. 아침 코디에 연결하는 것은 SR-4.

## 정한 것 (총괄)

### 패키지와 모양
새 패키지 `styling/domain/engine/` (순수 Java, Spring·IO 없음). 공개하는 것:

```java
public final class StyleEngine {
    public StyleEngine(EngineTables tables)                 // 가중치·상한·문구 (표 파일에서, StyleTables가 읽어 넘김)
    public List<ScoredOutfit> best(Wardrobe wardrobe, Context context, int k)   // 서로 다른 상위 k개 (보통 3)
    public Optional<ScoredOutfit> score(List<Candidate> outfit, Context context) // 한 조합의 점수 (금지면 empty) — 시험·"이걸 사면"용
}
public record Candidate(UUID id, GarmentTraits traits, String nameKo, History history)
public record History(LocalDate lastWorn, int wearCount, int likes, int dislikes)   // 없으면 History.NONE
public record Wardrobe(List<Candidate> items, PairStats pairs, Set<Set<UUID>> vetoed)
public record PairStats(Map<Set<UUID>, int[]> likesDislikes)  // 옷 짝 → {좋아요, 별로}
public record Context(LocalDate day, long seed, Weather weather, Occasion occasion, List<PastOutfit> recent, double coldOffsetC)
public record Weather(double designTempC, double maxApparentC, double swingC, int rainChance, double rainMm)  // null이면 날씨 규칙을 건너뜀
public record PastOutfit(LocalDate day, Set<UUID> items)
public enum Occasion { DAILY, WEEKEND, DATE, TRAVEL, OFFICE_BC, OFFICE_BUSINESS, WEDDING_GUEST, FORMAL, FUNERAL, LOUNGE }
public record ScoredOutfit(List<Candidate> items, double score, Map<Dimension, Double> dimensions, List<RuleHit> hits, String reasonKo)
public enum Dimension { COLOR, SILHOUETTE, FORMALITY, TEXTILE, WEATHER, PREFERENCE }
public record RuleHit(String ruleId, Dimension dimension, double points, String noteKo)
```
- `Weather.of(DayWeather)` 같은 변환은 SR-4가 application에서 한다. 여기서는 `designTempC` = 체감 최저 + `coldOffsetC` (WX-34, 기본 0)
- 상황 격식 범위 (F2): DAILY 1.5–3.5, WEEKEND 1.5–3, DATE 2.5–3.5, TRAVEL 1.5–3, OFFICE_BC 3–4, OFFICE_BUSINESS 4–5, WEDDING_GUEST 3.5–4.5, FORMAL 4–5, FUNERAL 4–5, LOUNGE 1–2 (격식 원본 OCC-01, 표 파일로)

### 계산 순서 (STYLE-RULES §1)
1. **옷 하나씩 거르기**: 날씨 금지 (H3 두꺼운 것, H4, H5 스웨이드)에 걸리는 옷, 세탁 간격 (P3의 "점수 ×0.5"는 감점이지 거르기가 아님) — 거르기는 금지만
2. **조합 만들기**: (TOP + BOTTOM | DRESS) + SHOES [+ OUTER 0–1] [+ 두 번째 상의 = 중간 겹 0–1: 지금 슬롯에 MID_LAYER가 없으므로 **TOP 두 벌 중 하나가 니트·가디건·스웨트 (SR-2 clo 표의 MID 키워드)이면 그것을 중간 겹으로 본다**] [+ BAG·ACCESSORY·SCARF·EYEWEAR는 1차에 조합에 넣지 않는다 (점수 대상 아님), 단 SCARF는 W6 때문에 0–1]. 전부 나열하되 상의+하의 짝을 먼저 만들고, 짝 점수의 상한으로 가지치기 (GEN-06). 옷 60벌에서 1초 안
3. **금지 H1–H12** (STYLE-RULES §3 H, FORMULAS §3로 고친 H2·H4 포함). **값이 `Provenance.DEFAULT`이거나 모르는 값이면 금지하지 않는다** (READ 또는 INFERRED만)
4. **점수 6개**: 각 차원은 규칙 점수의 합 `p`를 `s = clamp(0.5 + p / (2·cap), 0, 1)`로 (cap은 표: 색 20, 실루엣 20, 격식 20, 소재·무늬 20, 날씨 20). 날씨는 W2 clo 차이를 큰 몫으로: `p_W2 = −3·max(0, |clo − target| − 0.10)/0.15` (추울 때 얇게 ×1.3, 더울 때 두껍게 ×1.3)을 cap 계산에 그대로 넣는다. 취향은 P1·P2의 (좋아요+1)/(좋아요+별로+2)를 옷·짝 평균해 바로 0–1
5. **S = Σ 가중치 × s** (색 0.30, 실루엣 0.20, 격식 0.15, 소재·무늬 0.10, 날씨 0.15, 취향 0.10 — 날씨가 없으면 나머지를 비율대로 나눠 1). **한 차원이라도 0.3 미만이면 버림**. 최근 입은 옷 (P3)과 같은 상의+하의 (P5), 오래 안 입은 옷 (P4)은 S에 곱하거나 더한다 (STYLE-RULES §3 P)
6. **고르기**: S ≥ θ (0.60) 중 MMR (λ 0.7, 유사도 = 공유 옷 가중 상의 0.4 · 하의 0.3 · 신발 0.15 · 겉옷 0.15). 같은 목록 안에서 상의·하의는 한 번씩, 신발·겉옷은 두 번까지 (GEN-08). 14일 안 같은 조합 금지 (H11; 좋은 조합 수가 적으면 `min(14, 좋은 수/2)`). 점수가 0.02 안으로 같으면 `hash(seed, 조합 id들)` 순서. θ를 넘는 것이 k개보다 적으면 있는 만큼만 (0개면 빈 목록 — 호출한 쪽이 "오늘은 만들 수 없어요")
7. **설명**: 점수에 가장 크게 기여한 + 규칙 2개의 `noteKo`를 " · "로 이어 `reasonKo` (예: "톤온톤 · 위아래 명도 차"). 문구는 표 파일

### 규칙
- **STYLE-RULES §3의 H1–H12, C1–C12, S1–S11, F1–F5, T1–T8, W1–W7, P1–P6, 그리고 N1–N11 전부.** 점수는 표에 적힌 시작값 그대로
- 표에 없는 계산 세부 (예: "큰 옷" 판정, 색 면적)는 색 원본 P3 (면적 = 종류 × 역할), 실루엣 원본 SIL-04 (위 볼륨 = 가장 바깥 보이는 겹)를 따른다
- 1차에 넣지 않는 것 (STYLE-RULES §4)은 넣지 않는다
- **숫자는 표 파일로**: 새 `backend/src/main/resources/style/engine-weights.csv` (열 `key,value`: 가중치 6, cap 5, θ, 바닥 0.3, λ, 동점 폭, H11 일수 …), `engine-rules.csv` (열 `ruleId,dimension,points,noteKo`: 규칙마다 점수와 한국어 설명 한 줄), `occasions.csv` (열 `occasion,min,max`). `StyleTables`가 함께 읽어 `EngineTables`를 만든다. 코드에 점수 숫자를 직접 쓰지 않는다 (규칙 안의 경계값 — 예 ΔE 3–10 — 은 `engine-weights.csv`에 `C6.deMin` 같은 키로)

## 범위 (이 파일들만)

- 새 `backend/src/main/java/com/aifashion/styling/domain/engine/**`
- `backend/src/main/java/com/aifashion/styling/application/StyleTables.java` (엔진 표 읽기 추가)
- 새 `backend/src/main/resources/style/{engine-weights,engine-rules,occasions}.csv`
- 새 테스트 `backend/src/test/java/com/aifashion/styling/domain/engine/**`
- (선택) `WeatherPlaces.Place`를 `styling/domain/WeatherPlace`로 옮기기 — 아키텍처 검토 D2 (총괄 결정: SR-3에서). 옮기면 쓰는 곳 (`ClosetWeather`, `JdbcWeatherPlaces`, `OpenMeteoPlaceSearch`, `ClosetController`, 테스트)만 import를 고친다. HTTP 응답 모양은 그대로

## 시험 (실제 외부 호출 없음)

- **규칙마다 교과서 사례 2개 이상** (`RulesTest` 또는 차원별 파일): 걸려야 하는 조합과 안 걸려야 하는 조합. 예: H2 4 °C 겉옷 없음 → 금지 / 10 °C 플리스 THICK → 허용; C2 베이지 톤온톤 + 명도 차 → 가산; C6 네이비 + 블랙 같은 소재 → 감점, 니트 + 울 코트 → 감점 없음; S1 오버 니트 + 슬림 바지 → 가산; F1 하이로우 (슈트 + 깨끗한 흰 스니커즈) → 예외; T7 청청 1단계 차이 → 감점; W5 비 70% 캔버스 스니커즈 → 감점; N6 네이비 + 카멜 → 가산
- **모르는 값으로 금지하지 않음**: 모양 값이 다 DEFAULT인 옷장으로도 코디가 나온다
- **공식 시험** (`FormulaEngineTest`): `docs/style-rules/formulas/formulas.jsonl` (상대 경로, 없으면 건너뜀)에서 consensus HIGH이고 (상의+하의 또는 원피스) + 신발이 다 있는 공식을 골라, 옷 목록을 `GarmentAttributes`로 바꿔 (type → subtype, color 이름 → hex는 `ColorNames`의 xkcd 표에서 그 이름으로 찾고 없으면 그 공식은 건너뜀, fit·lengthLevel·legShape·warmth는 공식 값) 공식 기온 범위 가운데 날씨로 `score`. **금지에 안 걸리는 비율 ≥ 90%, S ≥ θ 비율 ≥ 70%**. 실패 메시지에 못 넘은 공식 id와 걸린 규칙. 비율 숫자는 테스트 출력에 남긴다
- **같은 입력, 같은 답**: 같은 seed로 두 번 → 같은 목록. 다른 날 → 순서가 달라질 수 있음
- **다양성**: 결과 3개의 상의·하의가 서로 다름 (옷이 충분할 때)
- **최근 기록**: 어제 입은 조합은 오늘 결과에 없음
- **속도**: 상의 20 · 하의 12 · 신발 8 · 겉옷 8 · 원피스 4 (가짜 옷장) → `best(…, 3)` 1초 안
- **설명**: 모든 결과에 `reasonKo`가 비어 있지 않음
- 기존 `ArchitectureTests`, `ModularityTests`, `*traits*`, `*Closet*`

CHECK: cd backend && ./gradlew test --tests '*engine*' --tests '*traits*' --tests '*StyleTables*' --tests '*Closet*' --tests '*Weather*' --tests '*ArchitectureTests' --tests '*ModularityTests'

## 하지 않는 것

- 아침 코디·API·앱 연결 (SR-4), "이걸 사면" (SR-6), DB 변경
- 기존 AI 코디 경로 (`ClosetJobs`, `CodexClosetSuggester`) 변경
- 학습 (자동 가중치 조정) — 가중치는 사람이 표에서 바꾼다
- 표에 없는 새 점수를 지어내지 않는다. 계산 세부를 정해야 했던 곳은 요약에 목록으로

## 총괄 보정 (2026-11-30, 첫 실행 결과를 보고)

첫 실행: 공식 90개 중 금지 안 걸림 94% (합격), S ≥ 0.60은 18% (불합격). 원인은 기준선과 규칙 두 곳이다. 지금 작업 폴더의 코드를 이어서 고친다.

1. **θ = 0.50** (가중치 표 `engine-weights.csv`). 점수 변환상 아무 규칙도 안 걸린 코디가 0.5이므로, "감점 없는 코디는 합격"이 되게 한다. 바닥 0.3, cap 20, 변환식은 그대로
2. **F1 격식 차이 점수 완화** (공식이 근거: 흰 티 + 테일러드 바지 + 스니커즈, 스웨트셔츠 + 테일러드 팬츠가 HIGH 공식): 차이 ≤ 1.5 → 0, 2 → −4, 2.5 → −8, ≥ 3 → H9 금지 (예외 H9a 그대로). `engine-rules.csv`의 F1 행을 이 값으로
3. **기모·플리스 안감은 격식을 낮추지 않는다**: 하의·상의의 "brushed-lined", "fleece-lined", "기모" (안감)는 보온만 올리고 격식 보정 (T2의 fleece −1)은 플리스 **원단 겉옷·상의**에만. 표 `formality-modifiers.csv`에 안감 낱말을 0으로 두거나 범위를 좁혀서
4. **S4 3분할의 나뉘는 곳**: 앞이 열리는 겹 (재킷형 겉옷 — 블레이저·수트 재킷 — 과 가디건, `openFront` true 또는 세부 종류로 판단)은 나뉘는 곳을 정하지 않는다. 그 안의 상의가 넣어 입었으면 허리 (기장 2–2.5), 아니면 그 상의 밑단. 넣어 입었는지 모르면 (DEFAULT) S4는 0점. 닫힌 코트·패딩만 겉옷 밑단을 쓴다
5. 위를 고친 뒤 공식 시험 목표 (금지 안 걸림 ≥ 90%, S ≥ θ ≥ 70%)는 그대로. 못 넘으면 **더 고치지 말고** 점수 분포 (0.45/0.50/0.55/0.60 이상 비율)와 가장 자주 걸린 감점 규칙 상위 5개를 요약에 남기고 멈춘다
6. 시험 `outfitsEvenWhenNoShapeIsKnown`은 θ 0.50에서 다시 확인
