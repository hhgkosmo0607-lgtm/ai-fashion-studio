# SR-4 — 아침 오늘 코디를 규칙 엔진으로 (작업자 단위)

근거: [STYLE-RULES.md](../STYLE-RULES.md) §1·§8 (SR-4), [PLAN-CLOSET.md](../PLAN-CLOSET.md) §0.1 (아침 7:00 오늘 코디: 내 옷만, 날씨, 최근 3일 피하기). 2026-11-30 사용자 "계속 쭉 하면서 완료되면 합치고". SR-3 엔진 (`styling/domain/engine/StyleEngine`)은 합쳐져 있다.

## 정한 것 (총괄)
- **오늘 코디 (`ClosetSet.Kind.TODAY`)는 엔진이 만든다. AI를 부르지 않는다.** 엔진이 θ를 넘는 코디를 하나도 못 내면 (옷이 모자람 등) 지금의 AI 경로 (`ClosetSuggester`)로 넘어간다 — 오늘 아침이 비지 않게
- 설정 `app.closet.today-engine` = `RULES` (기본) | `AI` (지금 동작). 비교 (SR-5)를 위해 남긴다
- 다른 종류 (ON_REQUEST "코디 짜기", PICK "살 만한 것")는 이번에 바꾸지 않는다
- 작업 흐름은 그대로 jobs 모듈 (`SUGGEST_CLOSET_LOOKS`)을 탄다. 엔진만 쓴 날은 AI 시도 기록 (`AttemptRecord`)이 없다 (비용 0)

## 만들 것
1. 새 `styling/application/EngineWardrobe.java` (`@Component`): 엔진 입력을 모은다
   - 옷: 지금 `styling.snapshot()`의 내 옷 (owned, 보관 안 함) 각각의 **확인된 분석** (`analysis.api.Analyses.confirmed`) → `GarmentTraits.of(category, attributes, styleTables.traitTables())`. 확인된 분석이 없는 옷은 뺀다 (AI 제안 옷 `Garment.described`도 분석이 없어 빠진다 — 내 옷만이므로 맞다)
   - 기록: `History` = 마지막으로 입은 날·입은 횟수 (`ClosetRepository.wornSince` 등 기존 저장소, 필요하면 저장소에 읽기 메서드 하나 추가), 좋아요·별로 (코디 평가는 코디 단위 → 그 코디의 옷 짝 `PairStats`에. 옷 단위 평가는 없으므로 옷의 likes/dislikes는 0)
   - 최근: `PastOutfit` = 최근 14일 입은 조합 + 추천된 대표 코디 (지금 `ClosetJobs.recent`와 같은 출처)
   - 날씨: `WeatherForecast.DayWeather` → `Weather(designTempC = feelsMinC, maxApparentC = feelsMaxC, swingC = maxC − minC, rainChance, rainMm)`; 예보가 없으면 null (엔진이 날씨 규칙을 건너뜀)
   - 상황: DAILY. seed: `day.toEpochDay()`
2. `styling/application/ClosetJobs.java`: TODAY이고 설정이 RULES면 엔진 `best(wardrobe, context, 3)` → `ClosetLook` 3개 (group OWNED, position 1..3). 제목: 상의 (또는 원피스) 이름 + " · " + 하의 이름 (없으면 겉옷), `why` = `reasonKo`, `withThis` null, 색 = 각 옷의 첫 색. 저장 전에 지금처럼 `ClosetPolicy.validate`를 거친다 (내 옷만·중복·최근 조합). 엔진 결과가 0개면 AI 경로로 그대로 진행. 1–2개면 그만큼만 저장하고 notice "옷이 더 있으면 코디가 늘어요"
3. `StyleEngine`은 `StyleTables`에서 한 번 만들어 빈으로 (`@Bean` 또는 `@Component` 안 필드). 표 읽기는 시작할 때 한 번
4. 로그: 엔진을 쓴 날 "closet today by rules: N looks in X ms" (옷 이름·점수 세부는 로그에 남기지 않음)

## 범위
- 새 `backend/src/main/java/com/aifashion/styling/application/EngineWardrobe.java`
- `backend/src/main/java/com/aifashion/styling/application/ClosetJobs.java`
- `backend/src/main/java/com/aifashion/styling/application/StyleTables.java` (엔진 빈이 필요하면)
- `backend/src/main/java/com/aifashion/styling/application/port/ClosetRepository.java`와 그 JDBC 구현 (읽기 메서드가 필요할 때만)
- `backend/src/main/resources/application.properties` (`app.closet.today-engine=RULES`)
- 테스트: `backend/src/test/java/com/aifashion/styling/application/ClosetFlowIntegrationTest.java` (또는 새 `ClosetTodayEngineTest.java`)

## 시험 (실제 AI·날씨 호출 없음 — 기존 테스트 설정 그대로)
- 확인된 분석이 있는 내 옷 (상의 3, 하의 3, 신발 2)으로 TODAY를 만들면 **가짜 AI가 한 번도 불리지 않고** 코디 3개, 각 `why`가 비어 있지 않음, 옷은 모두 내 옷
- 어제 입은 조합은 오늘 결과에 없음
- 설정 `AI`면 지금처럼 AI 경로
- 옷이 모자라 엔진이 0개면 AI 경로로 넘어감
- 기존 `Closet*` 시험 전부 통과

CHECK: cd backend && ./gradlew test --tests '*Closet*' --tests '*engine*' --tests '*ArchitectureTests' --tests '*ModularityTests' --tests '*OpenApiExportTest'

## 하지 않는 것
- 엔진 규칙·표 변경 (SR-3b가 동시에 진행 중: `styling/domain/engine/**`와 `resources/style/*.csv`는 건드리지 않는다)
- API·앱·DB 마이그레이션 변경
