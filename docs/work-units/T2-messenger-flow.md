ID: T2
제목: messenger 모듈 — 봇 세션, Autopilot, 메시지 처리, 폴러, 저장소
담당: Codex (gpt-6-sol) · 리뷰: Claude Code
설계: docs/TELEGRAM-BOT.md (§3 구조, §4 결정 표, §5 전달, §6 보안을 그대로 구현)
의존: T1 (TelegramClient). T1이 없더라도 포트(MessengerGateway)만으로 구현·테스트 가능

범위(소유 파일):
  backend/src/main/java/com/aifashion/messenger/{domain,application,adapter/in,adapter/out/persistence,config}/**
  backend/src/test/java/com/aifashion/messenger/{domain,application}/**
  backend/src/main/resources/db/migration/V8__messenger.sql
  backend/src/main/resources/application.yaml (app.telegram 블록 추가만)
건드리지 않음: 다른 모듈 전부, messenger/application/port/** (이미 있음), messenger/adapter/out/telegram/** (T1)

다른 모듈은 api 인터페이스로만 쓴다 (Modulith 검증):
  wardrobe.api.Wardrobe.uploadCapture/find, analysis.api.Analyses.latest/confirmAsIs/reanalyze/confirmed,
  lookbook.api.Lookbooks.create/find, styling.api.Stylings.startAiFree/current/approveAll,
  generation.api.Generation.view, generation.api.GenerationCommands.*, export.api.ExportCommands.*,
  jobs.api.Jobs.forLookbook, platform.codex.CodexUsage (한도 표시)

만들 것:
1. domain (순수 Java, Spring·JDBC·Jackson 금지)
   - `Mode {AUTO, CONFIRM}`, `Stage {ANALYZING, STYLING, MODEL, GENERATING, REVIEW, RENDERING, DELIVERED, FAILED, CANCELLED}`
   - `BotSession` 애그리거트: id, chatId, lookbookId, garmentId, mode, stage, notes(캡션), lastNotice(같은 알림 반복 방지 키),
     pendingQuestion(확인 모드에서 답을 기다리는 질문 키), analysisRetries, failure, createdAt, updatedAt, version.
     메서드로만 상태 변경: advanceTo(stage), notice(key)→처음이면 true, ask(key), answer(), fail(reason), cancel(), deliver()
     DELIVERED/FAILED/CANCELLED 이후 변경 불가 (DomainException)
   - `LookbookSnapshot` record: 분석 상태·id, 코디 상태(SUGGESTING/PROPOSED/FAILED, 전부 승인 여부), 모델 상태와 후보 asset id들,
     룩북 상태, 코디별(선택 asset id, 최신 asset id, 검사 완료 여부), 커버 선택 여부, export(CAROUSEL/REEL 각각 상태),
     막힌 작업(BLOCKED_QUOTA 여부, FAILED 작업 코드)
   - `Action` sealed interface: Wait, ConfirmAnalysis, Reanalyze, StartStyling(notes), ApproveOutfits, StartModel,
     ApproveModel(assetId), GenerateLooks, SelectAsset(assetId), Compose, RequestExport(kind), Deliver,
     Ask(questionKey, text, buttons), Notify(noticeKey, text), Fail(reason)
   - `Autopilot.decide(BotSession, LookbookSnapshot) → Action`: docs/TELEGRAM-BOT.md §4 표 전체. 한 번에 행동 하나.
     알림(Notify)은 noticeKey로 중복을 거른다 (세션이 이미 그 키를 알렸으면 다음 행동으로). 분석 재시도는 1회까지
2. application
   - `MessengerService`:
     onIncoming(Incoming): 허용 chat id가 아니면 /start에만 "당신의 chat id: N (설정에 추가하세요)" 응답, 그 밖은 무시.
       사진/이미지 문서 → 진행 중 세션이 있으면 "진행 중인 룩북이 있어요 (/status, /cancel)" / 없으면 download →
       Wardrobe.uploadCapture → Lookbooks.create → 세션 생성(mode = 그 chat의 기본 모드) → "접수했어요, 약 40분" 알림.
       /start, /status(단계 + CodexUsage 5시간·주간 %), /mode auto|confirm(chat 기본 모드 저장), /cancel, 버튼 답(질문 키 확인)
     tick(): 진행 중 세션마다 스냅샷 생성 → decide → 행동 실행 → 저장. 한 세션의 예외는 그 세션만 FAILED 처리하고 다음으로
     deliver: ExportCommands.file로 9장 JPG와 reel.mp4를 작업 폴더(platform.storage.WorkArea)에 받아
       sendPhotos(앨범) + sendDocuments(원본) + sendVideo, 마지막에 "인스타그램 업로드 시 AI 정보 라벨" 안내
   - port: `BotSessionRepository` (insert, update(낙관적 잠금), active 목록, chat의 진행 중 세션, chat 기본 모드 저장/조회,
     update offset 저장/조회)
3. adapter
   - in/scheduling `TelegramPoller`: app.telegram.enabled일 때만. 루프로 poll(offset, 25초) → onIncoming → offset 저장.
     MessengerException retryAfter만큼 쉬고, 그 밖의 예외는 5초 쉬고 계속. 가상 스레드 하나, 종료 시 멈춤
     + `@Scheduled` tick (10초, app.jobs.scheduling이 false면 실행 안 함 — jobs 모듈 JobScheduler와 같은 방식)
   - out/persistence `JdbcBotSessionRepository` (JdbcClient, 다른 모듈 저장소와 같은 스타일)
4. config: `MessengerProperties` (@ConfigurationProperties "app.telegram": enabled, token, allowedChatIds(List<Long>),
   baseUrl), TelegramClient 빈 (token이 비어 있으면 enabled=false로 간주, 빈을 만들지 않음)
5. V8__messenger.sql: bot_sessions(제약: stage/mode CHECK, chat당 진행 중 세션 1개 = 부분 유니크 인덱스),
   bot_chats(chat_id PK, default_mode), bot_state(key PK, value)
6. application.yaml: app.telegram.enabled: ${TELEGRAM_ENABLED:false}, token: ${TELEGRAM_BOT_TOKEN:},
   allowed-chat-ids: ${TELEGRAM_ALLOWED_CHAT_IDS:}, base-url: https://api.telegram.org

수용 기준:
  - [ ] Autopilot 단위 테스트: §4 표의 모든 행 (자동·확인 모드 각각), 알림 중복 방지, 분석 재시도 1회 상한, 종료 상태 불변
  - [ ] MessengerService 테스트: 가짜 MessengerGateway + 가짜 모듈 API(인터페이스 구현)로
        사진 접수 → (tick 반복) → 결과 전달까지 자동 모드 흐름, 확인 모드에서 버튼 답 처리, 허용 안 된 chat 무시, /cancel
  - [ ] 저장소 테스트는 Testcontainers (기존 테스트의 TestcontainersConfiguration 사용, app.scheduling.enabled=false)
  - [ ] 토큰·사진 바이트를 로그에 남기지 않음
  - [ ] `cd backend && ./gradlew test --offline` 전체 통과 (ModularityTests, ArchitectureTests 포함)

코드 규칙: AGENTS.md §5–§7. 다른 모듈의 application/domain 클래스 import 금지 (api만)
