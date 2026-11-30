# SR-1 — 옷 모양 속성: 규칙 엔진이 읽을 값 (작업자 단위)

근거: [STYLE-RULES.md](../STYLE-RULES.md) §2.1 (2026-11-29 사용자 결정 "코디 추천을 패션 이론 규칙으로", 같은 날 "2단계 진행").
지금 옷 속성 `analysis/api/GarmentAttributes.java`는 핏·기장이 자유 글이라 규칙이 계산할 수 없다. 사진 분석 AI가 정해진 값으로 채우고, 사용자가 앱에서 고칠 수 있게 한다.
속성은 `garment_analyses.attributes` JSONB에 통째로 저장되므로 **마이그레이션 없음** (`JdbcAnalysisRepository`가 Jackson으로 읽고 쓴다).

## 정한 것 (총괄)

새 record `analysis/api/GarmentShape.java`. **모든 필드는 null 가능 = 모름**. 규칙 엔진은 모르는 값으로 거절하지 않는다 (STYLE-RULES §3 H 아래 문단). 열거형은 같은 파일 안 중첩 enum.

| 필드 | 타입 | 값 | 적용 종류 (그 밖에서는 null로 지움) |
|---|---|---|---|
| `fit` | `Fit` | SLIM, REGULAR, RELAXED, OVERSIZED | OUTER, TOP, DRESS |
| `lengthLevel` | `Integer` | 1–12 (아래 표), 범위 밖이면 null | OUTER, TOP, BOTTOM, DRESS |
| `legShape` | `LegShape` | SKINNY, SLIM, TAPERED, STRAIGHT, BOOTCUT, FLARE, WIDE, BAGGY | BOTTOM (바지·반바지) |
| `skirtShape` | `SkirtShape` | PENCIL, STRAIGHT, A_LINE, PLEATED, FLARE, TIERED | BOTTOM (치마), DRESS (치마 부분) |
| `rise` | `Rise` | LOW, MID, HIGH | BOTTOM |
| `warmth` | `Warmth` | THIN, MEDIUM, THICK | OUTER, TOP, BOTTOM, DRESS |
| `neckline` | `Neckline` | CREW, V, SCOOP, BOAT, SQUARE, COLLARED, MOCK, TURTLE, HENLEY, HOODED, OFF_SHOULDER, HALTER | TOP, DRESS |
| `openFront` | `Boolean` | 지퍼·단추로 앞이 끝까지 열리나 (벗기 쉬운 겹) | OUTER, TOP |
| `waterproof` | `Waterproof` | NONE, WATER_RESISTANT, WATERPROOF | OUTER, SHOES |
| `patternScale` | `PatternScale` | NONE (무지), MICRO, SMALL, MEDIUM, LARGE | BAG·SHOES 빼고 전부 |
| `shoeBulk` | `ShoeBulk` | SLEEK, MEDIUM, CHUNKY | SHOES |
| `distressed` | `Boolean` | 찢김·데미지 가공 | OUTER, TOP, BOTTOM, DRESS |
| `bigLogo` | `Boolean` | 멀리서 보이는 큰 로고·그래픽 | 전부 |

- 기장 단계 (몸 높이, 머리 위에서): 1 가슴 아래 · 2 허리 · 3 골반 위 · 4 엉덩이 · 5 엉덩이 아래 · 6 허벅지 중간 · 7 무릎 위 · 8 무릎 · 9 무릎 아래 · 10 종아리 · 11 발목 · 12 바닥. 상의·겉옷은 밑단 위치, 하의·원피스도 밑단 위치
- `GarmentShape.forCategory(GarmentCategory)`: 적용 종류가 아닌 필드를 null로 지운 사본을 돌려준다 (치마/바지는 둘 다 BOTTOM이므로 legShape와 skirtShape를 함께 두지 않는다: 둘 다 오면 skirtShape를 지운다 — 판단 근거 없이 하나를 고르는 것보다 바지가 훨씬 흔해서). `lengthLevel` 범위 검사도 여기서
- `GarmentShape.UNKNOWN` (전부 null) 상수
- `GarmentAttributes`에 마지막 구성 요소 `GarmentShape shape` 추가. 생성자에서 null이면 `UNKNOWN`, 아니면 `shape.forCategory(category)`. **기존 10개 인자 생성자를 그대로 남긴다** (shape = UNKNOWN). 그래서 기존 호출 (테스트 6곳, `CodexOutfitSuggester` 등)은 고치지 않는다
- 예전에 저장된 JSON (shape 없음)도 읽혀야 한다 → UNKNOWN

## 범위 (이 파일들만 만들거나 고친다)

