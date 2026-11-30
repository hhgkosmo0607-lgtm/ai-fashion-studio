# 아키텍처 검토 — 객체지향 설계와 클린 아키텍처 (2026-11-30)

기준: [AGENTS.md](../AGENTS.md) §5, [CLAUDE.md](../CLAUDE.md) §3–4, [ARCHITECTURE.md](ARCHITECTURE.md). 범위: `backend/src/main/java/com/aifashion/**` 전체, `web/src`·`mobile/src`는 계층 문제만.

## 요약

- **잘 지켜지는 것**: domain 순수성 (Spring·JDBC·Jackson import 0건), 다른 모듈은 `api` 경유만 (Modulith 통과, 위반 0건), 포트 39개 모두 외부 경계 (DB, Codex, Open-Meteo, Telegram, Instagram, R2, 렌더러, FFmpeg)이고 구현 하나씩 = 규칙 §5.6에 맞음, 유료/한도 호출 (Codex 텍스트·이미지)은 모두 `JobHandler` 안에서만 불림, 재시도 상한 (`max_attempts`)과 폴링 상한 (`pollLimit`) 있음, 로그에 토큰·프롬프트 전문 없음 (`CodexCli`는 모델·시간·토큰 수만), domain 객체에 public setter 없음.
- **고친 것 (동작 그대로)**: 인바운드 어댑터 3곳이 아웃바운드 포트를 직접 부르던 것, web 대시보드의 직접 `fetch`. 다시 생기지 않게 ArchUnit 규칙 3개 추가.
- **결정 필요**: 큰 클래스 분리 2건, 포트에 있는 값 객체의 위치, domain의 `Clock` 필드. 아래 "결정 필요".

## 이미 검사되는 것 (작업 전 확인)

`ModularityTests` (Spring Modulith `verify`)와 `ArchitectureTests` 4규칙 — domain 프레임워크 금지, domain → application/adapter 금지, application → adapter 금지, `Instant.now()` 금지. 작업 전 둘 다 통과.

## 발견 사항

| # | 위치 | 규칙 | 심각도 | 조치 |
|---|---|---|---|---|
| 1 | `styling/adapter/in/web/ClosetController.java` (옛 30–110행) | 의존 방향: 인바운드 어댑터 → 애플리케이션. 컨트롤러가 `WeatherForecast`·`WeatherPlaces`·`PlaceSearch` 포트를 직접 부르고, 저장 가능한 source (CITY/DEVICE)와 검색어 길이 규칙을 컨트롤러가 가짐 | must fix | **고침**: `styling/application/ClosetWeather.java` 신설, 규칙과 포트 호출을 옮김. 컨트롤러는 HTTP 매핑만. 오류 종류와 메시지 동일 |
| 2 | `messenger/adapter/in/web/AutoController.java` (옛 25–90행) | 같은 규칙. `TopicPool` 포트 직접 호출, 주제 길이 (2–200자)·lane 검사가 컨트롤러에 있음 | must fix | **고침**: `AutoMaker`에 `topics()`, `pieces()`, `addTopic()`, `removeTopic()`. 오류 코드 `AUTO_TOPIC`과 메시지 동일 |
| 3 | `publishing/adapter/in/TokenRefresher.java` | 같은 규칙. 스케줄러가 `InstagramGateway`를 꺼내 애플리케이션에 넘김 | should fix | **고침**: `publishing/application/InstagramTokenRefresh.java`가 게이트웨이를 다루고 로그도 가짐. 스케줄러는 시간과 `app.scheduling.enabled`만 |
| 4 | `web/src/features/dashboard/DashboardPage.tsx:22` | 화면에 API 호출 직접 (`api/client.ts`가 있음) | should fix | **고침**: `apiOrNull()`을 `api/client.ts`에 추가 (200 아니면 null, 이전과 같음) |
| 5 | `messenger/application/ExplainerChat.java` (528행) | god class 경계 (~400행). 대화 단추 처리, 진행 알림 (`tick`), 결과물 전달 (`deliverNext` 369–476행, 100행 넘음), 파일 복사까지 | should fix | **결정 필요** D1 |
| 6 | `publishing/application/PublishingService.java` (380행) | 책임 여럿: 게시 요청·상태 조회·작업 핸들러 (`Publish`, 372행)·미디어 업로드·컨테이너 대기 | should fix | **결정 필요** D1 |
| 7 | `styling/application/port/WeatherPlaces.java:30` `Place` | 불변식 (이름 길이, 좌표 범위, 소수 첫째 자리 반올림)을 가진 값 객체가 포트 안에 있음. 도메인 개념이라 `styling/domain`이 맞음 | note | **결정 필요** D2 |
| 8 | `explainer/domain/Explainer.java:23` | 애그리거트가 `Clock`을 필드로 가짐. 순수성 위반은 아니나 (java.time), 시각을 메서드 인자로 받는 다른 애그리거트와 다름 | note | **결정 필요** D3 |
| 9 | `lookbook/domain/Lookbook.java:16`, `styling/domain/Slot.java:3`, `analysis/domain/SizeChartCheck.java:8` | domain이 `api` 패키지의 enum (`LookbookStatus`, `GarmentCategory`)을 씀 | note | 그대로 둠. `api`는 공개 계약이고 Modulith가 허용. enum을 domain에 두고 api에서 다시 내보내면 중복만 생김 |
| 10 | `jobs/application/JobEndings.java:33` `@Lazy List<JobHandler>` | 순환 의존 (핸들러 → JobsService → JobEndings → 핸들러)을 지연 주입으로 끊음 | note | 그대로 둠. 주석으로 이유가 남아 있고, 이벤트로 바꾸면 트랜잭션 경계가 달라져 동작이 바뀜 |
| 11 | messenger·publishing의 `ObjectProvider<…Gateway>` | Telegram·Instagram이 설정됐을 때만 빈이 생겨서 선택 주입 | note | 그대로 둠. 정당한 이유 |
| 12 | 컨트롤러 6개가 domain enum (`ClosetSet.Kind`, `ClosetLook.Rating` 등)을 import | 인바운드 어댑터 → domain | note | 허용 (의존 방향은 안쪽). 응답은 `api`의 View 레코드라 외부 노출 없음 |
| 13 | `web/src/components/ExportResults.tsx:80` `fetch(f.url)` | 파일 다운로드 (blob) | note | 그대로 둠. JSON API가 아님 |

