# DATABASE — AI Fashion Studio

> Draft v0.1 · PostgreSQL 17+ · Flyway · 승인 대기

## 1. 공통 규칙

- PK: `UUID` (애플리케이션에서 UUIDv7 생성, 시간순 정렬 가능)
- 시간: `TIMESTAMPTZ`, UTC 저장. 모든 테이블에 `created_at`, 변경 가능한 테이블에 `updated_at`
- 상태: `TEXT` + `CHECK` 제약 (PostgreSQL ENUM은 값 추가와 삭제가 번거로움)
- 낙관적 잠금: 변경 가능한 애그리거트 루트에 `version INT` (Spring Data JDBC `@Version`)
- 금액: `NUMERIC(12,6)` USD
- 유연한 AI 출력: `JSONB` + 앱에서 스키마 버전 관리 (`schema_version`)
- 파일: DB에는 `storage_key`만 저장. 바이너리는 파일 저장소에 둔다
- 삭제: 의류와 룩북은 소프트 삭제(`archived_at`). 생성 에셋은 지우지 않는다 (비용을 들인 결과물)

## 2. ERD

```mermaid
erDiagram
    garments ||--o{ garment_images : has
    garments ||--o{ garment_analyses : analyzed_by
    garment_images ||--o{ garment_analyses : source
    lookbooks ||--o{ styling_requests : has
    garments ||--o{ styling_requests : anchor
    styling_requests ||--o{ outfits : proposes
    outfits ||--o{ outfit_items : contains
    garments ||--o{ outfit_items : used_in
    lookbooks ||--o{ model_profiles : casts
    lookbooks ||--o{ generation_jobs : runs
    generation_jobs ||--o{ generation_attempts : tries
    generation_attempts ||--o{ generated_assets : produces
    outfits ||--o{ generated_assets : depicts
    model_profiles ||--o{ generated_assets : appears_in
    generated_assets ||--o{ quality_reports : evaluated_by
    lookbooks ||--o{ lookbook_slides : has
    generated_assets ||--o{ lookbook_slides : shown_in
    lookbooks ||--o{ media_exports : exports
```

## 3. 테이블 정의

### 3.1 garments
| 컬럼 | 타입 | 제약 |
|---|---|---|
| id | uuid | PK |
| display_name | text | NOT NULL |
| ownership | text | `OWNED`/`WISHLIST` |
| category | text | NULL 허용 (분석 전) |
| status | text | `DRAFT`/`ACTIVE`/`ARCHIVED` |
| source_note | text | 캡처 출처 메모 (사용자 입력) |
| archived_at, created_at, updated_at | timestamptz | |
| version | int | |

인덱스: `(status, ownership, category)`

### 3.2 garment_images
| id | uuid PK |
|---|---|
| garment_id | uuid FK → garments ON DELETE RESTRICT |
| kind | `ORIGINAL`/`NORMALIZED`/`GARMENT_CROP` |
| image_version | int (의류 안에서 증가) |
| parent_image_id | uuid FK self, NULL |
| storage_key | text UNIQUE |
| sha256 | char(64) |
| mime, width, height, bytes | |
| crop_box | jsonb NULL |
| is_primary | boolean |

- `UNIQUE (garment_id, image_version)`
- `CREATE UNIQUE INDEX ... ON garment_images(garment_id) WHERE is_primary` — 대표 이미지 1장
- `INDEX (sha256) WHERE kind='ORIGINAL'` — 중복 업로드 탐지

### 3.3 garment_analyses
| id | uuid PK |
|---|---|
| garment_id, source_image_id | FK |
| analysis_version | int |
| status | `PENDING`/`DRAFT`/`CONFIRMED`/`SUPERSEDED`/`FAILED` |
| attributes | jsonb (`GarmentAttributes`, `schema_version` 포함) |
| ai_raw | jsonb (원본 응답, 디버그용) |
| user_edited | boolean |
| provider, model, prompt_version | text |
| job_id | uuid FK → generation_jobs NULL |
| confirmed_at | timestamptz |

- `UNIQUE INDEX (garment_id) WHERE status='CONFIRMED'`

### 3.4 lookbooks
| id | uuid PK |
|---|---|
| title | text |
| status | 단계 (DOMAIN-MODEL L1) |
| style_preset | text |
| gender_mode | `MALE`/`FEMALE`/`UNISEX` |
| theme | jsonb (템플릿 테마, 폰트 세트, 강조색) |
| ai_disclosure | boolean DEFAULT true |
| budget_cap_usd | numeric(12,6) |
| archived_at, created_at, updated_at, version | |

