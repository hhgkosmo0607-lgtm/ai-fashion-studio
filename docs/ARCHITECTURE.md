# ARCHITECTURE — AI Fashion Studio

> Draft v0.1 · 2026-11-03 · 승인 대기
> 버전 숫자는 2026-11 웹 조사 기준이다. **Phase 1 시작 전에 공식 릴리스 페이지에서 다시 확인한다.**

## 1. 시스템 개요

```
┌──────────────── Mac (Docker Compose) ───────────────────────────────┐
│                                                                      │
│  [web]  React + TS + Vite  ──REST/JSON (polling)──►  [app] Spring Boot│
│   :5173 (dev) / static                               :8080 (127.0.0.1)│
│                                                        │              │
│                       ┌────────────────────────────────┼─────────┐    │
│                       │ modular monolith (Spring Modulith)       │    │
│                       │  wardrobe · analysis · styling ·          │    │
│                       │  generation · quality · lookbook ·        │    │
│                       │  export · jobs · platform                 │    │
│                       └──┬──────────┬───────────┬──────────┬─────┘    │
│                          │          │           │          │          │
│                   [postgres]  [./data files]  Playwright  FFmpeg      │
│                     :5432      (local storage) Chromium    CLI        │
│                                                                      │
└──────────────────────────────┬───────────────────────────────────────┘
                               │ HTTPS (server-side keys only)
            ┌──────────────────┴───────────────────┐
            │ Multimodal LLM API      Image gen API │
            │ (분석·코디·품질심사)      (모델·착장)       │
            └───────────────────────────────────────┘
```

- **단일 배포 단위** (모듈형 모놀리스). 메시지 브로커와 마이크로서비스는 쓰지 않는다
- 비동기 작업은 **PostgreSQL 기반 작업 큐** (`SELECT … FOR UPDATE SKIP LOCKED`)와 앱 안의 워커 스레드로 처리한다
- 렌더러 (Chromium)와 FFmpeg는 앱 컨테이너 안에서 실행한다

## 2. 기술 스택 결정

| 영역 | 초안 | 결정 | 근거 / 비고 |
|---|---|---|---|
| 언어 | Java 21 | **Java 25 LTS** (D-02) | 2025-09 출시된 현재 LTS. Spring Boot 4.x 지원. 21도 가능하지만 새 프로젝트라 최신 LTS가 유리 |
| 프레임워크 | Spring Boot | **Spring Boot 4.x** (4.1 이상, 4.2 GA 예정 시 4.2) | 3.5 OSS 지원은 2026-06 종료. 4.0 OSS 지원 2026-12 종료 예정 → 4.1 이상 |
| 모듈 경계 | — | **Spring Modulith** 추가 | 모듈 간 의존성을 테스트로 검증 (`ApplicationModules.verify()`). Boot 4 호환 버전을 확인할 것 |
| 영속성 | Spring Data JDBC 또는 다른 것 | **`JdbcClient` + application 포트** (ADR-002 개정) | 도메인에 어노테이션을 넣지 않고, 큐는 `SKIP LOCKED`·`ON CONFLICT`가 필요해 SQL을 직접 쓴다. JSONB는 Jackson 3로 어댑터에서 변환 |
| DB | PostgreSQL | **PostgreSQL 17 또는 18** | JSONB, 부분 유니크 인덱스, `SKIP LOCKED` |
| 마이그레이션 | Flyway | **Flyway** | — |
| 작업 큐 | — | **자체 구현 DB 큐** (`jobs` 모듈) | 브로커 금지 조건 충족. 대안 JobRunr는 의존성과 라이선스 검토가 필요하고, 요구사항(멱등성, 비용 연결)이 단순해 직접 구현이 낫다 |
| 동시성 | — | Virtual threads | 외부 API 대기가 대부분인 I/O 바운드 작업 |
| AI 클라이언트 | — | 공급자 SDK 대신 **`RestClient` + 얇은 어댑터** | 공급자를 교체할 수 있어야 하고, 요청과 응답을 전부 기록해야 한다. Java SDK가 있고 안정적인 공급자는 그 SDK를 써도 된다 |
| 렌더링 | Playwright + Chromium | **Playwright for Java** (같은 JVM 안) | Node 런타임 추가 없이 사용 가능 |
| 이미지 처리 | Sharp | **Sharp 제외 → Java ImageIO + TwelveMonkeys + libvips CLI(옵션)** | Sharp는 Node 전용이라 런타임이 둘이 된다. 필요한 작업(리사이즈, 크롭, EXIF 제거, sRGB, JPEG 인코딩)은 Java로 충분하다. 고품질 리샘플링이 부족하면 `vips` CLI 사용 (ADR-004) |
| 영상 | FFmpeg | **FFmpeg CLI** (libx264), 검증은 `ffprobe` | ProcessBuilder로 실행, 인자 배열만 사용 (셸 문자열 금지) |
| 프론트엔드 | React + TS + Vite | 유지 + **TanStack Query, React Router**, 스타일은 CSS Modules | 상태 대부분이 서버 상태라 TanStack Query가 적합 |
| 진행 상태 전달 | — | **폴링 (2초)** | 단일 사용자라 SSE의 이점이 작다. Phase 5에서 필요하면 SSE |
| 저장소 | 로컬 → R2 | `FileStorage` 포트 + `LocalFileStorage` 어댑터 | 키 구조를 처음부터 객체 스토리지와 맞춤 (`lookbooks/{id}/assets/{assetId}.png`) |
| 폰트 | — | 셀프 호스팅 OFL 폰트 | 한글: Noto Serif KR, Pretendard, 영문: Cormorant Garamond, Bodoni Moda (RENDERING-PIPELINE.md §3) |
| 실행 | Docker Compose | **개발·당분간 운영: Mac** (Compose는 postgres만, 앱은 `deploy/mac.sh`가 백그라운드로 실행, 2026-11-09) · **나중 운영: 집 서버 N100 + Ubuntu, `compose.server.yaml`** (앱 이미지에 Java, Chromium, FFmpeg, libheif, Codex CLI 포함) | 2026-11-07 결정. 설치 [SERVER-SETUP.md](SERVER-SETUP.md). Codex 로그인은 볼륨에 보관 |
| 원격 요청 | — | **텔레그램 봇** (`messenger` 모듈, long polling) | 집 네트워크를 열지 않고 밖에서 요청·결과 수신 → [TELEGRAM-BOT.md](TELEGRAM-BOT.md) |

