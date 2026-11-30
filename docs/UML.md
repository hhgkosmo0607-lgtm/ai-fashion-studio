# UML — AI Fashion Studio

> 2026-11-07 · 실제 코드 기준 (`backend/src/main/java/com/aifashion`). 다이어그램은 Mermaid (GitHub, VS Code, IntelliJ에서 바로 보임).
> 모듈 의존은 Spring Modulith `ApplicationModules.verify()`, 계층 규칙은 ArchUnit (`ArchitectureTests`)이 테스트로 강제한다.
> Spring Modulith가 그리는 모듈도(PlantUML)는 `docs/uml/modules/` (테스트 `ModularityTests.writeModuleDiagrams`가 생성).

## 1. 시스템 구성 (배포)

```mermaid
flowchart LR
  subgraph Phone["폰 (밖)"]
    TG["텔레그램 앱"]
  end
  subgraph Home["집 서버 · N100 미니PC · Ubuntu (Docker Compose)"]
    APP["앱 서버<br/>Spring Boot 4 · Java 25<br/>웹 화면(React) 포함"]
    PG[("PostgreSQL 17")]
    FILES[("파일 저장소<br/>/data/storage")]
    CODEX["Codex CLI<br/>(ChatGPT Plus 로그인)"]
    CHROME["Chromium<br/>(Playwright)"]
    FF["FFmpeg / ffprobe"]
  end
  subgraph Cloud["인터넷"]
    TGAPI["Telegram Bot API"]
    OAI["OpenAI<br/>GPT Image 2 · gpt-6-astra/sol"]
  end
  BROWSER["집 PC·폰 브라우저<br/>(같은 와이파이)"]

  TG <--> TGAPI
  APP -- "long polling (나가는 연결만)" --> TGAPI
  APP --> PG
  APP --> FILES
  APP -- "프로세스 실행" --> CODEX --> OAI
  APP -- "렌더" --> CHROME
  APP -- "인코딩" --> FF
  BROWSER -- "http :8080 + 앱 비밀번호" --> APP
```

## 2. 모듈 의존 (Spring Modulith)

화살표 = "의 `api` 패키지를 사용". 순환 없음. `jobs`는 어떤 기능 모듈도 모른다 (JobHandler SPI). `platform`은 모두가 쓰는 공유 커널 (OPEN).

```mermaid
flowchart TD
  messenger --> wardrobe & analysis & lookbook & styling & generation & export & jobs
  export --> generation & styling & analysis & lookbook & wardrobe & jobs
  generation --> quality & styling & analysis & lookbook & wardrobe & jobs
  styling --> lookbook & analysis & wardrobe & jobs
  analysis --> wardrobe & jobs
  lookbook --> wardrobe
  quality --> jobs
  platform(["platform (공유 커널)<br/>ids · money · storage · color · image · codex · web"])
```

이벤트 (Modulith 이벤트, 커밋 뒤 비동기 전달):

| 이벤트 | 발행 | 구독 | 효과 |
|---|---|---|---|
| `GarmentUploaded` | wardrobe | analysis | 분석 작업 등록 |
| `OutfitRevised` | styling | generation | 예전 revision 사진 stale + 선택 해제 (O2) |
| `SizeChartRead` | analysis | messenger | 사이즈표를 보낸 채팅에 결과 알림 (저장됨 / 사이즈 고르기 / 확인 필요) |

## 3. 계층 (모듈 하나의 모양)

```mermaid
flowchart LR
  subgraph adapter_in["adapter.in"]
    WEB["web (REST 컨트롤러)"]
    SCH["scheduling (@Scheduled 트리거)"]
  end
  subgraph application
    UC["Use Case 서비스<br/>(의도 1개 = 클래스 1개)"]
    JOB["JobHandler 구현<br/>(외부 호출 → 결과 + commit)"]
    PORT[["port (인터페이스)"]]
  end
  subgraph domain
    AGG["애그리거트 · 값 객체 · 정책<br/>(순수 Java)"]
  end
  subgraph adapter_out["adapter.out"]
    DB["persistence (JdbcClient)"]
    AI["ai (Codex CLI)"]
    R["render · video · files"]
  end
  CFG["config (빈 연결)"]
  WEB --> UC
  SCH --> UC
  UC --> AGG
  JOB --> AGG
  UC --> PORT
  JOB --> PORT
  DB -. implements .-> PORT
  AI -. implements .-> PORT
  R -. implements .-> PORT
  CFG -. wires .-> JOB
```