### 3.5 styling_requests
| id | uuid PK |
|---|---|
| lookbook_id | FK |
| revision | int |
| mode | `AI_FREE`/`WARDROBE` |
| anchor_garment_id | FK → garments |
| anchor_analysis_id | FK → garment_analyses (확정된 분석 시점 고정) |
| include_wishlist | boolean |
| user_notes | text |
| is_active | boolean |

- `UNIQUE (lookbook_id, revision)`, `UNIQUE INDEX (lookbook_id) WHERE is_active`

### 3.6 outfits
| id | uuid PK |
|---|---|
| styling_request_id | FK |
| position | smallint CHECK 1..6 |
| title_ko, title_en, concept | text |
| palette | jsonb |
| rationale | text |
| model_slot | `PRIMARY`/`SECONDARY` |
| status | `PROPOSED`/`APPROVED`/`REJECTED` |
| revision | int |
| assets_stale | boolean |
| version | int |

- `UNIQUE (styling_request_id, position)`

### 3.7 outfit_items
| id | uuid PK |
|---|---|
| outfit_id | FK ON DELETE CASCADE (애그리거트 내부) |
| slot | `OUTER`/`TOP`/`MID_LAYER`/`BOTTOM`/`DRESS`/`SHOES`/`BAG`/`ACCESSORY`/`SCARF`/`EYEWEAR` |
| sort_order | smallint |
| source | `WARDROBE`/`SUGGESTED` |
| garment_id | uuid FK → garments NULL |
| suggestion | jsonb NULL |
| is_anchor | boolean |

- `CHECK ((source='WARDROBE' AND garment_id IS NOT NULL AND suggestion IS NULL) OR (source='SUGGESTED' AND garment_id IS NULL AND suggestion IS NOT NULL))`
- `UNIQUE INDEX (outfit_id) WHERE is_anchor`
- 내 옷장 모드에서 SUGGESTED 금지는 **도메인 정책**에서 검증한다 (모드가 상위 테이블에 있어 CHECK로 표현하기 어렵다). 테스트로 보장

### 3.8 model_profiles
| id | uuid PK |
|---|---|
| lookbook_id | FK |
| slot | `PRIMARY`/`SECONDARY` |
| presentation | `MALE`/`FEMALE` |
| appearance_spec | jsonb |
| reference_asset_id | uuid FK → generated_assets NULL |
| status | `DRAFT`/`GENERATING`/`APPROVED`/`REJECTED` |

- `UNIQUE (lookbook_id, slot)` (승인 전 다시 만들면 같은 행을 갱신하고, 후보 이미지는 에셋으로 쌓음)

### 3.9 generation_jobs
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id | uuid PK | |
| job_type | text | `ANALYZE_GARMENT`, `SUGGEST_OUTFITS`, `GENERATE_MODEL_REF`, `GENERATE_OUTFIT_IMAGE`, `GENERATE_COVER`, `GENERATE_FLATLAY`, `EVALUATE_ASSET`, `RENDER_CAROUSEL`, `RENDER_REEL`, `READ_SIZE_CHART`, `WRITE_EXPLAINER`, `VERIFY_EXPLAINER`, `GENERATE_EXPLAINER_IMAGE`, `TRANSLATE_EXPLAINER`, `CHECK_EXPLAINER_IMAGES`, `SUGGEST_TOPICS`, `PUBLISH_INSTAGRAM` (전체 목록은 `JobType`) |
| lookbook_id | uuid NULL | 집계용 |
| target_type, target_id | text, uuid | 대상 (outfit, asset 등) |
| idempotency_key | text UNIQUE | 예: `GEN_OUTFIT:{outfitId}:{promptHash}:{requestSeq}` |
| input | jsonb | 작업 입력 (PromptSpec 등) |
| status | text | `QUEUED`/`RUNNING`/`SUCCEEDED`/`FAILED`/`CANCELLED`/`BLOCKED_BUDGET`/`BLOCKED_QUOTA` (구독 한도 소진) |
| priority | smallint | |
| attempt_count, max_attempts | smallint | 기본 max: 생성 3, 평가 2, 렌더 2. 시도 번호는 되돌리지 않는다: 구독 한도 거절은 max를 하나 늘리고, 실패·취소된 작업을 다시 요청하면 max = 지금까지의 시도 + 기본값 (2026-11-27) |
| next_run_at | timestamptz | 백오프 |
| locked_by, locked_until | text, timestamptz | 리스 (워커가 죽으면 만료 후 다시 가져감) |
| is_billable | boolean | |
| estimated_cost_usd, actual_cost_usd | numeric | |
| last_error_code, last_error_message | text | |
| started_at, finished_at | timestamptz | |