### 2.1 AI 모델 후보

| 용도 | 후보 | 비고 |
|---|---|---|
| 의류 분석, 코디 텍스트, 품질 심사 (VLM) | Claude Sonnet 5.5 / Opus 5.5, Gemini 3 계열 | 구조화 출력(JSON 스키마), 이미지 입력 필수. Phase 0 E1에서 정확도와 비용 비교 |
| 이미지 생성 | 아래 표 | Phase 0 E2–E4에서 선정 |

이미지 생성 후보 (2026-11 웹 조사, **가격은 2차 출처라 서로 다름 → 공식 가격표로 재확인**):

| 모델 | 레퍼런스 입력 | 보고된 가격/장 | 장점 (가설) | 확인할 위험 |
|---|---|---|---|---|
| Google Gemini 3 Pro Image ("Nano Banana Pro") | 최대 14장 | 약 $0.13 (1K–2K), 약 $0.24 (4K) | 다중 레퍼런스, 텍스트 이해, 인물 일관성 | 가격, 프리뷰 상태, 사람 생성 정책 |
| Gemini Nano Banana 2 / 2.1 | 다중 | 약 $0.034–0.067 | 저렴, 빠름 | 질감과 디테일 충실도 |
| OpenAI GPT Image 2 | `image[]` 다중 (최대 수는 출처마다 다름) | 출처마다 큰 차이 | 높은 레퍼런스 충실도 (input fidelity 항상 high로 보고됨) | 사실감, "AI 느낌", 가격 |
| Black Forest Labs FLUX.2 [pro] / [max] | 8–10장 | 약 $0.03–0.07 | 사진 사실감, 색 제어 | 다중 레퍼런스 정합성 |
| ByteDance Seedream 5 | 최대 10장 | 약 $0.01–0.03 | 저렴, 동아시아 에디토리얼 톤 | 약관, 데이터 처리 지역 |

Google Imagen 계열은 2026-08-17 서비스 종료로 보고되어 후보에서 제외한다.
**결정 (2026-11-03, 사용자): 이미지 생성은 OpenAI GPT Image 2 하나로 한다** (ADR-003).
- 역할 분담: **Claude** = 의류 분석, 코디 제안, 품질 심사 (이미지 입력 + 텍스트 출력) / **GPT Image 2** = 모델 레퍼런스, 착장, 커버, 플랫레이 이미지 생성
- 호출 방식: OpenAI Images API (`/v1/images/edits`에 레퍼런스 여러 장을 `image[]`로 전달). `input_fidelity` 파라미터는 GPT Image 2에서 받지 않는다는 보고가 있으니 공식 문서로 확인
- **호출 경로 (2026-11-03, 사용자 결정): ChatGPT 구독 + Codex CLI를 기본으로 한다.** API 키 방식은 대체 경로로 남긴다. 상세는 §2.2
- Phase 0에서 확인할 것: 지원 해상도 (2:3 원본 최소 1344×2016 필요. 1024×1536까지만 지원하면 9:16 사진 폭 1080px에 약 1.05배 확대가 필요), 레퍼런스 최대 장수, 실제 단가
- 위 표의 다른 후보는 GPT Image 2가 Phase 0에서 불합격할 때만 다시 검토한다. `ImageGenerator` 포트는 그대로 두지만 MVP에서는 구현체가 하나다