## 4. 도메인 클래스

### 4.1 jobs

```mermaid
classDiagram
  class GenerationJob {
    UUID id
    JobType type
    String idempotencyKey
    JobStatus status
    int attemptCount
    int maxAttempts
    Instant nextRunAt
    String lockedBy
    Instant lockedUntil
    Money estimatedCost
    Money actualCost
    JobInput input
    +queue(...)$ GenerationJob
    +start(workerId, lease, now)
    +succeed(cost, now)
    +fail(kind, code, msg, cost, retry, now)
    +expireLease(now)
    +blockForBudget(reason, now)
    +quotaWaitOver(now) bool
    +resume(now)
    +cancel(now)
  }
  class Budget {
    Money daily
    Money monthly
    Money perLookbook
    +decide(estimate, spending, forLookbook) BudgetDecision
  }
  class BudgetDecision { <<sealed>> }
  class Allow
  class Block { String reasonCode }
  class RetryPolicy { Duration base; Duration max; +backoff(n) Duration }
  class Spending { <<record>> today, thisMonth, lookbook, reserved, lookbookReserved }
  class JobOutcome { <<sealed, api>> attempts; commit; +withCommit(r) }
  class JobHandler { <<interface, api SPI>> +type() JobType; +handle(JobContext) JobOutcome }
  BudgetDecision <|-- Allow
  BudgetDecision <|-- Block
  Budget ..> Spending
  Budget ..> BudgetDecision
  GenerationJob ..> RetryPolicy
  JobHandler ..> JobOutcome
```

### 4.2 wardrobe · analysis · lookbook

```mermaid
classDiagram
  class Garment {
    UUID id
    String displayName
    OwnershipStatus ownership
    GarmentCategory category
    GarmentStatus status
    +upload(...)$ Garment
    +crop(parentId, box, stored, now) GarmentImage
    +attachSizeChart(stored, now) GarmentImage
    +activate(category, now)
    +rename / changeOwnership / archive
    +primaryImage() GarmentImage
  }
  class GarmentImage { <<record>> id, kind(ORIGINAL·NORMALIZED·GARMENT_CROP·SIZE_CHART), version, parentId, storageKey, sha256, cropBox, primary }
  class CropBox { <<record>> x0, y0, x1, y1 }
  class GarmentAnalysis {
    UUID id
    UUID garmentId
    int analysisVersion
    AnalysisStatus status
    GarmentAttributes attributes
    Detection detection
    +pending(...)$
    +complete(...)
    +edit(attrs) / confirm() / supersede() / fail()
    +correctionOf(confirmed, ...)$
  }
  class GarmentAttributes { <<record, api>> category, subtype, colors, material, pattern, fit, length, details }
  class Detection { <<record>> garmentBox: NormalizedBox, faceBoxes, measuredHex }
  class SizeChart {
    UUID id
    UUID garmentId
    SizeChartStatus status
    List~SizeRow~ rows
    String ownedSize
    List~String~ warnings
    +pending(...)$
    +complete(rows, warnings, ...)
    +chooseSize(label) / confirm(rows, owned) / supersede() / fail()
    +owned() SizeRow
  }
  class SizeRow { <<record>> label, Map~Measurement, cm~ (너비는 단면) }
  class SizeChartReading { <<record>> unit, columns(measurement, basis), rows, unreadable +normalize() }
  class SizeChartCheck { <<pure>> +warnings(rows, ownedSize, category, unreadable) S1–S6 }
  class Lookbook {
    UUID id
    UUID anchorGarmentId
    LookbookStatus status
    StylePreset stylePreset
    GenderMode genderMode
    +start(...)$
    +advanceTo(target, now)
  }
  Garment "1" *-- "1..*" GarmentImage
  GarmentImage --> CropBox
  GarmentAnalysis --> GarmentAttributes
  GarmentAnalysis --> Detection
  GarmentAnalysis ..> Garment : garmentId
  SizeChart --> SizeRow
  SizeChart ..> Garment : garmentId
  SizeChartReading ..> SizeRow : normalize
  SizeChartCheck ..> SizeRow
  Lookbook ..> Garment : anchorGarmentId
```

### 4.3 styling

