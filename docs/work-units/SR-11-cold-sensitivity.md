# SR-11 — 추위 민감도 설정 (작업자 단위)

근거: [STYLE-RULES.md](../STYLE-RULES.md) §9 ("추위 민감도: 설정에 −3 / 0 / +3 °C"), [날씨 원본](../style-rules/research/weather.md) WX-34, 한겨울 원리 ("내복을 입으면 체감 +2.4 °C", 국립환경과학원 인용 기사). 엔진 `Context.coldOffsetC`는 이미 있다 (SR-3). 2026-11-30 사용자 "남은거 다음으로 할거 다 진행시켜".

## 정한 것 (총괄)
- 설정 한 줄 (서버에 하나, 날씨 위치 `weather_place`처럼): 추위 민감도 `COLD` (추위를 잘 탐, −3 °C) · `NORMAL` (0) · `HEAT` (더위를 잘 탐, +3 °C). 엔진 `coldOffsetC`는 "체감온도에 더하는 값"이므로 COLD = −3 (더 춥게 본다), HEAT = +3
- 내복: 켜면 겨울 (체감 ≤ 4 °C)에만 +2.4 °C를 더한다 (보온을 따로 셈하지 않고 체감에 반영 — clo 표에 속옷 줄이 없어서)
- 저장: 새 마이그레이션 `V30__style_prefs.sql`, 한 줄 표 `style_prefs` (`id SMALLINT PRIMARY KEY CHECK (id = 1)`, `cold_sensitivity TEXT NOT NULL CHECK (… IN ('COLD','NORMAL','HEAT'))`, `thermal_underwear BOOLEAN NOT NULL`, `updated_at`). 없으면 NORMAL·false
- API: `GET/PUT /api/v1/closet/prefs` `{ coldSensitivity, thermalUnderwear }`
- 엔진 입력 (`EngineWardrobe`)이 오늘 코디·살 만한 것·코디 짜기 모두에서 이 값을 `coldOffsetC`로 넘긴다
- 앱 설정 화면 (`mobile/src/app/settings.tsx`)에 "추위" 카드: [추위를 잘 타요] [보통] [더위를 잘 타요], [내복·발열 내의를 입어요] 켜기. 바꾸면 PUT

## 범위
- 새 `backend/src/main/resources/db/migration/V30__style_prefs.sql`
- 새 포트 + JDBC 어댑터 (`styling/application/port/StylePrefs.java`, `styling/adapter/out/persistence/JdbcStylePrefs.java`) — 포트는 저장소 하나만
- `styling/adapter/in/web/ClosetController.java` (또는 새 컨트롤러) — 컨트롤러는 애플리케이션 서비스를 부른다 (ArchUnit: 인바운드 어댑터는 포트를 직접 부르지 않음). 새 `styling/application/ClosetPrefs.java`
- `styling/application/EngineWardrobe.java` (`coldOffsetC`)
- `docs/DATABASE.md`에 표 한 줄
- 앱: `mobile/src/app/settings.tsx`, `mobile/src/lib/api.ts` (필요하면)
- API 타입: `OpenApiExportTest` 뒤 `npm run api` (web, mobile) — 못 돌리면 요약에 (총괄이 돌림)
- 테스트: 저장 왕복 (Testcontainers), API (검사: 값 밖은 400), 엔진 입력에 오프셋 (COLD → 같은 날 더 두꺼운 코디), 내복은 겨울만

CHECK: cd backend && ./gradlew test --tests '*Closet*' --tests '*Prefs*' --tests '*engine*' --tests '*OpenApiExportTest' --tests '*ArchitectureTests' --tests '*ModularityTests'
CHECK: cd mobile && npx tsc --noEmit
CHECK: cd mobile && npx expo lint

## 하지 않는 것
- 퍼스널컬러·체형 (근거 약함, 나중), `mobile/src/components/garment-editor.tsx`·`analysis/**` (SR-9가 동시에 진행)