### 2.2 이미지 생성 호출 경로 — 구독 (Codex CLI) 우선

| 구현체 | 방식 | 과금 | 상태 |
|---|---|---|---|
| `CodexCliImageGenerator` (**기본**) | Mac에 설치되어 ChatGPT 계정으로 로그인된 Codex CLI를 앱이 비대화형으로 실행해 이미지를 만든다 | ChatGPT 구독 한도에서 차감 (추가 결제 없음) | Phase 0 E0에서 가능 여부 검증 |
| `OpenAiApiImageGenerator` (대체) | OpenAI Images API를 직접 호출 | API 사용량만큼 결제 | E0 불합격이나 한도 부족 시 |
| `ManualImageGenerator` (비상) | 앱이 프롬프트와 참고 이미지 묶음을 만들고, 사용자가 ChatGPT에서 생성한 결과를 업로드 | 구독 | 위 둘 다 막혔을 때 |

세 구현체는 모두 같은 `ImageGenerator` 포트를 구현하므로, 설정값 하나(`app.image-generator=codex-cli|openai-api|manual`)로 바꿀 수 있다.

**Codex CLI 방식 설계:**
- **실행 위치**: Codex CLI 로그인 정보가 Mac 사용자 계정에 있으므로 **백엔드는 Docker가 아니라 Mac에서 직접 실행**한다. Docker Compose는 PostgreSQL만 띄운다 (§2 "실행" 항목 변경)
- **호출**: `ProcessBuilder`로 인자 배열을 전달한다 (셸 문자열 금지). 작업마다 새 임시 작업 폴더를 만들고, 거기에 참고 이미지 (모델 레퍼런스, 의류 크롭)와 프롬프트 파일만 복사한 뒤 그 폴더 안에서만 실행한다. Codex는 다른 프로젝트 파일을 볼 수 없다
- **결과 회수**: 작업 폴더에 생성된 이미지 파일을 찾아 크기와 형식을 확인한 뒤 저장소로 옮긴다. 이미지가 없거나 여러 장이면 실패 또는 후보로 처리한다
- **시간 제한**: 분석·코디·심사 등 텍스트 작업 5분, 이미지 생성 6분 (`CodexImageGenerator`). 넘기면 프로세스를 종료하고 TIMEOUT으로 기록한다
- **동시 실행**: 1개 (구독 한도 보호, 계정 동시 사용 문제 방지)
- **한도 소진**: 사용량 한도 오류를 감지하면 작업을 `BLOCKED_QUOTA`로 바꾸고 시도 횟수에서 뺀다. 30분마다 자동으로 다시 시도한다 (`GenerationJob.QUOTA_RECHECK`, 개정 2026-11-05). 크레딧을 사거나 유료 API로 자동 전환하지 않는다
- **비용 기록**: 금액은 0, `cost_source=SUBSCRIPTION`, 이미지 장수는 그대로 센다 (하루 생성 장수 상한에 사용)
- **확인 필요 (E0)**: 공식 문서와 이용약관상 개인 앱에서 Codex CLI를 자동 실행해도 되는지, 참고 이미지 여러 장 입력, 2:3 비율과 해상도 지정, 비대화형 실행 지원, 하루 생성 가능 장수
- **2026-11-04 결정**: 분석, 코디, 품질 심사도 Codex 구독으로 한다 (추가 요금 0). 모델은 분석·코디·심사 `gpt-6-astra`, 이미지 생성 에이전트 `gpt-6-sol` (가벼운 `gpt-6-luna`는 이미지를 저장하지 못함) → [phase0/E1-MODEL-PICK.md](phase0/E1-MODEL-PICK.md). Claude API 어댑터는 같은 포트 뒤에 나중에 추가할 수 있다

### 2.3 휴대폰과 원격 사용 (개정 2026-11-07)