```mermaid
classDiagram
  class StylingRequest {
    UUID id
    UUID lookbookId
    int revision
    StylingMode mode
    Status status
    boolean active
    +open(...)$
    +accept(drafts, notice, ids, now)
    +revise(position, draft, now) Outfit
    +approve(position, now)
    +allApproved() bool
    +retire(now)
  }
  class Outfit {
    UUID id
    OutfitDraft content
    OutfitStatus status
    int revision
    boolean assetsStale
  }
  class OutfitDraft { <<record>> position, titleKo, titleEn, concept, modelSlot, items, palette, rationale }
  class OutfitItem { <<record>> slot, garmentId | suggestion, anchor }
  class SuggestedItem { <<record>> descriptionKo/En, colorNameKo, hex, material (브랜드·가격 필드 없음) }
  class OutfitSelectionPolicy { +validate(drafts, wardrobe, mode, anchor, wishlist) List~SelectionViolation~ (P1–P8, 내 옷장 모드 LAYERING_TOO_TIGHT) }
  class LayeringCheck { <<pure>> +check(items, wardrobe) List~LayeringNote~ layering-v1 }
  class LayeringNote { <<record>> innerGarmentId, outerGarmentId, verdict OK·TIGHT·NO, reasons, notes }
  class Thickness { <<enum>> THIN, MEDIUM, THICK +of(slot, texts) }
  class WardrobeCapacity { +check(wardrobe, anchor, wishlist) Result }
  class WardrobeSnapshot { <<record>> entries }
  StylingRequest "1" *-- "0..6" Outfit
  Outfit --> OutfitDraft
  OutfitDraft "1" *-- "*" OutfitItem
  OutfitItem --> SuggestedItem
  OutfitSelectionPolicy ..> WardrobeSnapshot
  OutfitSelectionPolicy ..> LayeringCheck
  LayeringCheck ..> WardrobeSnapshot : Entry.fit (산 사이즈 치수, 두께)
  LayeringCheck --> LayeringNote
  LayeringCheck ..> Thickness
  WardrobeCapacity ..> WardrobeSnapshot
```

### 4.4 generation · quality

```mermaid
classDiagram
  class ModelProfile {
    UUID id
    Slot slot
    AppearanceSpec appearance
    Status status
    UUID referenceAssetId
    +draft(...)$
    +startGenerating(now)
    +approve(assetId, now)
    +requireApproved()
  }
  class AppearanceSpec { <<record>> presentation, age, hair, build, features (금지어 검증 M3) }
  class GeneratedAsset {
    UUID id
    AssetKind kind
    UUID outfitId
    Integer outfitRevision
    AssetStatus status
    AutoVerdict autoVerdict
    boolean stale
    PromptSpec promptSpec
    +select / deselect / reject
    +recordVerdict(v, now)
    +claimAutoRegeneration(now) bool
    +markStaleIfOlderThan(rev, now) bool
  }
  class AssetSelection { <<domain service>> +choose(chosen, all, now)$; +sameSlot(a, b)$ }
  class PromptBuilder { +modelReference(...) ; +outfit(...) ; +cover(...) ; +sceneFor(scenes, n)$ }
  class PromptSpec { <<record>> templateId, version, text, references, model; +hash() }
  class VerdictPolicy { +decide(reading, deltaE, fullBody) Outcome }
  class JudgeReading { <<record>> anchorBox, personBox, detailChecks, scores, textInImage, fixHints }
  ModelProfile --> AppearanceSpec
  GeneratedAsset --> PromptSpec
  AssetSelection ..> GeneratedAsset
  PromptBuilder ..> PromptSpec
  VerdictPolicy ..> JudgeReading
```

### 4.5 export

```mermaid
classDiagram
  class SlideComposer { +compose(deck, ids, now) List~Slide~ }
  class Slide {
    <<record>>
    UUID id
    SlideFormat format
    int position
    SlideType type
    UUID assetId
    double cropX
    double cropY
    Map content
    +editText(edits, now) Slide
    +withCrop(x, y, now) Slide
    +renderHash(v) String
  }
  class MediaExport {
    UUID id
    Kind kind
    Status status
    List~File~ files
    +queue(...)$
    +start / finish / fail
  }
  class ReelTimeline { <<record>> sceneFrames, crossfadeFrames, fps; 합계 540 검증 }
  class ExportGate { +checkSlideJpeg(...) ; +checkReel(VideoProbe) }
  SlideComposer ..> Slide
  ExportGate ..> MediaExport
```

