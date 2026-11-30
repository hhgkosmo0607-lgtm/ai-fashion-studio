# CL-9 — 오늘 날씨를 코디에 반영 (Open-Meteo, 작업자 단위)

근거: [PLAN-CLOSET.md](../PLAN-CLOSET.md) §0.1 "오늘 날씨(기온·비)에 맞는 두께". 지금 코디 요청에는 날짜로 정한 계절(`season`)만 들어간다.

## 날씨 출처 (총괄이 2026-11-29 공식 페이지에서 확인함)

- Open-Meteo 무료 API: 키 없음. 비상업 개인 앱은 허용 (open-meteo.com/en/terms: 하루 1만·시간당 5천·분당 600회 미만, 광고·구독 없는 개인 앱은 비상업)
- 라이선스 CC BY 4.0: **데이터를 보여 주는 곳 옆에** `Weather data by Open-Meteo.com` 링크 (https://open-meteo.com/) 를 둔다 (open-meteo.com/en/licence)
- 요청 (실제 응답 확인함):
  `GET https://api.open-meteo.com/v1/forecast?latitude=37.566&longitude=126.978&daily=temperature_2m_max,temperature_2m_min,apparent_temperature_min,apparent_temperature_max,precipitation_probability_max,precipitation_sum,weather_code&timezone=Asia%2FSeoul&forecast_days=2`
  응답의 `daily.time[]`(날짜 "2026-11-29"), 각 필드는 같은 길이의 배열. 단위 °C, %, mm, `weather_code`는 WMO 코드
- 하루 호출 수: 날짜마다 한 번만 부르고 메모리에 둔다 (하루 몇 번)

## 범위 (이 파일들만 만들거나 고친다)

- 새 `backend/src/main/java/com/aifashion/styling/application/port/WeatherForecast.java`: `Optional<DayWeather> forecast(LocalDate day)`. `DayWeather(double minC, double maxC, double feelsMinC, double feelsMaxC, int rainChance, double rainMm, int code)`는 포트 안의 record. 못 가져오면 빈 값 (예외를 밖으로 던지지 않는다)
- 새 `backend/src/main/java/com/aifashion/styling/adapter/out/weather/OpenMeteoWeather.java`: 위 요청을 `java.net.http.HttpClient`로 (10초 제한). 날짜별 결과를 메모리에 둔다 (오늘·내일만 유지). 실패·응답 이상 → 빈 값, 로그 한 줄 (주소·좌표는 찍지 않는다)
- 설정 `app.closet.weather.*` (`backend/src/main/resources/application.yaml`): `enabled: true`, `base-url: https://api.open-meteo.com`, `latitude: 37.566`, `longitude: 126.978` (서울). 꺼져 있으면 빈 값을 주는 구현을 쓴다
- `backend/src/test/resources/application.properties`: `app.closet.weather.enabled=false` (테스트가 인터넷에 나가지 않게)
- `ClosetSuggester.Request`에 `String weather` (null 가능) 추가. `ClosetJobs`가 그 날 날씨로 한 줄을 만든다. 예: `최저 -3°C (체감 -6°C), 최고 6°C, 비 확률 0%, 강수 0mm`. 날씨가 없으면 null (계절만으로 진행, 지금과 같음)
- 지시문: 새 `backend/src/main/resources/prompts/closet-styling-v2.txt` (v1 복사 + `WEATHER: {{weather}}` 줄, 규칙: 체감 최저 기온에 맞는 겉옷·겹쳐 입기, 비 확률 60% 이상이면 젖으면 안 되는 소재(스웨이드 등)와 밝은 천 신발 피하기). `CodexClosetSuggester`가 v2를 쓴다. 날씨가 없으면 그 줄은 `WEATHER: unknown, dress for the season`
- API: `GET /api/v1/closet/weather` → `{ summary: string | null, attribution: "Weather data by Open-Meteo.com", attributionUrl: "https://open-meteo.com/" }` (오늘 날씨 한 줄, `ClosetController`)
- 앱 `mobile/src/app/index.tsx`: 제목 아래에 날씨 한 줄과 바로 옆 작은 링크 `Weather data by Open-Meteo.com` (`expo-linking`이나 `Linking.openURL`). summary가 null이면 둘 다 그리지 않는다
- API 타입 다시 만들기: `./gradlew test --tests '*OpenApiExportTest'` 뒤 `cd web && npm run api`, `cd mobile && npm run api`
- 테스트:
  - `OpenMeteoWeatherTest`: 로컬 `HttpServer` 가짜 (InstagramClientTest 방식이 `backend/src/test/java/com/aifashion/publishing/adapter/out/instagram/`에 있다). 정상 응답 → 값, 500·이상한 JSON → 빈 값, 같은 날 두 번 → 서버 호출 1번
  - `CodexClosetSuggesterTest`: 날씨 줄이 프롬프트에 들어감, null이면 unknown 줄
  - `ClosetFlowIntegrationTest`: 가짜 날씨 포트 → 요청의 `weather`에 그 줄이 들어감

## 하지 않는 것

- 도시 바꾸는 화면 (설정값으로만), 시간별 예보, 다른 날씨 업체, 웹 화면

## 수용 기준

CHECK: cd backend && ./gradlew test --tests '*Closet*' --tests '*OpenMeteo*' --tests '*OpenApiExportTest' --tests '*ModularityTests' --tests '*ArchitectureTests'
CHECK: cd mobile && npx tsc --noEmit
CHECK: cd mobile && npx expo lint

- [ ] 테스트가 실제 Open-Meteo를 부르지 않음
- [ ] 날씨를 못 가져와도 코디는 지금처럼 만들어짐