```
[폰 · 텔레그램] ──► Telegram Bot API ◄── long polling (나가는 연결만) ── [집 서버: 당분간 Mac · 나중에 N100]
[집 PC·폰 브라우저] ── http :8080 (같은 와이파이, 앱 비밀번호) ──────────►   앱 + PostgreSQL
                                                                              └ Codex CLI · Chromium · FFmpeg
```
- **밖에서**: 텔레그램 봇에 옷 사진을 보내면 집 서버가 끝까지 만들고 결과(사진 9장 앨범 + 원본 + 릴스)를 보낸다. 자동 모드(기본)와 확인 모드
- **집에서**: 같은 와이파이의 브라우저로 웹 앱 전체 기능 (편집, 사진 고르기, 다운로드). 서버는 컨테이너 안에서 `0.0.0.0`, 개발 Mac에서는 `127.0.0.1`
- 앱 잠금: `APP_PASSWORD` → 30일 HttpOnly 쿠키 (`platform.web.AppLock`)
- 처음 설계의 Tailscale 방식은 선택 사항으로 남는다 ([PHONE-SETUP.md](PHONE-SETUP.md)). 기본 경로는 텔레그램
- 휴대폰은 화면과 메시지만 다룬다. 이미지 생성, 렌더링, 영상 제작은 모두 집 서버에서 한다

### 2.4 이번 변경과 Clean Architecture

구독 방식 이미지 생성, 휴대폰 접속, HEIC 지원 모두 **바깥 계층(adapter, config)만 바꾸고 domain과 application은 바꾸지 않는다.** 설계가 맞게 되어 있는지 확인하는 기준이기도 하다.

| 변경 | 바뀌는 곳 | 안 바뀌는 곳 |
|---|---|---|
| Codex CLI로 이미지 생성 | `generation/adapter/out/ai/CodexCliImageGenerator` 추가, 설정값 | `ImageGenerator` 포트, `GenerateOutfitImage` Use Case, `GeneratedAsset` 도메인 |
| 구독 한도 관리 | `jobs/domain/Budget`에 장수 한도 규칙 추가 (도메인 규칙이므로 도메인에 둔다) | 나머지 모듈 |
| 휴대폰 접속, 잠금 | `platform/web` 보안 필터, 프론트 화면 | 모든 도메인 |
| HEIC 변환 | `wardrobe/adapter/out/image`에 `SipsHeicConverter` | `UploadGarmentImage` Use Case |
| 휴대폰 저장 (공유) | 프론트 | 백엔드 export 모듈 |

## 3. Clean Architecture 적용

### 3.1 계층 규칙

```
adapter.in (web)  ──►  application (use case, port)  ──►  domain
adapter.out (persistence, ai, render, storage)  ──implements──►  application.port.out
config  ──wires──►  전부
```

1. `domain`: 순수 Java (record, sealed interface, enum). Spring, JDBC, Jackson 어노테이션 금지
2. `application`: Use Case 클래스 1개 = 사용자 의도 1개. `@Transactional` 경계는 여기에 둔다. Spring 의존은 `@Service`, `@Transactional`까지만 허용
3. `adapter.in.web`: 컨트롤러, 요청/응답 DTO, 매핑
4. `adapter.out.*`: 포트 구현. 외부 API의 DTO는 어댑터 밖으로 나가지 않는다
5. `config`: 빈 구성, 프로퍼티

**인터페이스를 두는 곳** (교체 가능성이 실제로 있는 경계만):
`GarmentAnalyzer`, `OutfitSuggester`, `ImageGenerator`, `ImageJudge`, `FileStorage`, `HtmlRenderer`, `VideoEncoder`, `SlideTemplate`, `CarouselPackager`, `Clock`.

**저장소 (ADR-002 개정, 2026-11-05)**: application 포트(`*Repository`) + `JdbcClient` 어댑터. 처음 계획한 "Spring Data 인터페이스를 포트로 직접 사용"은 버렸다. 이유: (1) 도메인 클래스에 `@Id`, `@Table` 같은 어노테이션을 넣지 않기 위해 (domain 순수성), (2) 작업 큐는 `FOR UPDATE SKIP LOCKED`, `ON CONFLICT`가 필요해 어차피 SQL을 직접 쓴다. 대가: 저장소마다 매핑 코드가 있다.

**작업 결과의 원자성 (2026-11-05)**: 작업 핸들러는 외부 호출(AI, 렌더러) 뒤 DB 변경을 직접 커밋하지 않고 `JobOutcome.withCommit(...)`으로 넘긴다. 워커가 lease가 아직 유효한지 확인한 같은 트랜잭션 안에서 그 변경, 비용 기록(호출마다 한 줄), 작업 완료를 함께 커밋한다. 파일은 그 전에 새 키로 저장하므로, 커밋이 안 되면 쓰이지 않는 파일만 남고 중복 레코드는 생기지 않는다.