### 4.6 messenger

```mermaid
classDiagram
  class BotSession {
    UUID id
    long chatId
    UUID lookbookId
    UUID garmentId
    Mode mode
    Stage stage
    String notes
    String lastNotice
    String pendingQuestion
    int analysisRetries
    boolean finalApproved
    Set~DeliveredPart~ deliveredParts
    String failure
    long version
    +start(chatId, lookbookId, garmentId, mode, notes, now)$
    +advanceTo(Stage) / notice(key) / ask(key) / answer()
    +approveFinal() / retriedAnalysis() / fail(reason) / cancel()
    +deliver() / delivered(part) / hasDelivered(part)
  }
  class DeliveredPart { <<enum>> ALBUM, FILES, VIDEO }
  class Stage { <<enum>> ANALYZING, STYLING, MODEL, GENERATING, REVIEW, RENDERING, DELIVERED, FAILED, CANCELLED }
  class Mode { <<enum>> AUTO, CONFIRM }
  class Autopilot { +decide(session, snapshot) Action }
  class LookbookSnapshot { <<record>> 분석·코디·모델(Model)·룩(Look)·export·작업 상태 }
  class Action { <<sealed>> Wait, ConfirmAnalysis, Reanalyze, StartStyling, ApproveOutfits, StartModel, ApproveModel, GenerateLooks, SelectAsset, Compose, RequestExport, Deliver, Ask, Notify, Fail }
  class MessengerService { 라우터: +onIncoming(Incoming) / tick() → 대화별로 넘김 }
  class LookbookChat { +start(photo) / button / status / cancel / tick() / deliver }
  class ExplainerChat { +start / startWithPhoto / button / tick() }
  class TelegramInbox { +pollOnce(wait): 받기 → 처리 → offset 저장 }
  class SizeChartChat { +keep(옷장) / read(사이즈 M) / button(size:id:label) / on(SizeChartRead) }
  class PhotoIntent { <<record>> LOOKBOOK · SIZE_CHART · CLOSET, ownedSize, note }
  class ChatMemory { <<port>> lastGarment, rememberGarment, rememberSizeChart, chatOfSizeChart }
  class BotSessionRepository { <<port>> insert, update, active, activeForChat, mode, offset }
  class MessengerGateway { <<port>> poll, sendText, sendPhotos, sendDocuments, sendVideo, download, answerButton }
  class TelegramPoller { <<adapter.in>> 백그라운드 반복, 텔레그램 오류 시 쉬었다 재시도 }
  class TelegramClient { <<adapter.out>> Bot API over java.net.http }
  class JdbcBotSessionRepository { <<adapter.out>> bot_sessions, bot_chats, bot_state }
  BotSession --> DeliveredPart
  BotSession --> Stage
  BotSession --> Mode
  Autopilot ..> BotSession
  Autopilot ..> LookbookSnapshot
  Autopilot ..> Action
  MessengerService --> LookbookChat
  MessengerService --> SizeChartChat
  MessengerService --> ExplainerChat
  MessengerService ..> PhotoIntent
  LookbookChat --> Autopilot
  LookbookChat --> BotSessionRepository
  LookbookChat --> MessengerGateway
  SizeChartChat --> ChatMemory
  TelegramInbox --> MessengerService
  TelegramInbox --> BotSessionRepository
  TelegramPoller --> TelegramInbox
  TelegramClient ..|> MessengerGateway
  JdbcBotSessionRepository ..|> BotSessionRepository
```

- 확인 모드: 모든 코디에 사진이 골라져도 `finalApproved`가 거짓이면 미리보기와 [이대로 완성] [n번 다시]를 묻는다
- 전달: 앨범, 원본 파일, 영상을 차례로 보내고 단계마다 `deliveredParts`를 저장해서, 중간에 실패하면 남은 것만 다시 보낸다
- 일시 오류 (텔레그램 재시도 가능 오류, 낙관적 잠금, 일시 DB 오류)는 세션을 그대로 두고 다음 tick에 다시 한다

## 5. 상태도