인덱스:
- `INDEX (status, next_run_at, priority) WHERE status='QUEUED'` — 워커 폴링
- `INDEX (lookbook_id, created_at)`
- **같은 대상에 대한 동시 실행 방지**: `UNIQUE INDEX (job_type, target_id) WHERE status IN ('QUEUED','RUNNING')`

워커 조회:
```sql
SELECT id FROM generation_jobs
WHERE status='QUEUED' AND next_run_at <= now()
ORDER BY priority DESC, created_at
LIMIT 1 FOR UPDATE SKIP LOCKED;
```
리스가 만료된 `RUNNING` 작업은 리퍼(reaper)가 `QUEUED`로 되돌린다. 유료 호출이 이미 나갔을 수 있으므로 **이 경우도 attempt로 계산**한다. 워커는 핸들러가 도는 동안 리스의 1/3마다 `locked_until`을 앞으로 옮긴다 (한 시도에 최대 리스 6번, 2026-11-26). 그래서 리퍼가 가져가는 것은 워커가 죽었거나 멈춘 작업뿐이고, Codex를 여러 번 부르는 긴 작업이 도중에 다시 큐로 가지 않는다.

작업이 결과 없이 끝나면 (`FAILED`, `CANCELLED`) 그 종류의 핸들러에 `abandoned`로 알린다. 핸들러는 대상(글, 사진, 번역, 내보내기, 룩북 등)을 "진행 중"에서 꺼낸다. 같은 멱등성 키로 다시 요청하면 끝난 실패 작업이 `QUEUED`로 되살아난다. `SUCCEEDED` 작업은 그대로 돌려준다 (2026-11-27).

### 3.10 generation_attempts (비용 원장)
| id | uuid PK |
|---|---|
| job_id | FK |
| attempt_no | smallint, `UNIQUE (job_id, attempt_no)` |
| provider, model, operation | text (`generate`/`edit`/`judge`/`chat`/`render`) |
| lookbook_id | uuid NULL | 룩북별 예산 집계용 (구현 시 추가, 2026-11-04) |
| request_hash | char(64) | PromptSpec 해시 |
| provider_request_id | text |
| status | `SUCCEEDED`/`FAILED`/`TIMEOUT`/`REJECTED_POLICY`/`QUOTA_EXHAUSTED` (구독 한도) |
| input_tokens, output_tokens, image_count | int |
| cost_usd | numeric(12,6) NOT NULL DEFAULT 0 |
| cost_source | `PROVIDER_REPORTED`/`ESTIMATED_FROM_PRICE_TABLE`/`SUBSCRIPTION` (구독 방식: 금액 0, 장수만 셈) |
| latency_ms | int |
| error_code, error_detail | text |
| started_at, finished_at | |

- 예산 집계: `SUM(cost_usd) WHERE started_at >= date_trunc('day'|'month', now() AT TIME ZONE 'Asia/Seoul')`
- `INDEX (started_at)`

### 3.11 generated_assets
| id | uuid PK |
|---|---|
| lookbook_id | FK |
| attempt_id | FK → generation_attempts NULL (UNIQUE 아님: 호출 1번에 후보 여러 장이 나올 수 있음. 예: 모델 레퍼런스 후보 3장) |
| candidate_index | smallint (같은 시도 안의 순번), `UNIQUE (attempt_id, candidate_index)` |
| kind | `MODEL_REFERENCE`/`OUTFIT`/`COVER`/`FLATLAY` |
| outfit_id | FK NULL |
| model_profile_id | FK NULL |
| asset_version | int (대상 안에서 증가) |
| supersedes_id | FK self NULL |
| status | `CANDIDATE`/`SELECTED`/`REJECTED` |
| is_stale | boolean |
| storage_key, sha256, width, height | |
| prompt_spec | jsonb (재현용, PromptSpec 전체) |
| auto_verdict | `PASS`/`WARN`/`FAIL`/NULL (최신 자동 평가 요약) |
| human_verdict | `APPROVED`/`REJECTED`/NULL |