**계층 메모**: domain이 같은 모듈의 `api` enum(`JobType`, `GarmentCategory` 등)을 쓰는 것은 모듈 안 의존이라 허용한다. 스케줄 트리거는 `adapter.in.scheduling`, 작업 핸들러 등록은 `config`. 파일 복사(`WorkArea`), 이미지 색 측정(`ImageColors`), 정규화 좌표(`NormalizedBox`)는 공유 커널(platform)에 둔다.

**작업 종류 (OCP 예외)**: `JobType`은 DB CHECK 제약과 짝을 이루는 닫힌 목록이다. 작업 종류 추가 = enum 값 + 마이그레이션 + `JobHandler` 구현. 종류가 열 개 남짓이고 바뀔 일이 드물어 레지스트리로 일반화하지 않는다.

### 3.1.1 객체지향 설계 규칙

1. **풍부한 도메인 모델**: 상태를 바꾸는 규칙은 엔티티 메서드 안에 둔다 (`outfit.replaceItem()`, `asset.select()`, `lookbook.advanceTo()`). setter를 열어 두고 서비스가 규칙을 대신 검사하는 "빈 껍데기 모델"을 만들지 않는다
2. **캡슐화**: 애그리거트 내부 엔티티 (`GarmentImage`, `OutfitItem`, `LookbookSlide`)는 루트를 통해서만 바꾼다. 컬렉션은 읽기 전용으로 내보낸다
3. **단일 책임 (S)**: Use Case 클래스 1개 = 사용자 의도 1개. 정책은 `OutfitSelectionPolicy`처럼 따로 둔다
4. **개방-폐쇄 (O)**: 새 이미지 생성 방식은 `ImageGenerator` 구현체를 추가하는 것으로 끝나야 한다 (기존 코드 수정 없음). 작업 종류 추가도 `JobHandler` 구현체 추가로 끝난다
5. **리스코프 치환 (L)**: 모든 `ImageGenerator` 구현체는 같은 계약을 지킨다 (결과는 그 실행의 이미지뿐, 실패는 정해진 오류 유형으로만: 일시 오류 / 시간 초과 / 정책 거부 / 한도 소진 / 잘못된 요청(PERMANENT)). 계약 테스트: `CodexImageGeneratorContractTest`
6. **인터페이스 분리 (I)**: 포트는 쓰는 쪽에 맞춰 작게 만든다 (`ImageGenerator`와 `ImageJudge`를 하나로 합치지 않는다)
7. **의존성 역전 (D)**: application은 포트(인터페이스)에만 의존하고, 구현체는 config에서 연결한다
8. **값 객체**: 금액, 색, 크롭 영역, 타임라인처럼 규칙이 있는 값은 `record`로 만들고 생성할 때 검증한다 (예: `ReelTimeline`은 합계가 540프레임이 아니면 만들어지지 않는다)
9. **과도한 추상화 금지**: 바뀔 가능성이 없는 곳에는 인터페이스나 상속을 만들지 않는다

### 3.2 모듈

리뷰 결과, 요청된 8개 모듈을 다음처럼 조정한다.

| 모듈 | 책임 | 변경 사항 |
|---|---|---|
| `wardrobe` | Garment, GarmentImage, 소유 상태, 업로드, 전처리 | `Wardrobe`는 엔티티가 아니라 조회 개념 (OWNED 의류 집합) |
| `analysis` | GarmentAnalysis 생성, 확정 | 요청 그대로 |
| `styling` | StylingRequest, Outfit, OutfitSelectionPolicy | 요청 그대로 |
| `generation` | ModelProfile, 착장 이미지 생성, GeneratedAsset, 재생성 | **Model Profile을 여기로 합침** (생성 외에는 쓰이지 않음. 프로필 재사용 기능이 Phase 6에서 생기면 분리) |
| `quality` | QualityReport, 자동 평가기, 체크리스트 | 요청 그대로 |
| `lookbook` | Lookbook, LookbookSlide, 슬라이드 내용 편집 | 요청 그대로 |
| `export` | 캐러셀/릴스 렌더링, MediaExport, ZIP, 파일 검증 | "Media Export" |
| `jobs` | GenerationJob 큐, 재시도, 멱등성, 비용 원장, 예산 | **새로 추가** (모든 비동기 작업과 비용 통제의 단일 지점) |
| `platform` (shared) | ID, 시간, 금액(`Money`), 저장소 포트, 공통 오류 | 공유 커널. 아주 작게 유지 |

**모듈 의존 방향** (순환 금지, Modulith 테스트로 검증):

```
wardrobe ◄── analysis ◄── styling ◄── generation ◄── lookbook ◄── export
    ▲            ▲           ▲            ▲             ▲           ▲
    └────────────┴───────────┴── jobs ────┴─────────────┴───────────┘
quality ◄── generation, export  (quality는 평가 대상을 ID와 이미지 경로로만 받음)
모든 모듈 ──► platform
```