### 5.1 Lookbook (L1)

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> STYLING
  DRAFT --> ANALYZING
  ANALYZING --> STYLING
  STYLING --> OUTFITS_APPROVED
  OUTFITS_APPROVED --> MODEL_READY
  OUTFITS_APPROVED --> STYLING
  MODEL_READY --> GENERATING
  MODEL_READY --> STYLING
  GENERATING --> REVIEW
  REVIEW --> COMPOSED
  REVIEW --> GENERATING : 다시 만들기
  REVIEW --> STYLING : 코디 수정
  COMPOSED --> EXPORTED
  COMPOSED --> GENERATING
  COMPOSED --> REVIEW
  EXPORTED --> COMPOSED
  EXPORTED --> GENERATING
```

### 5.2 GenerationJob

```mermaid
stateDiagram-v2
  [*] --> QUEUED
  QUEUED --> RUNNING : start (attempt+1, lease)
  QUEUED --> BLOCKED_BUDGET : 예산 초과 예상
  RUNNING --> SUCCEEDED : succeed (+commit)
  RUNNING --> QUEUED : 일시 오류·시간 초과 (시도 남음, backoff) / lease 만료
  RUNNING --> FAILED : 정책 거부·잘못된 요청 / 시도 소진
  RUNNING --> BLOCKED_QUOTA : 구독 한도 (시도 환불)
  BLOCKED_QUOTA --> QUEUED : 30분 뒤 자동 재개 / resume
  BLOCKED_BUDGET --> QUEUED : resume
  QUEUED --> CANCELLED
  BLOCKED_BUDGET --> CANCELLED
  BLOCKED_QUOTA --> CANCELLED
```

### 5.3 GarmentAnalysis · GeneratedAsset · MediaExport

```mermaid
stateDiagram-v2
  state GarmentAnalysis {
    [*] --> PENDING
    PENDING --> DRAFT : complete
    PENDING --> FAILED
    DRAFT --> CONFIRMED : confirm
    CONFIRMED --> SUPERSEDED : 새 확정 / 수정본
  }
  state GeneratedAsset {
    [*] --> CANDIDATE
    CANDIDATE --> SELECTED : 선택 (자동: PASS만)
    SELECTED --> CANDIDATE : 다른 사진 선택 / stale
    CANDIDATE --> REJECTED
  }
  state MediaExport {
    [*] --> QUEUED
    QUEUED --> RENDERING
    RENDERING --> READY
    RENDERING --> FAILED
  }
```

## 6. 시퀀스

### 6.1 작업 워커: 결과를 원자적으로 반영

```mermaid
sequenceDiagram
  participant W as JobWorker
  participant DB as PostgreSQL
  participant H as JobHandler (예: ImageGenerationJobs)
  participant X as 외부 (Codex · Chromium · FFmpeg)
  W->>DB: tx1: SELECT … FOR UPDATE SKIP LOCKED, 예산 확인, start (lease)
  W->>H: handle(context)  — 트랜잭션 없음
  H->>X: 이미지 생성 (1–3분)
  H->>H: 파일을 새 키로 저장
  H-->>W: JobOutcome(attempts, commit)
  W->>DB: tx2: job이 아직 이 시도의 것인가? (RUNNING, attempt 같음)
  alt 그렇다
    W->>DB: commit() (asset INSERT, 검사 작업 등록) + 비용 기록(호출마다) + succeed
  else lease 만료로 이미 넘어감
    W->>DB: 비용 기록만, 결과는 버림
  end
```

### 6.2 룩북 한 권 (사진 생성 부분)

```mermaid
sequenceDiagram
  actor U as 사용자 (웹 또는 봇)
  participant M as ModelSelection
  participant L as LookGeneration
  participant Q as Job queue
  participant G as ImageGenerationJobs
  participant R as AssetReview
  participant QA as Quality (Codex 심사 + ΔE)
  U->>M: startModel
  M->>Q: GENERATE_MODEL_REF ×2
  Q->>G: modelReference → 후보 사진
  U->>M: approveModel(후보)
  U->>L: generateLooks
  L->>Q: GENERATE_OUTFIT_IMAGE ×6, GENERATE_COVER
  Q->>G: look / cover (edit 방식, 모델 + 옷 사진)
  G->>Q: EVALUATE_ASSET
  Q->>R: evaluate
  R->>QA: evaluate(image, references)
  QA-->>R: PASS / WARN / FAIL + 점수
  alt PASS, 아직 선택 없음
    R->>R: 자동 선택
  else FAIL, 자동 재생성 전
    R->>Q: GENERATE_OUTFIT_IMAGE (수정 지시 포함) 1회
  end
  R->>R: 모두 검사 끝 → Lookbook REVIEW