- `UNIQUE INDEX (outfit_id, kind) WHERE status='SELECTED' AND outfit_id IS NOT NULL`
- `UNIQUE INDEX (model_profile_id) WHERE status='SELECTED' AND kind='MODEL_REFERENCE'`
- `UNIQUE INDEX (lookbook_id) WHERE status='SELECTED' AND kind='COVER'`

### 3.12 quality_reports
| id | uuid PK |
|---|---|
| subject_type | `ASSET`/`SLIDE_RENDER`/`EXPORT` |
| subject_id | uuid |
| evaluator | `AUTO_METRIC`/`AUTO_VLM`/`HUMAN` |
| criteria_version | text (예: `qg-1.0`) |
| scores | jsonb `{criterionId: {score, max, note}}` |
| verdict | `PASS`/`WARN`/`FAIL` |
| attempt_id | FK NULL (VLM 심사 비용 연결) |

- `INDEX (subject_type, subject_id, created_at DESC)`

### 3.13 lookbook_slides

> 구현 (2026-11-04): export 모듈이 소유한다. lookbook 모듈에 두면 generation·styling ↔ lookbook 순환 의존이 생긴다. `crop_box` 대신 사진 초점 `crop_x`, `crop_y` (%, CSS object-position), `render_hash`는 저장하지 않고 계산한다

| id | uuid PK |
|---|---|
| lookbook_id | FK ON DELETE CASCADE |
| format | `CAROUSEL_4x5` (V25부터 이것뿐. 릴스는 이 장들을 이어 붙인다) |
| position | smallint 1..9 |
| slide_type | `COVER`/`OUTFIT`/`COLOR_GUIDE`/`LAYERING_GUIDE` |
| template_key | text (예: `outfit.full-left.v1`) |
| outfit_id | FK NULL |
| asset_id | FK → generated_assets NULL |
| crop_box | jsonb |
| content | jsonb (제목, 설명, 컬러칩 등 편집 가능한 텍스트) |
| content_revision | int |
| render_hash | char(64) (템플릿 버전 + content + asset sha + crop → 바뀌지 않았으면 다시 렌더링하지 않음) |

- `UNIQUE (lookbook_id, format, position)`

### 3.14 media_exports

> 구현: status는 `QUEUED`/`RENDERING`/`READY`/`FAILED` (검증은 렌더 작업 안에서 끝냄), `probe` = 검사 결과와 경고

| id | uuid PK |
|---|---|
| lookbook_id | FK |
| kind | `CAROUSEL`/`REEL` |
| preset_key | text |
| status | `QUEUED`/`RENDERING`/`VERIFYING`/`READY`/`FAILED` |
| job_id | FK |
| input_hash | char(64) (슬라이드 render_hash 목록의 해시) |
| files | jsonb `[{name, storageKey, sha256, bytes, width, height}]` |
| probe | jsonb (ffprobe 결과, JPG 검사 결과) |
| error | text |

- `UNIQUE INDEX (lookbook_id, kind, input_hash) WHERE status='READY'` — 같은 입력이면 기존 결과 재사용

### 3.15 closet_sets, closet_wear (옷장 코디, 2026-11-29, [PLAN-CLOSET.md](PLAN-CLOSET.md))
- `closet_sets`: 한 번의 AI 호출로 만든 코디 묶음. `kind` ON_REQUEST(코디 짜기) / TODAY(아침, 가진 옷만) / PICK(낮, 살 만한 것), `for_date`는 TODAY·PICK만 (CHECK). `(kind, for_date)` 부분 유니크 → 재시작·중복 호출에도 하루 하나. 코디는 `looks` JSONB 한 덩어리 (항상 같이 읽고 쓰며, 평가 LIKE/DISLIKE도 그 안). 저장 모양은 도메인 레코드와 따로 둔다 (`JdbcClosetRepository.StoredLook`)
- `closet_wear`: 날짜 PK, 그날 입은 코디의 세트·순서·옷 id 목록. 다시 누르면 바뀜. 아침 추천이 최근 3일을 피하는 데 쓴다

### 3.16 모듈 이벤트
- Spring Modulith `event_publication` 테이블 (라이브러리 제공 스키마를 Flyway로 관리)

## 4. 설계 고려 사항 대응표

