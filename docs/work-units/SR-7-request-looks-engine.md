# SR-7 — "코디 짜기" (요청할 때)도 규칙 엔진으로 (작업자 단위)

근거: [PLAN-CLOSET.md](../PLAN-CLOSET.md) §1 (코디 짜기: 기준 옷 선택 + 바라는 점 한 줄 → ① 가진 옷으로 3개 ② 이걸 사면 3개 ③ 살 만한 것), [STYLE-RULES.md](../STYLE-RULES.md) §1·§6. SR-4 (오늘 코디)와 SR-6 (살 만한 것)이 엔진으로 바뀐 것과 같은 방식. 2026-11-30 사용자 "계속".

## 정한 것 (총괄)
- **`ClosetSet.Kind.ON_REQUEST`에서 바라는 점 (`userNotes`)이 비어 있거나, 상황 낱말만 있으면 엔진이 만든다.** 상황 낱말 표 `backend/src/main/resources/style/occasion-words.csv` (열 `keyword,occasion`): 출근·회사·오피스·office → OFFICE_BC, 면접·정장·미팅·interview → OFFICE_BUSINESS, 데이트·date → DATE, 하객·결혼식·wedding → WEDDING_GUEST, 장례·조문·funeral → FUNERAL, 여행·travel → TRAVEL, 주말·weekend → WEEKEND, 집·홈웨어·운동 → LOUNGE, 파티·격식·formal → FORMAL. 바라는 점에서 이 낱말과 공백·문장부호·"룩"·"코디"·"용"·"갈 때"를 빼고 남는 글이 없으면 그 상황 (여럿이면 첫째)으로 엔진; 남는 글이 있으면 지금처럼 AI (규칙이 읽을 수 없는 바람). 설정 `app.closet.request-engine` = `RULES` (기본) | `AI`
- **기준 옷 (`anchorGarmentId`)**: 엔진에 "이 옷을 꼭 넣는다"를 더한다. `Context`에 `Optional<UUID> mustInclude` (또는 `UUID anchor`, null 가능) 필드를 추가하고, `StyleEngine.best`는 그 옷이 든 조합만 나열한다 (그 옷의 슬롯은 그 옷 하나로 고정 — 가지치기가 오히려 빨라진다). 기준 옷이 사고 싶은 옷이면 ① (가진 옷으로)에는 넣지 않고 ②에서만 (지금 `ClosetPolicy`의 규칙 그대로)
- **① 가진 옷으로 3개**: `best(내 옷, context(기준 옷), 3)`. 상황은 바라는 점의 상황 낱말 (없으면 DAILY), ②도 같은 상황, 날씨는 오늘 예보, 최근 기록은 넣되 "오늘 코디"와 달리 **최근에 입은 조합도 허용** (요청은 지금 보고 싶은 것 — `recent`를 빈 목록으로)
- **② 이걸 사면 3개**: SR-6 `BuyAdvisor`의 후보별 값 (`values`) 중 ΔN ≥ 3인 **서로 다른 후보 3개** (위시리스트 먼저, 같은 슬롯이 셋 다가 되지 않게: 슬롯별 최대 2), 각 후보의 가장 좋은 코디 하나 (기준 옷이 있으면 그것도 든 코디). `withThis` = "이게 있으면 좋은 코디 N개가 새로 생겨요". 기준 옷이 사고 싶은 옷이면 그 옷을 후보로 한 코디가 ②의 첫째
- **③ 살 만한 것**: 지금 `BuyPicks.of(looks, wardrobe)`가 ②에서 모은다 — 그대로
- 엔진이 ①을 하나도 못 만들면 AI 경로 전체로 (①②를 반쪽만 엔진으로 하지 않는다). ②가 0개면 ①만 저장하고 notice "지금 옷장에 더할 만한 옷을 찾지 못했어요"
- 작업 흐름·저장은 지금 `ClosetJobs` 그대로 (jobs 모듈, `ClosetPolicy.validate`)

## 범위
- `backend/src/main/java/com/aifashion/styling/domain/engine/{Context,StyleEngine}.java` (기준 옷), 엔진 테스트
- `backend/src/main/java/com/aifashion/styling/domain/engine/buy/BuyAdvisor.java` (기준 옷이 든 코디를 고르는 데 필요하면)
- `backend/src/main/java/com/aifashion/styling/application/{ClosetJobs,EngineWardrobe,EnginePick}.java`
- `backend/src/main/resources/application.yaml`
- 새 `backend/src/main/resources/style/occasion-words.csv`
- 테스트: 새 `backend/src/test/java/com/aifashion/styling/application/ClosetRequestEngineTest.java`, `backend/src/test/java/com/aifashion/styling/domain/engine/**`

## 시험 (실제 AI·날씨 호출 없음)
- 바라는 점 없이, 기준 옷 없이 → AI 안 부름, ① 3개 (내 옷만), ② 1–3개 (각각 새 옷 1개, ΔN ≥ 3), ③ 살 만한 것 목록
- 기준 옷 (내 옷) → ① 3개 모두 그 옷을 담음
- 기준 옷 (사고 싶은 옷) → ①에는 없고 ②의 첫 코디에 있음
- 바라는 점 "출근룩" → 엔진, 상황 OFFICE_BC (가짜 AI 안 불림); "하객 코디" → WEDDING_GUEST; "좀 더 화사하게" → AI 경로
- 엔진이 ①을 못 만들면 AI 경로 전체
- `Context` 기준 옷: 엔진 단위 시험 (그 옷이 없는 조합은 나오지 않음, 속도는 기준 없을 때보다 느리지 않음)
- 기존 `Closet*`, `engine*`, `buy*` 전부

CHECK: cd backend && ./gradlew test --tests '*Closet*' --tests '*engine*' --tests '*buy*' --tests '*ArchitectureTests' --tests '*ModularityTests' --tests '*OpenApiExportTest'

## 하지 않는 것
- 상황 낱말 밖의 바라는 점을 규칙으로 읽기 (색·분위기 등은 AI)
- 앱·API 모양·DB