```

### 6.3 텔레그램 봇

```mermaid
sequenceDiagram
  actor P as 폰 (텔레그램)
  participant T as Telegram API
  participant Poll as TelegramPoller
  participant S as MessengerService
  participant A as Autopilot
  participant Mods as 모듈 API들
  P->>T: 옷 사진 + 캡션
  Poll->>T: getUpdates (long poll)
  T-->>Poll: Incoming(photo)
  Poll->>S: onIncoming
  S->>Mods: uploadCapture → Lookbooks.create
  S->>T: "접수했어요"
  loop 10초마다 tick
    S->>Mods: 상태 읽기 → LookbookSnapshot
    S->>A: decide(session, snapshot)
    A-->>S: Action (예: ApproveOutfits / Notify / Ask / Wait)
    S->>Mods: 행동 실행
  end
  S->>Mods: ExportCommands.file (JPG ×9, MP4)
  S->>T: 앨범 + 원본 파일 + 릴스
  T-->>P: 결과 도착
```

## 7. ERD

```mermaid
erDiagram
  garments ||--o{ garment_images : has
  garments ||--o{ garment_analyses : "analyzed by"
  garments ||--o{ lookbooks : "anchor of"
  lookbooks ||--o{ styling_requests : has
  styling_requests ||--o{ outfits : proposes
  outfits ||--o{ outfit_items : contains
  outfit_items }o--o| garments : uses
  lookbooks ||--o{ model_profiles : has
  lookbooks ||--o{ generated_assets : has
  outfits ||--o{ generated_assets : "pictured in"
  model_profiles ||--o{ generated_assets : candidates
  generated_assets ||--o{ quality_reports : "reviewed by"
  lookbooks ||--o{ lookbook_slides : has
  lookbooks ||--o{ media_exports : has
  generation_jobs ||--o{ generation_attempts : "ledger (call_no)"
  lookbooks ||--o{ bot_sessions : "requested via"
  garments ||--o{ size_charts : "measured by"
  size_charts ||--o| bot_size_requests : "asked from chat"
  garments ||--o{ bot_chat_garments : "last sent"

  garments { uuid id PK; text ownership; text category; text status }
  garment_images { uuid id PK; uuid garment_id FK; text kind; int image_version; bool is_primary }
  garment_analyses { uuid id PK; uuid garment_id FK; text status; jsonb attributes; jsonb detection }
  lookbooks { uuid id PK; uuid anchor_garment_id FK; text status; text style_preset }
  styling_requests { uuid id PK; uuid lookbook_id FK; int revision; text mode; bool is_active }
  outfits { uuid id PK; uuid styling_request_id FK; smallint position; text status; int revision }
  outfit_items { uuid id PK; uuid outfit_id FK; text slot; uuid garment_id FK; jsonb suggestion }
  model_profiles { uuid id PK; uuid lookbook_id FK; text slot; text status; uuid reference_asset_id }
  generated_assets { uuid id PK; uuid lookbook_id FK; text kind; uuid outfit_id FK; text status; text auto_verdict; bool is_stale }
  quality_reports { uuid id PK; uuid subject_id; text verdict; jsonb scores }
  lookbook_slides { uuid id PK; uuid lookbook_id FK; text format; smallint position; jsonb content }
  media_exports { uuid id PK; uuid lookbook_id FK; text kind; text status; jsonb files }
  generation_jobs { uuid id PK; text job_type; text idempotency_key UK; text status; smallint attempt_count }
  generation_attempts { uuid id PK; uuid job_id FK; smallint attempt_no; smallint call_no; numeric cost_usd }
  size_charts { uuid id PK; uuid garment_id FK; uuid source_image_id FK; text status; jsonb rows; text owned_size; text_array warnings }
  bot_size_requests { uuid size_chart_id PK; bigint chat_id }
  bot_chat_garments { bigint chat_id PK; uuid garment_id FK }
  bot_sessions { uuid id PK; bigint chat_id; uuid lookbook_id FK; uuid garment_id FK; text stage; text mode; text pending_question; boolean final_approved; text_array delivered_parts; bigint version }
```