| 요구 | 대응 |
|---|---|
| 생성 상태 관리 | `generation_jobs.status` + 애그리거트 상태 (`lookbooks.status`, `generated_assets.status`) |
| 의류 소유 상태 | `garments.ownership` + 정책 P4 |
| 원본 이미지 버전 | `garment_images.image_version`, `parent_image_id`, ORIGINAL 불변 |
| 생성 비용 기록 | `generation_attempts.cost_usd` (시도 단위), 작업 합계는 `actual_cost_usd` |
| 부분 재생성 | 에셋 단위 작업, `supersedes_id`, `asset_version` |
| 실패 작업 재시도 | `attempt_count/max_attempts/next_run_at`, 지수 백오프, 수동 재시도 API |
| 중복 실행 방지 | `idempotency_key` UNIQUE + 대상별 활성 작업 부분 유니크 + `SKIP LOCKED` |
| 데이터 무결성 | FK, CHECK, 부분 유니크 인덱스, `@Version` |

## 5. Flyway 마이그레이션 (실제)

```
V1__platform_and_jobs.sql        generation_jobs, generation_attempts, event_publication
V2__wardrobe.sql                 garments, garment_images
V3__analysis.sql                 garment_analyses
V4__lookbook_styling.sql         lookbooks, styling_requests, outfits, outfit_items
V5__generation_quality.sql       model_profiles, generated_assets, quality_reports
V6__slides_exports.sql           lookbook_slides, media_exports
V7__attempt_calls.sql            generation_attempts.call_no (한 시도 안의 호출마다 비용 한 줄), UNIQUE (job_id, attempt_no, call_no)
V8__messenger.sql                bot_sessions (chat당 진행 중 세션 1개: 부분 유니크, final_approved, delivered_parts로 확인·부분 전달 재개), bot_chats (기본 모드), bot_state (텔레그램 offset)
V9__size_charts.sql              size_charts (옷당 확정 1개: 부분 유니크, rows JSONB는 cm·단면), garment_images.kind에 SIZE_CHART, job_type에 READ_SIZE_CHART
V10__messenger_wardrobe.sql      bot_chat_garments (채팅별 마지막 옷), bot_size_requests (사이즈표를 보낸 채팅)
V11__carousel_slides.sql         lookbook_slides 위치 1..20, 유형에 OUTFIT_DETAIL·CLOSING (캐러셀 16장)
V12__explainer.sql               explainers (EXPLAINER.md §8)
V13__export_owner.sql            media_exports 소유자 (룩북 또는 정보 콘텐츠)
V14__bot_explainers.sql          텔레그램 정보 콘텐츠 요청
V15–V16                          정보 콘텐츠 사진 장·사진 이미지
V17__detection_boxes_as_objects.sql  옛 분석의 상자 [x0,y0,x1,y1]를 {x0,y0,x1,y1}로 바꿈 (데이터만, 읽기 500 오류 수정)
V18–V20                          정보 콘텐츠 마지막 로고 장 (EX_CLOSING), 사진 수 제한 10 → 16
V21__explainer_translations.sql  explainer_translations (중국어판), job_type에 TRANSLATE_EXPLAINER, media_exports.kind에 CAROUSEL_ZH
V22–V23                          daily_topics (주제 풀), auto_pieces (요청으로 알아서 만든 글)
V24__instagram_posts.sql         instagram_posts (글·종류별로 진행 중이거나 올린 게시 1개: 부분 유니크 → 두 번 게시 방지), job_type에 PUBLISH_INSTAGRAM
V25__no_reel_pages.sql           9:16 장 삭제, lookbook_slides.format은 CAROUSEL_4x5만
V26__instagram_token.sql         instagram_token (한 줄: 연장한 토큰, 만료 시각, 씨앗 토큰의 해시)
V27__explainer_photo_check.sql   explainer_images.quality (PASS/FAIL/UNCHECKED)·quality_note, job_type에 CHECK_EXPLAINER_IMAGES·SUGGEST_TOPICS
V28__closet_looks.sql            closet_sets (옷장 코디 세트: ON_REQUEST/TODAY/PICK, looks JSONB에 평가 포함, 날짜별 TODAY·PICK 1개: 부분 유니크), closet_wear (날짜당 입은 코디 1개), job_type에 SUGGEST_CLOSET_LOOKS
V30__style_prefs.sql             style_prefs (한 줄, id = 1: cold_sensitivity COLD/NORMAL/HEAT, thermal_underwear; 없으면 NORMAL·false, SR-11)
```
ERD는 [UML.md §7](UML.md#7-erd).
FK가 모듈 경계를 넘는 경우 (예: outfit_items.garment_id → garments)도 DB 무결성을 위해 FK를 유지한다. 코드에서는 ID로만 참조한다.