## 추가한 ArchUnit 규칙 (`backend/src/test/java/com/aifashion/ArchitectureTests.java`)

- `inboundAdaptersGoThroughApplication`: `..adapter.in..`은 `..application.port..`의 인터페이스에 의존하지 않는다 (포트 안의 값·예외는 허용). 옛 `TokenRefresher`로 되돌려 실패하는 것을 확인함
- `portsAreImplementedByOutboundAdapters`: 포트 인터페이스 구현은 `..adapter.out..` (또는 `..config..`)에만
- `controllersAreWebAdapters`: `@RestController`는 `..adapter.in.web..` (또는 `platform`)에만

## 결정 필요

- **D1. 큰 애플리케이션 클래스 나누기** (`ExplainerChat` 528행, `PublishingService` 380행). 안: `ExplainerChat`에서 결과물 전달 (`deliverNext`, `pages`, `caption`, `copy`)을 `ExplainerDelivery`로, `PublishingService`에서 작업 핸들러와 인스타그램 업로드·대기를 `InstagramPosting`으로. 동작은 그대로지만 테스트 (`ExplainerChatTest` 등)의 생성자 연결이 바뀌고 텔레그램 흐름 전체를 다시 확인해야 해서, 이번 검토에서 하지 않음. 할지와 시점 (STYLE-RULES 작업 뒤?)을 정해 주세요
- **D2. `WeatherPlaces.Place`를 `styling/domain/WeatherPlace`로 옮기기.** 패키지 이동만이고 HTTP 모양은 같음. 다만 CL-10 작업 단위가 정한 위치라 총괄 판단으로 남김
- **D3. `Explainer`의 `Clock` 필드를 메서드 인자 (`Instant now`)로.** 저장소 복원 경로와 모든 상태 전이 메서드의 시그니처가 바뀌는 큰 변경이라 이득 (일관성)에 비해 비용이 큼. 그대로 두는 것을 추천

## 확인

- `cd backend && ./gradlew test` 전부 통과
- `cd web && npx tsc --noEmit && npx vitest run` 통과 (9 파일, 31 테스트)
- `cd mobile && npx tsc --noEmit && npx expo lint` 통과