백엔드
- 새 `backend/src/main/java/com/aifashion/analysis/api/GarmentShape.java`
- `backend/src/main/java/com/aifashion/analysis/api/GarmentAttributes.java` (위)
- 새 지시문 `backend/src/main/resources/prompts/garment-analysis-v2.txt`: v1 내용 + 모양 값 설명 (기장 단계 표, 각 값 뜻 한 줄, "보이지 않거나 확실하지 않으면 null"). v1 파일은 지우지 않는다 (기록)
- `backend/src/main/resources/prompts/garment-analysis.schema.json`: `attributes.shape` 객체 추가 (required에 넣고, 각 필드는 `"type": ["string","null"]` + enum (enum에 null 포함), `lengthLevel`은 `["integer","null"]`, Boolean은 `["boolean","null"]`. `additionalProperties: false` 유지 — Codex 출력 스키마는 모든 속성을 required로 요구한다)
- `backend/src/main/java/com/aifashion/analysis/adapter/out/ai/CodexGarmentAnalyzer.java`: `PROMPT_VERSION = "garment-analysis-v2"`, `shape` 읽기. 모르는 enum 문자열·타입이 틀린 값은 그 필드만 null (전체 분석을 실패시키지 않는다)
- 테스트:
  - 새 `backend/src/test/java/com/aifashion/analysis/api/GarmentShapeTest.java`: forCategory가 적용 밖 필드를 지움, 바지+치마 모양 동시 → 치마 지움, 기장 0·13 → null, null shape → UNKNOWN, 예전 JSON (shape 없음) Jackson 왕복 → UNKNOWN, 새 JSON 왕복 → 값 유지
  - 새 `backend/src/test/java/com/aifashion/analysis/adapter/out/ai/CodexGarmentAnalyzerTest.java`: `parse(...)`에 고정 답변 문자열 (shape 있음 / shape 없음 / 이상한 enum 값) → 기대 값. 실제 Codex 호출 금지 (`parse`는 패키지 범위로 이미 열려 있음)
- API 타입 다시 만들기: `cd backend && ./gradlew test --tests '*OpenApiExportTest'` → `cd web && npm run api` → `cd mobile && npm run api` (생성 파일 `web/openapi.json`, `web/src/api/schema.d.ts`, `mobile/src/api/schema.d.ts` 또는 각 `npm run api`가 쓰는 곳)

앱
- `mobile/src/components/garment-editor.tsx`: "모양" 접는 영역 ([모양 고치기] 누르면 펼침). 지금 종류(category)에 적용되는 항목만 칩 버튼으로 보인다. 각 항목 첫 칩은 "모름" (null). 라벨:
  - 핏: 슬림 · 레귤러 · 여유 · 오버
  - 기장: 허리 · 엉덩이 · 엉덩이 아래 · 허벅지 · 무릎 · 종아리 · 발목 · 바닥 (값 2, 4, 5, 6, 8, 10, 11, 12. 저장된 값이 1·3·7·9이면 가장 가까운 칩을 선택 표시하되 건드리지 않으면 원래 값 유지)
  - 바지 모양: 스키니 · 슬림 · 테이퍼드 · 일자 · 부츠컷 · 플레어 · 와이드 · 배기 / 치마 모양: 펜슬 · 일자 · A라인 · 플리츠 · 플레어 · 티어드 (BOTTOM이면 [바지] [치마] 중 하나를 먼저 고름)
  - 허리 높이: 로우 · 미드 · 하이
  - 두께: 얇음 · 보통 · 두꺼움
  - 목: 라운드 · 브이 · 칼라 · 모크넥 · 터틀넥 · 후드 · 기타(SCOOP·BOAT·SQUARE·HENLEY·OFF_SHOULDER·HALTER는 "기타" 한 칩 아래 두지 말고, 저장된 값이 그중 하나면 그 값 이름을 칩으로 하나 더 보여 줌)
  - 앞트임: 열림 · 안 열림 / 방수: 없음 · 생활방수 · 방수 / 무늬 크기: 무지 · 아주 작게 · 작게 · 보통 · 크게 / 신발 부피: 날렵 · 보통 · 묵직 / 찢김 가공: 있음 · 없음 / 큰 로고: 있음 · 없음
  - 저장: 지금처럼 confirm 본문 `attributes: { ...original, ..., shape }`. 모양이 바뀌면 `attributesChanged`에 포함
- 규칙: 기존 화면 문구·스타일(`ui.tsx`, `theme`)만 쓴다. 새 패키지 설치 금지

## 하지 않는 것

- 규칙 엔진, 글→값 표 (SR-2·SR-3)
- 이미 있는 옷을 다시 분석하는 일괄 작업 (총괄이 따로 정한다)
- 웹 화면 (웹은 타입만 다시 생성)
- AI 제안 옷 (`Garment.described`)의 모양 (분석이 없다. SR-3에서 정함)

## 수용 기준

CHECK: cd backend && ./gradlew test --tests '*GarmentShape*' --tests '*CodexGarmentAnalyzer*' --tests '*Analysis*' --tests '*Closet*' --tests '*Styling*' --tests '*OpenApiExportTest' --tests '*ModularityTests' --tests '*ArchitectureTests'
CHECK: cd web && npx tsc --noEmit
CHECK: cd mobile && npx tsc --noEmit
CHECK: cd mobile && npx expo lint

- [ ] 예전에 저장된 분석이 그대로 읽힌다 (shape = UNKNOWN)
- [ ] Codex가 이상한 값을 줘도 그 필드만 null, 분석은 성공
- [ ] 테스트가 실제 Codex를 부르지 않는다