- **순환 방지 규칙 (generation ↔ quality)**: `EVALUATE_ASSET` 작업은 generation이 처리하고(`AssetReview`), 그 안에서 `quality.api.Quality.evaluate(EvaluationInput)`를 부른다. 필요한 모든 값(이미지 경로, 레퍼런스, 디테일 목록)을 입력으로 넘기므로 quality는 generation을 전혀 import하지 않는다 (의존 방향 generation → quality 하나뿐)
- `jobs`는 다른 기능 모듈을 import하지 않는다. 각 모듈이 `JobHandler` SPI 구현을 등록한다. 핸들러는 `handle`과 함께 `abandoned`(작업이 결과 없이 끝났을 때 대상을 진행 중 상태에서 꺼냄)를 구현한다
- 색 계산 (Lab 변환, CIEDE2000, k-means)은 순수 함수이고 analysis와 quality가 함께 쓰므로 `platform.color`에 둔다

- 다른 모듈의 `domain`과 `application`에 직접 접근하지 않는다. 각 모듈의 공개 API(`<module>/api` 패키지의 Facade + DTO)만 쓴다
- 상태 변화 알림은 Spring 애플리케이션 이벤트를 쓴다 (예: `AssetGenerated` → quality 평가 작업 등록). Modulith의 이벤트 발행 로그(`event_publication`)로 유실을 막는다

### 3.3 백엔드 패키지 구조 (실제, 2026-11-07)

> 다이어그램: [UML.md](UML.md). 모듈 안은 `api` / `domain` / `application`(+`port`) / `adapter.in` / `adapter.out` / `config`.

```
com.aifashion
├── platform/   (공유 커널, OPEN) DomainException · Ids(UUIDv7) · Money · Hashes
│   ├── storage/  FileStorage(port) · LocalFileStorage · StorageKey · WorkArea(작업 폴더)
│   ├── color/    Rgb · Lab · ColorSpace · DeltaE(CIEDE2000) · DominantColor(k-means)
│   ├── image/    NormalizedBox · ImageColors
│   ├── codex/    CodexCli(계정당 1회 실행, 잠자기 방지) · CodexUsage(한도 %) · CodexRequest/Result/Failure
│   ├── web/      GlobalExceptionHandler(RFC 9457) · AppLock · AuthController · SpaController · OpenApiConfig
│   └── time/     Clock · SchedulingConfig
├── jobs/        api: Jobs · JobHandler(SPI) · JobRequest · JobInput · JobOutcome(attempts + commit) · AttemptRecord
│                domain: GenerationJob · Budget · RetryPolicy · Spending
│                application: JobsService · JobWorker · LeaseReaper · BudgetGuard   adapter.in.scheduling: JobScheduler
├── wardrobe/    domain: Garment · GarmentImage · CropBox   application: WardrobeService, port ImagePreprocessor
│                adapter.out: JavaImagePreprocessor(HEIC는 OS 도구) · JdbcGarmentRepository
├── analysis/    domain: GarmentAnalysis · Detection   application: AnalysisService · AnalysisJobs, port GarmentAnalyzer
│                adapter.out.ai: CodexGarmentAnalyzer
├── lookbook/    domain: Lookbook(L1 전이표)   application: LookbookService
├── styling/     domain: StylingRequest · Outfit · OutfitDraft · OutfitItem · SuggestedItem · OutfitSelectionPolicy(P1–P8) · WardrobeCapacity
│                application: StylingService · StylingJobs, port OutfitSuggester   adapter.out.ai: CodexOutfitSuggester   api: OutfitRevised(이벤트)
├── generation/  domain: ModelProfile · AppearanceSpec · GeneratedAsset · AssetSelection(GA1) · PromptBuilder · PromptSpec
│                application: ModelSelection · LookGeneration · ImageGenerationJobs · AssetReview · AssetChoice · StaleAssets · GenerationQueries
│                port ImageGenerator   adapter.out.ai: CodexImageGenerator   config: GenerationJobHandlers   api: Generation · GenerationCommands
├── quality/     domain: VerdictPolicy(qg-1.0) · JudgeReading   application: QualityService, port ImageJudge   adapter.out.ai: CodexImageJudge
├── export/      domain: SlideComposer · Slide · MediaExport · ReelTimeline(540) · ExportGate · VideoProbe
│                application: SlideComposition · MediaExports · CarouselJob · ReelJob · ExportRendering
│                ports: HtmlRenderer · SlideTemplate · CarouselPackager · VideoEncoder
│                adapter.out: PlaywrightHtmlRenderer · MustacheSlideTemplate · JavaCarouselPackager · FfmpegVideoEncoder
└── messenger/   domain: BotSession · Autopilot · Action · LookbookSnapshot   application: MessengerService(라우터) · LookbookChat · SizeChartChat · ExplainerChat · TelegramInbox, ports MessengerGateway · BotSessionRepository
                 adapter.in.scheduling: TelegramPoller   adapter.out: TelegramClient · JdbcBotSessionRepository
```

