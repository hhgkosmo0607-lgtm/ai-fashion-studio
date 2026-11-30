# SR-6 — "이걸 사면" (낮 12시 살 만한 것)을 규칙 엔진으로 (작업자 단위)

근거: [STYLE-RULES.md](../STYLE-RULES.md) §6 (계산), [옷장·구매 원본](../style-rules/research/wardrobe-gen-var-buy.md) BUY-01..11, [FORMULAS.md](../style-rules/FORMULAS.md) §4 BUY (좋은 코디 3개 이상에 들어가야 보여 줌), [PLAN-CLOSET.md](../PLAN-CLOSET.md) §0.1 (낮 12:00 살 만한 것: 위시리스트 먼저, 없으면 제안; "이게 있으면 코디 N개가 새로 생김" + 코디 카드 2개). SR-4가 오늘 코디를 엔진으로 바꾼 방식과 같게. 2026-11-30 사용자 "계속 쭉 하면서 완료되면 합치고".

## 정한 것 (총괄)
- **살 만한 것 (`ClosetSet.Kind.PICK`)은 엔진이 고른다. AI를 부르지 않는다.** 엔진이 합격선을 넘는 후보를 못 찾으면 지금의 AI 경로로. 설정 `app.closet.pick-engine` = `RULES` (기본) | `AI`
- 후보는 두 가지:
  1. **위시리스트 옷** (사고 싶은 옷, 확인된 분석이 있는 것) — 먼저 본다
  2. **틀 옷**: `backend/src/main/resources/style/buy-templates.csv` (총괄이 만든 38줄: 공식에 자주 나온 옷 + 한국어 이름 + 색 hex + 핏·기장·바지 모양·두께). 틀 한 줄 → `GarmentAttributes` (category, subtype, colors [hex, PRIMARY], shape 값) → `GarmentTraits`. **이미 비슷한 옷이 있으면 뺀다**: 같은 category·같은 세부 종류 낱말·색 ΔE00 < 10인 내 옷
- 값 = **새로 생기는 좋은 코디 수 ΔN** (후보가 든 조합만 엔진 `score`로; S ≥ θ이고 금지에 안 걸린 것). 같은 상의+하의 짝이 내 옷의 비슷한 옷과 이미 있으면 그 코디는 0.2개로 센다 (BUY-06). 날씨는 그날 예보 (없으면 날씨 규칙 없이), 최근 기록·취향은 SR-4의 `EngineWardrobe`가 모은 것 그대로
- 합격선: **ΔN ≥ 3** (캡슐 원리). 위시리스트 후보 중 합격한 것이 있으면 그중 ΔN이 가장 큰 것, 없으면 틀 후보 중 가장 큰 것. 동점은 `buy-templates.csv`의 `formulaCount`가 큰 것, 그다음 seed 해시
- 결과 `ClosetSet` (PICK): 코디 2개 (BUY 그룹), 둘 다 그 후보를 담는다 (지금 `ClosetPolicy`의 PICK 규칙). 고르는 법: 후보가 든 좋은 코디 중 MMR로 서로 다른 2개. 위시리스트 후보는 `OutfitItem.wardrobe(slot, 그 옷 id, false)`, 틀 후보는 `OutfitItem.suggested(slot, new SuggestedItem(nameKo, subtype, colorKo, hex, null))` — 그래야 기존 [사고 싶은 옷에 넣기] (`ClosetService.keepPick`)가 그대로 동작한다
- 문구: 코디 `why` = 엔진 `reasonKo`, `withThis` = "이게 있으면 좋은 코디 N개가 새로 생겨요" (N = ΔN을 반올림한 정수)
- 엔진 쪽 새 코드는 순수 도메인 `styling/domain/engine/buy/` (`BuyAdvisor` 같은 이름 하나: 후보 목록 + 옷장 + 문맥 → 후보별 ΔN과 대표 코디). 엔진 규칙 파일들 (`Bans`, `*Rules`, `StyleEngine`)은 **고치지 않는다** (SR-3c가 동시에 고치는 중). 필요한 것은 `StyleEngine`의 공개 메서드 (`score`, `best`)로
- 속도: 후보 40개 × 그 후보가 든 조합만 → 옷 50벌에서 3초 안

## 범위
- 새 `backend/src/main/java/com/aifashion/styling/domain/engine/buy/**`
- 새 `backend/src/main/java/com/aifashion/styling/application/EnginePick.java` (또는 `EngineWardrobe`에 메서드 추가 — 하나만)
- `backend/src/main/java/com/aifashion/styling/application/ClosetJobs.java` (PICK + RULES 갈래)
- `backend/src/main/java/com/aifashion/styling/application/StyleTables.java` (`buy-templates.csv` 읽기)
- `backend/src/main/resources/style/buy-templates.csv` — **고치지 않는다** (총괄 표). 읽기만
- `backend/src/main/resources/application.yaml` (`app.closet.pick-engine: RULES`)
- 테스트: 새 `backend/src/test/java/com/aifashion/styling/domain/engine/buy/**`, 새 `backend/src/test/java/com/aifashion/styling/application/ClosetPickEngineTest.java`

## 시험 (실제 AI·날씨 호출 없음)
- 상의 4 (흰 티, 회색 니트 등) · 하의 1 · 신발 1인 옷장 → 하의 후보 (예: 청바지·슬랙스)가 상의 후보보다 ΔN이 크다 (하의가 모자란 옷장)
- 이미 블랙 슬랙스가 있으면 "블랙 슬랙스" 틀 후보는 나오지 않는다
- 위시리스트에 합격 후보가 있으면 틀보다 먼저
- ΔN < 3이면 그 후보는 안 나온다; 아무도 합격 못 하면 AI 경로로
- 결과 코디 2개 모두 후보를 담고, 나머지는 내 옷, `ClosetPolicy` 통과, [사고 싶은 옷에 넣기]가 틀 후보에 동작 (기존 `keepPick`)
- 가짜 AI가 한 번도 불리지 않음 (RULES)

CHECK: cd backend && ./gradlew test --tests '*buy*' --tests '*Closet*' --tests '*engine*' --tests '*ArchitectureTests' --tests '*ModularityTests' --tests '*OpenApiExportTest'

## 하지 않는 것
- 엔진 규칙 파일·표 (SR-3c), 앱·API 모양·DB
- 가격·구매 링크 (없음)
