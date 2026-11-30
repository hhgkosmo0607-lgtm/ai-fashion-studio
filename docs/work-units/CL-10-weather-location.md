# CL-10 — 날씨 위치: 도시 고르기와 휴대폰 위치 둘 다 (작업자 단위)

근거: 사용자 2026-11-29 "도시 설정도 되고 휴대폰 위치도 되게". 지금 날씨 위치는 `app.closet.weather.latitude/longitude` (서울) 고정.
기존 코드: `styling/application/port/WeatherForecast.java`, `styling/adapter/out/weather/OpenMeteoWeather.java` (CL-9), `styling/adapter/in/web/ClosetController.java` (`GET /closet/weather`), `mobile/src/app/settings.tsx`, `mobile/src/app/index.tsx`, `mobile/src/lib/api.ts`.
Expo 문서를 기억으로 쓰지 말 것: 설치된 `mobile/node_modules/expo-location/build/*.d.ts`를 본다. `expo-location`은 총괄이 이미 설치했고 `app.json`에 권한 문구(앞쪽만, 대략 위치)를 넣었다.

## 정한 것 (총괄)

- 위치는 하나만 저장한다: `{ name, latitude, longitude, source: CITY | DEVICE }`. 없으면 설정값(서울)
- **휴대폰 위치는 소수 첫째 자리로 반올림해서(약 10km) 서버에 보낸다.** 정확한 좌표는 휴대폰 밖으로 나가지 않는다. 서버도 받은 값을 다시 반올림해 저장한다
- 도시 검색은 서버가 Open-Meteo 지오코딩을 대신 부른다 (`https://geocoding-api.open-meteo.com/v1/search?name=<검색어>&count=5&language=ko&format=json`, 응답 `results[] {name, latitude, longitude, country, admin1}`. 총괄이 2026-11-29 실제 응답 확인. 같은 약관·CC BY)
- 백그라운드 위치는 쓰지 않는다. 앱을 열 때, source가 DEVICE이면 위치를 한 번 다시 읽어 바뀌었으면(반올림 값이 다르면) 저장한다

## 범위 (이 파일들만 만들거나 고친다)

백엔드 (`styling` 모듈 안)
- 새 마이그레이션 `backend/src/main/resources/db/migration/V29__weather_place.sql`: 한 줄짜리 표 `weather_place` (`id SMALLINT PRIMARY KEY CHECK (id = 1)`, `name TEXT NOT NULL CHECK (length(name) BETWEEN 1 AND 80)`, `latitude`·`longitude` `NUMERIC(4,1)` 범위 검사, `source TEXT CHECK (source IN ('CITY','DEVICE'))`, `updated_at`)
- 새 포트 `application/port/WeatherPlaces.java`: `Optional<Place> current()`, `void save(Place)`, `List<Place> search(String query)` — 저장소와 검색을 한 포트에 두지 말고 둘로 나눠도 된다 (판단은 작업자. 구현이 하나뿐인 인터페이스를 늘리지 말 것)
- 저장 어댑터 (JdbcClient, `adapter/out/persistence/`), 검색 어댑터 (`adapter/out/weather/`, `java.net.http.HttpClient`, 10초, 실패 → 빈 목록, 로그에 검색어·좌표를 남기지 않는다)
- `OpenMeteoWeather`: 좌표를 생성자에서 고정하지 말고 요청마다 현재 위치를 받는다 (저장된 위치 → 없으면 설정값). 메모리 캐시의 키에 좌표를 넣어 위치가 바뀌면 새로 받는다
- `ClosetController` (또는 새 `WeatherController`):
  - `GET /api/v1/closet/place` → `{ name, latitude, longitude, source }` (저장된 것, 없으면 설정값과 `source: "DEFAULT"`)
  - `PUT /api/v1/closet/place` 본문 `{ name, latitude, longitude, source }` → 검사 (위도 −90..90, 경도 −180..180, 이름 1–80자, source CITY|DEVICE) 뒤 반올림해 저장
  - `GET /api/v1/closet/places?q=` → 검색 결과 최대 5개 (`name`은 "서울특별시 · 대한민국"처럼 이름과 지역·나라를 이어서). q는 1–60자
  - `GET /closet/weather`의 응답에 `place` (지금 위치 이름) 추가
- 테스트: 반올림·검사 (단위), 저장 왕복 (Testcontainers), 검색 어댑터 (로컬 `HttpServer` 가짜. 실제 Open-Meteo 호출 금지), 위치가 바뀌면 날씨를 새로 받음 (`OpenMeteoWeatherTest`)

앱
- 새 `mobile/src/lib/location.ts`: 앞쪽 위치 권한 요청 → 대략 위치 (`Accuracy.Low` 또는 그보다 낮게) → 소수 첫째 자리 반올림. 이름은 `reverseGeocodeAsync`의 도시(시·구)로, 실패하면 "현재 위치". 권한 거절이면 그 사실을 돌려준다 (예외 아님)
- `mobile/src/app/settings.tsx`: "날씨 위치" 카드
  - 지금 위치 이름과 방식 ("도시로 정함" / "휴대폰 위치" / "기본값 서울")
  - 도시 검색 입력칸 → 결과 목록 → 누르면 저장 (source CITY)
  - [휴대폰 위치 쓰기] → 저장 (source DEVICE). 거절되면 "위치 권한이 없어요. 도시를 골라 주세요."
  - 웹 미리보기에서는 [휴대폰 위치 쓰기]를 숨긴다
- `mobile/src/app/index.tsx`: 날씨 줄 앞에 위치 이름 ("서울 · 최저 …"). 그리고 source가 DEVICE이면 화면을 열 때 위치를 한 번 다시 읽어 바뀌었으면 저장하고 날씨를 다시 받는다 (실패하면 조용히 넘어감)
- API 타입 다시 만들기 (`./gradlew test --tests '*OpenApiExportTest'` → `cd web && npm run api`, `cd mobile && npm run api`)

## 하지 않는 것

- 백그라운드 위치, 정확한 위치, 위치 기록 (지난 위치를 쌓지 않는다: 한 줄만)
- 여러 도시, 웹 화면

## 수용 기준

CHECK: cd backend && ./gradlew test --tests '*Closet*' --tests '*OpenMeteo*' --tests '*Weather*' --tests '*OpenApiExportTest' --tests '*ModularityTests' --tests '*ArchitectureTests'
CHECK: cd mobile && npx tsc --noEmit
CHECK: cd mobile && npx expo lint

- [ ] 서버에 저장되는 좌표는 언제나 소수 첫째 자리까지
- [ ] 테스트가 실제 Open-Meteo를 부르지 않음