템플릿 엔진: HTML 템플릿은 **백엔드 리소스** (`render/slide.mustache`, `slide.css`, 셀프 호스팅 폰트)로 두고 Mustache(로직 없음)로 채운다. 같은 템플릿을 프론트 미리보기에서도 쓰기 위해 `GET /api/v1/lookbooks/{id}/slides/{slideId}/preview.html`로 렌더링된 HTML을 iframe으로 보여준다. **미리보기와 최종 출력이 같은 HTML**이다 (불일치 방지).

### 3.4 프론트엔드 구조

```
web/src
├── app/           router, query client, layout
├── api/           fetch 래퍼, 생성된 타입 (OpenAPI → openapi-typescript)
├── features/
│   ├── dashboard/  wardrobe/  new-lookbook/  analysis-review/
│   ├── styling/    generation-progress/  lookbook-editor/  results/  history/
├── components/    Button, ColorChip, StepBar, ImageCompare, CostBadge, QualityBadge
└── styles/        tokens.css (색, 간격, 폰트)
```

## 4. API 명세 초안 (REST, `/api/v1`)

공통: JSON, 오류는 RFC 9457 `application/problem+json`, ID는 UUIDv7, 비동기 작업은 `202 Accepted` + `Job` 반환. 유료 작업 요청은 `Idempotency-Key` 헤더 필수.

### Wardrobe
| Method | Path | 설명 |
|---|---|---|
| POST | `/garments` (multipart: file, ownership) | 업로드와 전처리 → `Garment` (status=DRAFT) |
| GET | `/garments?ownership=&category=&q=` | 옷장 목록 |
| GET/PATCH | `/garments/{id}` | 조회, 이름/상태/메모 수정 |
| POST | `/garments/{id}/images` | 이미지 추가 |
| PUT | `/garments/{id}/images/{imageId}/crop` | 의류 크롭 확정 (새 버전 이미지 생성) |
| POST | `/garments/{id}/archive` | 보관 |

### Analysis
| POST | `/garments/{id}/analyses` | 분석 작업 등록 → `202 Job` |
| GET | `/garments/{id}/analyses/latest` | 최신 분석 |
| PUT | `/analyses/{id}` | 사용자 수정 (DRAFT일 때만) |
| POST | `/analyses/{id}/confirm` | 확정 |

### Lookbook & Styling
| POST | `/lookbooks` `{anchorGarmentId, mode, modelGender, stylePreset, includeWishlist, notes}` | 룩북과 StylingRequest 생성 |
| GET | `/lookbooks?status=` / `/lookbooks/{id}` | 목록 / 상세 (현재 단계, 비용 포함) |
| POST | `/lookbooks/{id}/outfit-suggestions` | 코디 6안 제안 작업 → `202 Job` |
| GET | `/lookbooks/{id}/outfits` | 코디 목록 |
| PATCH | `/outfits/{id}` | 문구 수정, 아이템 교체 (정책 재검증) |
| POST | `/outfits/{id}/resuggest` | 1개 다시 제안 |
| GET | `/lookbooks/{id}/generation-estimate` | 예상 비용과 예산 판정 |
| POST | `/lookbooks/{id}/outfits/approve` | 코디 확정 (예산 판정 결과 포함) |

### Generation
| POST | `/lookbooks/{id}/model-profiles` | 모델 레퍼런스 생성 → `202 Job` |
| POST | `/model-profiles/{id}/approve` | 모델 확정 |
| POST | `/lookbooks/{id}/generate` `{targets: [outfitIds] \| "ALL", includeCover, includeFlatlays}` | 착장 이미지 일괄 생성 |
| GET | `/lookbooks/{id}/assets?kind=&outfitId=` | 후보 이미지와 품질 리포트 |
| POST | `/assets/{id}/select` | 후보 선택 |
| POST | `/assets/{id}/regenerate` `{instruction?}` | 1장 재생성 → `202 Job` |
| POST | `/assets/{id}/human-review` `{checklist, verdict}` | 육안 검수 결과 기록 |

### Lookbook editing & Export
| POST | `/lookbooks/{id}/slides/compose` | 선택된 에셋으로 9개 슬라이드 구성 |
| GET | `/lookbooks/{id}/slides` | 슬라이드 목록 |
| PATCH | `/slides/{id}` `{content, crop, templateVariant}` | 편집 (비용 0) |
| GET | `/slides/{id}/preview.html` | 미리보기 HTML |
| POST | `/lookbooks/{id}/exports` `{kind: CAROUSEL\|REEL, preset}` | 렌더링 작업 → `202 Job` |
| GET | `/exports/{id}` | 상태, ffprobe/검증 결과 |
| GET | `/exports/{id}/files/{name}` · `/exports/{id}/download.zip` | 다운로드 |

### Jobs & Cost
| GET | `/jobs/{id}` · `/jobs?lookbookId=&status=` | 진행 상태 (폴링) |
| POST | `/jobs/{id}/cancel` | 취소. 재시도 API는 따로 없다: 실패하거나 취소된 작업은 같은 요청을 다시 하면 그 작업이 다시 돈다 (2026-11-27) |
| GET | `/costs/summary?period=day\|month` | 사용 금액과 남은 예산 |

## 5. 보안

| 위협 | 대책 |
|---|---|
| API 키 유출 | `.env` (git 제외) → 컨테이너 환경 변수. 로그 마스킹. 프론트에는 절대 전달하지 않음 |
| 외부 접근 | 인터넷에 포트를 열지 않는다. 밖에서는 텔레그램 봇만 (나가는 연결, **허용 chat id 목록**), 집에서는 같은 와이파이 + 앱 비밀번호 (HttpOnly 쿠키, HTTPS일 때 Secure). 봇 토큰은 `.env`, 로그·예외에 남기지 않음 (§2.3) |
| Codex CLI 실행 | 작업마다 새 임시 폴더에서만 실행하고, 참고 이미지와 프롬프트 외 파일은 넣지 않음. 인자 배열로만 실행. 시간 제한 5분 (이미지 6분) |
| 악성 업로드 | 확장자가 아니라 매직 바이트로 형식 확인, 크기 20MB와 픽셀 수 64MP 제한 (decompression bomb), 디코드 후 다시 인코딩해 저장 (원본 바이트를 그대로 렌더러에 넣지 않음) |
| 메타데이터 | 입력의 EXIF와 GPS 제거. 원본은 분석 재현을 위해 `originals/`에 따로 보관 (로컬 전용) |
| SSRF | MVP에서는 URL 가져오기 없음. Phase 5에서 넣으면 https만, DNS 해석 후 사설/링크로컬/메타데이터 IP 차단, 리다이렉트 재검증, 5MB 이하, 타임아웃 |
| 템플릿 주입 | 사용자 텍스트는 Mustache 이스케이프. Chromium은 `file://` 접근과 외부 네트워크를 막고 (route 차단), 자체 폰트와 에셋만 허용 |
| 명령 주입 | FFmpeg는 인자 배열로만 실행. 파일 이름은 서버가 만든 UUID만 사용 |
| 비용 폭주 | `jobs` 모듈의 예산 판정, 시도 상한, 동시 실행 상한 (IMAGE-PIPELINE.md §8) |
| 공급자 데이터 정책 | 업로드 이미지가 학습에 쓰이는지 공급자별 약관을 확인하고 ADR에 기록 |

## 6. ADR 목록 (초안 → `docs/adr/`에 개별 파일로 작성)

| ADR | 제목 | 상태 |
|---|---|---|
| 001 | 모듈형 모놀리스 + Spring Modulith | 채택 (verify 테스트) |
| 002 | ~~Spring Data JDBC~~ → `JdbcClient` + application 포트 (2026-11-05 개정, §3.1) | 채택 |
| 003 | 이미지 생성 모델: OpenAI GPT Image 2 (Codex 구독, edit 방식) | 채택 (E0, 실제 룩북 검증) |
| 004 | Sharp 제외, Java 이미지 처리 (HEIC: macOS sips / Linux heif-convert) | 채택 |
| 005 | DB 기반 작업 큐 (브로커 없음), 결과는 lease 확인과 한 트랜잭션으로 반영 | 채택 |
| 006 | 원본 2:3 (1024×1536 고정)에서 4:5 분할형과 9:16 테두리형 | 채택 (발밑 여백 지시 + K1 검사) |
| 007 | 미리보기와 최종 출력에 같은 서버 렌더링 HTML 사용 | 채택 |
| 008 | Java 25 LTS | 채택 |
| 009 | 텔레그램 봇으로 원격 요청·결과 전달 (Autopilot은 순수 도메인) | 채택 (2026-11-07) |
| 010 | 운영 서버: N100 미니PC + Ubuntu + Docker Compose | 채택 (2026-11-07), 구매 전까지 Mac에서 운영 (2026-11-09) |
