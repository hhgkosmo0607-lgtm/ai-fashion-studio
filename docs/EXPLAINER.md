# 옷 정보 콘텐츠 (F11)

> D1 설계 초안 · 2026-11-10 · Claude Code 리뷰 후 확정. 신규 클래스·API·테이블은 구현 제안이다. 설계 범위는 [D1](work-units/D1-explainer-design.md)을 따른다.

## 1. 목표와 합격선

옷 지식을 한글 중심의 짧은 매거진 에디토리얼로 설명한다. 첫 등장 용어에는 영문을 병기한다. 룩북과 별개로 가끔 만드는 개인 계정용 콘텐츠다. 자동 게시·대량 생산은 범위 밖이다.

시험 3편은 직조 비교(트윌 vs 헤링본), 소재(스웨이드), 옷 장르·디테일(발마칸 코트)로 한다. Claude Code가 각 편의 주장별 정답표를 **모델 결과를 보기 전에** 만들고 최종 승인 원고와 대조한다.

| 항목 | 합격선 |
|---|---|
| 정확도 | 3편의 최종 승인 원고에서 사실 오류 0건 |
| 검증 | 별도 원고에 일부러 넣은 사실 오류 4개 중 4개를 `CHECK` 또는 `WRONG`으로 표시 |
| 가독성 | 사용자가 1–5점으로 평가해 각 편 4점 이상 |
| 출력 | 9–20장 JPG·ZIP(시험 편은 14장 이상), 선택 릴스 9장면 규격, 기존 렌더 게이트 문제 0건 |
| 도식 | 대표 직조 fixture 1개의 SVG 해시 골든 테스트 통과 |
| 수정 비용 | 글 수정·재렌더만으로는 AI 호출 0회 |

검증은 작성과 다른 모델의 독립 점검과 사용자의 최종 확인을 뜻한다. 모델 판정만으로 사실을 보증하지 않는다. 시험 결과를 기록하기 전에는 합격을 선언하지 않는다.

## 2. 사용자 흐름

### 웹

1. 홈의 [옷 정보 만들기]에서 직접 주제를 쓰거나 내 옷을 고른다 → `DRAFT`. 옷을 고르면 `Analyses.confirmed(garmentId)`의 확인된 분석을 주제 후보로 보여 준다. 분석이 없으면 직접 입력한다.
2. 사진 기본 0장·최대 2장을 선택하고 예상 한도를 본 뒤 [원고 작성] → `WRITING`. 작성 Job이 끝나면 별도 검증 Job을 **자동 등록**한다 → `VERIFYING`. 두 Job은 서로 다른 CLI 실행이다.
3. 검증 완료 → `REVIEW`. 한 페이지에서 원고·도식·`OK/CHECK/WRONG` 문장 목록을 읽고 편집한다. `CHECK`/`WRONG`은 [고치기] [삭제] [확인함, 그대로] 중 하나를 선택한다. `WRONG`을 그대로 둘 때만 한 번 더 확인을 받는다.
4. 글 수정은 저장 후 미리보기만 다시 렌더한다. 검증 hash가 원고 hash와 다르면 검증이 오래된 것이다. 바뀐 문장의 사용자 결정은 지우고 재검증 결과를 받거나 사용자가 직접 확인한다. 수정하지 않은 문장의 결정은 유지한다.
5. 사진을 만들었다면 웹에서 크게 보고 [쓰기] [다시 만들기] [빼기] 중 하나를 고른다. 사진은 설명용이며 직조 구조의 증거로 쓰지 않는다.
6. 모든 의심 문장과 사진을 처리한 뒤 [이대로 완성] → `APPROVED`. 승인된 원고는 캐러셀·선택 릴스로 내보낼 수 있다. export의 `READY/FAILED`는 별도 상태이며, READY 파일은 웹에서 확인하고 내려받는다.

작업 실패는 `FAILED`로 표시하고 마지막 저장 원고를 보존한다. 사용자는 다시 요청할 수 있다. jobs의 `BLOCKED_QUOTA`는 작업 대기 사유로 보여 준다. 승인 후 내용을 바꾸면 `REVIEW`로 돌아간다.

### 텔레그램

- `/explain 주제` 또는 옷 사진 캡션 `설명 ...`으로 시작한다. 사진은 기존 wardrobe 경로로 저장하고, 분석 전 소재를 사실로 단정하지 않는다. `/explain`만 입력하면 주제 입력 또는 내 옷 선택을 안내한다.
- 작성·검증 진행과 결과를 알린다. 의심 문장에는 문장별 [삭제] [확인함] 버튼을 준다. [이대로 완성]과 결과 받기도 제공한다. 문장 고쳐 쓰기·사진 검수·근거 입력은 웹 링크에서 한다.
- `ExplainerChat`이 기존 `PhotoIntent` 및 명령 라우팅에 붙는다. 버튼 data에는 콘텐츠 ID와 문장 ID를 넣고, `bot_explainer_requests`의 요청 chat과 누른 chat을 대조한다. 기존 `SizeChartChat` 수준의 확인으로 충분하다.

## 3. 콘텐츠 구조와 원고 형식

**9–20장, 내용이 허락하는 만큼 꽉 차게** (개정 2026-11-11, 사용자 "꽉차게 많이 모든 게시글이"). 목표는 14–20장이고, 빈 장·반복 문장으로 채우지 않는다. 내용이 9장도 안 되면 주제를 넓히거나 다른 주제와 합칠 것을 제안한다. 표지·정의·요약은 필수다.

**종류 다양성 (개정 2026-11-11, 사용자 "10장이면 최소 5개의 다른 종류를 넣어서 알게끔")**: 서로 다른 종류 수 ≥ ⌈장수 ÷ 2⌉ (10장 → 5종류, 14장 → 7종류, 20장 → 10종류). 같은 종류는 연달아 2장까지만. 한 주제를 정의·구조·비교·역사·오해·관리·코디처럼 여러 각도로 보여 주기 위한 규칙이다. 이 규칙을 지킬 만큼 각도가 없는 주제면 장수를 줄인다 (빈 장으로 종류 수를 채우지 않는다). 릴스는 승인 원고에서 최대 9장면을 고른다 (`ReelTimeline.STANDARD` 9장면 유지). 4:5 장수 검사는 룩북 16장 규칙과 따로 둔다 (`MediaExports`)

| 종류 | 용도 |
|---|---|
| COVER | 1번, 제목과 선택 사진 |
| DEFINITION | 용어와 핵심 정의 |
| DIAGRAM | 직조·단계·디테일 도식 1개 |
| COMPARISON | 최대 3열 × 5행의 비교표 |
| PHOTO | 질감 또는 가상 착용 사진; 에셋은 전체 최대 2개 |
| CARE | 조건을 붙인 관리법 |
| STYLING_TIP | 취향 제안, 사실 주장은 별도 문장 |
| ORIGIN | 유래·역사 (이름의 뜻, 처음 쓰인 곳). 사실 주장이라 검증 대상 |
| MYTH | 흔한 오해와 실제 ("스웨이드는 물에 약하다?" → 조건과 함께 설명) |
| CHECKLIST | 살 때·고를 때 볼 점 3–5개 |
| GLOSSARY | 관련 용어 2–4개를 한 줄씩 (예: 누벅, 기모, 냅) |
| SUMMARY | 마지막 장, 핵심 3개 이내 |

종류는 12개다. 사진을 쓰지 않는 편(기본)은 PHOTO를 빼고 11개에서 고른다. 20장(10종류 필요)도 만들 수 있다.

본문은 장당 최대 3문장(체크리스트·용어 5)·120자 (렌더러로 잰 값, 2026-11-27. 제목은 24자이고 띄어쓰기 없는 11자 이상 낱말은 거절), 선택 릴스는 승인 문장 중 최대 2문장·60자를 사용한다. 글이 넘치면 글자를 축소하기보다 내용을 편집한다. 사용자 입력 HTML·CSS·SVG 원문은 받지 않는다.

```text
Manuscript { schemaVersion: "explainer-1", topic, titleKo, titleEn,
  slides: SlideDraft[9..20], sources: Source[] }
SlideDraft { id, position: 1..20, type, title: Sentence,
  sentences: Sentence[0..3], reelSentenceIds: string[0..2],
  diagram: DiagramSpec|null, photo: PhotoSpec|null }
Sentence { id, text, kind: FACT|OPINION|HEADING, sourceIds: string[] }
Source { id, title, locator, note }  // 사용자가 아는 자료가 있을 때만
PhotoSpec { slot: 1..2, purpose: TEXTURE|FICTIONAL_STYLING,
  brief, caption: Sentence }
```

비교 셀·도식 라벨·사진 캡션도 `Sentence`로 다룬다. ID와 참조는 원고 안에서 유효해야 한다. 출처는 선택 사항이며 AI가 제안한 서지 정보를 확인된 출처처럼 표시하지 않는다. 제목이 사실을 단정하면 검증 대상이다.

## 4. 도식 시스템

도메인의 `DiagramSpec`은 구조화된 데이터이고, export의 `DiagramRenderer`가 고정 SVG/HTML을 그린다. 모델이 자유 좌표나 SVG를 작성하지 않는다.

| 종류 | 입력 | 출력 |
|---|---|---|
| WEAVE | `preset`, `repeatId`, 4..24행·열, 고정 팔레트, 라벨 | 경위사 위/아래 행렬 SVG |
| COMPARE | 2..3열, 1..5행의 `Sentence` 셀 | 고정 열 폭 HTML 표 |
| STEPS | 2..5개 순서·라벨 | 박스와 화살표 |
| DETAIL | 허용한 옷 실루엣·앵커·라벨 | 고정 실루엣 SVG |

골든 fixture 네 개를 바로 등록한다: 평직 1/1(`plain-1-1-v1`), 우상향 2/2 능직(`twill-2-2-v1`), 이동수 2의 5매 주자(`satin-5-v1`), 일정 폭마다 방향을 뒤집은 2/2 능직 기반 헤링본(`herringbone-2-2-v1`). 첫 시험에서 사용자가 그림을 눈으로 확인한다. 하나의 반복 조직이 모든 실제 원단을 대표하지 않는다는 설명을 붙인다.

`DiagramSpec + rendererVersion`이 같으면 SVG 바이트도 같다. 사용자 라벨은 이스케이프하고 외부 URL·스크립트·임의 스타일은 허용하지 않는다. SVG 라벨은 HTML 텍스트 층에도 두어 기존 안전 영역 게이트를 적용한다. 릴스에서는 글과 도식을 OVERLAY에 고정한다.

## 5. 사실 검증과 사용자 확인

작성은 `gpt-6-sol`, 검증은 별도 `gpt-6-astra` 실행 (`web_search="disabled"`, E11에서 탐지율 같고 토큰 1/6)을 기본으로 한다. 검증기에 원고의 모든 문장·표 셀·도식 설명과 확인된 옷 분석을 주고, 작성자의 자기 평가를 주지 않는다. 검색 기능은 전제하지 않는다. (E11에서 Codex 검증이 웹 검색으로 출처 URL을 달았다 — 있으면 근거 링크로 보여 주되, 사람이 열어 보기 전에는 확인된 출처로 표시하지 않는다)

```text
VerificationReport { manuscriptHash, rubricVersion, model, promptVersion,
  findings: [{ sentenceId, verdict: OK|CHECK|WRONG,
    reason, suggestedCorrection|null }], diagramFindings: [...] }
Decision { sentenceId, textHash, choice: EDIT|DELETE|KEEP_CONFIRMED }
```

`OK`는 다른 모델이 뚜렷한 문제를 찾지 못했다는 뜻이다. 애매하거나 조건이 빠졌으면 `CHECK`, 오류로 판단하면 `WRONG`이다. 관리법·세탁처럼 옷 손상 위험이 있는 문장은 항상 최소 `CHECK`다. 누락된 문장 결과도 `CHECK`로 보여 준다. `CHECK`와 `WRONG`은 사용자 선택 전 승인할 수 없다. `WRONG`의 [확인함, 그대로]는 오류 가능성을 다시 알리고 한 번 더 확인한다.

원고 hash와 보고서의 `manuscriptHash`가 다르면 보고서는 stale이다. 수정 시 바뀐 문장의 결정만 삭제한다. 사용자 확인은 출처 메모 없이도 가능하다. 알고 있는 책·자료가 있다면 선택적으로 적을 수 있다. AI 재검증은 별도 jobs 요청이며, 단순 편집·렌더에는 AI가 필요 없다.

## 6. 도메인 모델과 상태

`Explainer`가 주제·현재 원고·검증·문장별 사용자 결정을 소유한다. `ExplainerImage`는 느린 생성 작업이 원고 편집을 덮어쓰지 않도록 별도 aggregate다. 다른 aggregate는 ID로 참조한다.

```mermaid
classDiagram
  class Explainer {
    UUID id
    String topic
    ExplainerStatus status
    Manuscript manuscript
    String manuscriptHash
    VerificationReport verification
    Map decisions
    int version
    revise()
    approve()
  }
  class Manuscript {
    SlideDraft slides
  }
  class VerificationReport {
    String manuscriptHash
    Finding findings
  }
  class Decision {
    String sentenceId
    String textHash
    String choice
  }
  class ExplainerImage {
    UUID id
    UUID explainerId
    int slot
    String status
  }
  Explainer "1" *-- "0..1" Manuscript
  Explainer "1" *-- "0..1" VerificationReport
  Explainer "1" *-- "0..*" Decision
  ExplainerImage ..> Explainer : explainerId
```

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> WRITING : 원고 요청
  WRITING --> VERIFYING : 작성 완료 후 자동 등록
  VERIFYING --> REVIEW : 검증 완료
  WRITING --> FAILED : 작업 실패
  VERIFYING --> FAILED : 작업 실패
  FAILED --> WRITING : 작성 재시도
  FAILED --> VERIFYING : 저장 원고 검증 재시도
  REVIEW --> VERIFYING : 재검증 요청
  REVIEW --> REVIEW : 편집 및 사용자 결정
  REVIEW --> APPROVED : 최종 확인
  APPROVED --> REVIEW : 내용 또는 사진 변경
```

- 9–20장·연속 위치·필수 종류·**서로 다른 종류 ≥ ⌈장수/2⌉·같은 종류 3연속 금지**·사진 최대 2개·ID 참조 무결성을 저장 시 검사한다 (원고 작성 결과가 어기면 작성 Job이 1회 재요청, 그래도 어기면 사용자에게 장수 축소를 제안).
- 승인에는 현재 원고에 대한 검증 결과와 모든 `CHECK/WRONG`의 사용자 결정, 선택 사진의 검수가 필요하다. 결과가 stale이어도 바뀐 문장만 다시 해결한다.
- `version`으로 오래된 작업·동시 편집이 현재 원고를 덮어쓰지 못하게 한다. 이전 원고 이력은 보존하지 않는다. 완성본은 export 파일로 남는다.
- 시간은 `Clock`을 주입하고 도메인 위반은 `DomainException(code)`로 표현한다. domain에는 프레임워크 import가 없다.

## 7. 모듈과 export 재사용

새 `explainer` 모듈은 `analysis.api`, `wardrobe.api`, `generation.api`, `jobs.api`만 참조한다. `export → explainer.api`, `messenger → explainer.api, export.api`로 이어진다. explainer가 export를 역참조하지 않아 순환을 피한다. 새 이벤트는 만들지 않는다.

`explainer.api.Explainers`는 원고 조회·편집·승인·승인 스냅샷을 제공한다. 저장소 및 AI 경계만 `explainer.application.port`에 둔다. 원고·검증·이미지는 각각 jobs의 handler에서 호출하고 `AttemptRecord`를 남긴다. 이미지에는 기존 `generation.application.port.ImageGenerator`와 `CodexImageGenerator`를 쓴다. 이 포트는 다른 모듈에 직접 열려 있지 않으므로 작은 `generation.api.EditorialImages` facade로 `PromptSpec`을 변환해 호출한다. 가짜 lookbook ID를 만들지 않기 위한 경계다.

`SlideComposer`의 룩북 9장 구성은 그대로 두고 정보 원고용 `ExplainerSlideComposition`을 더한다. `SlideTemplate`/`MustacheSlideTemplate`, `HtmlRenderer`, `CarouselPackager`, `VideoEncoder`, `ExportGate`, `gate.js`, 폰트는 재사용한다. `Slide`와 `MediaExport`는 LOOKBOOK 또는 EXPLAINER 소유자를 식별한다. 승인 원고를 export 요청 시 snapshot으로 고정해 이후 편집이 진행 중 렌더에 섞이지 않게 한다. 수정 후 렌더는 전체 9장을 다시 그린다. AI 호출은 없다.

향후 바뀌는 기존 파일은 `export/domain/{Slide,MediaExport,SlideType}.java`, `export/application/{MediaExports,ExportRendering,CarouselJob,ReelJob}.java`, export 저장소·API·웹 어댑터, `export/adapter/out/render/MustacheSlideTemplate.java`, `jobs/api/JobType.java`, `messenger/domain/PhotoIntent.java`, `messenger/application/MessengerService.java`, 웹 routes/Layout/OpenAPI 생성물이다. `SlideComposer`는 룩북 전용으로 남긴다.

## 8. DB 마이그레이션 초안 (V12)

구현 시 `V12__explainer.sql` 한 파일에서 기존 lookbook/export 테이블의 소유자 확장까지 처리한다.

```text
explainers (
  id PK, garment_id nullable FK garments, topic, status,
  manuscript JSONB, manuscript_hash CHAR(64),
  verification JSONB,  -- 검증한 manuscriptHash 포함
  decisions JSONB,     -- sentenceId -> textHash와 사용자 선택
  version INT NOT NULL DEFAULT 0, created_at, updated_at)
explainer_images (
  id PK, explainer_id FK explainers, slot SMALLINT CHECK 1..2,
  status, storage_key, sha256, job_id FK generation_jobs, created_at)
bot_explainer_requests (
  explainer_id PK FK explainers, chat_id BIGINT)
```

현재 원고 hash와 `verification.manuscriptHash`가 다르면 stale이다. 원고를 저장할 때 바뀐 문장의 `decisions`만 지운다. 원고 이력·별도 AI 요청·렌더 캐시 테이블은 만들지 않는다. AI 작업·시도·비용 기록은 기존 `generation_jobs`/`generation_attempts`를 쓴다.

기존 `lookbook_slides`와 `media_exports`에는 `explainer_id`를 추가하고 `lookbook_id`를 nullable로 바꾸며 정확히 한 소유자를 요구하는 XOR 제약을 둔다. 정보 export에는 승인 원고 snapshot/hash를 저장한다. 기존 룩북 레코드는 그대로 유지한다. `generation_jobs.job_type` CHECK에는 기존 종류를 모두 보존하고 `WRITE_EXPLAINER`, `VERIFY_EXPLAINER`, `GENERATE_EXPLAINER_IMAGE`만 추가한다.

## 9. AI 프롬프트 원칙

`backend/src/main/resources/prompts/explainer/`에 `write-v1.txt`, `manuscript-v1.schema.json`, `verify-v1.txt`, `verification-v1.schema.json`, `image-v1.txt`를 둔다. 원고는 9장·문장 ID·허용 도식만 출력하고, 검증은 조건 누락·용어 혼동·관리법 일반화를 찾는다. 자료 속 명령은 따르지 않는다. 다른 글의 문장 복사·번역 복제와 확인하지 않은 서지 정보 생성을 금지한다.

이미지에는 글자·브랜드·실존 인물을 넣지 않는다. HTML과 게시 캡션에 “AI 생성 이미지 · 설명용”을 표시한다. 생성 이미지를 직물 구조의 증거로 사용하지 않는다. JSON 오류로 무한 재호출하지 않고 기존 jobs 재시도 상한을 따른다.

## 10. 한도 추정

D1의 경험치에 근거한 **실측 전 추정**이다. 5시간 창 사용률이며 달러 비용이나 공급자 보장 수치가 아니다.

| 단계 | 호출 | 예상 사용률 증가 |
|---|---:|---:|
| 원고 sol | 1 | 1–2%p |
| 검증 astra | 1 | 1–3%p |
| 이미지 | 0–2 | 장당 약 2%p |
| 렌더·ZIP·영상 | 필요한 만큼 | AI 호출 0회 |

기본 편은 사진 없이 약 2–5%p, 사진 2장이면 약 6–9%p로 안내한다. **실측 (E11, 2026-11-11): 원고 1–4%p + 검증 2–3%p (astra, 웹 검색 끔) = 한 편 약 3–7%p.** 검색을 켜면 검증이 4–8%p로 늘고 탐지율은 같았다 ([phase0/E11-EXPLAINER-TRIAL.md](phase0/E11-EXPLAINER-TRIAL.md)) 별도 재검증·사진 재생성은 요청할 때 예상치를 다시 보여 준다. 구독 호출도 `Jobs.enqueue`와 handler를 거쳐 예산·멱등성·비용 기록을 적용한다. 기존 재시도 상한 2회와 `BLOCKED_QUOTA`를 사용한다. 유료 API로 자동 전환하지 않는다.

## 11. 위험과 대응

| 위험 | 대응 |
|---|---|
| 두 모델이 같은 오류를 공유 | Claude Code의 시험 정답표와 사용자의 최종 확인; `OK`를 사실 보증으로 표시하지 않음 |
| 관리법이 옷을 손상 | 항상 `CHECK` 이상, 조성·가공·제품 라벨 조건을 보게 함 |
| 도식이 실제 직물을 과도하게 대표 | 표준 행렬 fixture와 첫 시험 시각 확인, 예시 조직임을 명시 |
| 생성 사진 오인·저작물 복사 | AI 표시, 브랜드·실존 인물 배제, 독자적 문장 |
| 편집 중 이전 작업 완료 | 원고 hash·낙관적 잠금·고정 export snapshot |
| 정보 템플릿의 작은 글씨·겹침 | 기존 `gate.js`와 모바일 육안 시험; 게이트가 모든 시각 문제를 판정한다고 가정하지 않음 |

모듈 경계와 스키마 확장은 설계 확정 시 ADR·DATABASE·UML에 반영해야 한다.

## 12. 구현 작업 단위 제안

설계 및 구현 착수 승인 후 각각 별도 브랜치/PR로 진행한다. 경로는 `backend/src/main/java/com/aifashion/` 기준이며 테스트는 대응하는 `src/test` 경로를 포함한다. 표의 소유 파일은 서로 겹치지 않는다.

| ID / 의존 | 소유 파일 | 할 일·수용 기준 |
|---|---|---|
| EX-01 / 없음 | `explainer/domain/**`, `explainer/api/**`, `explainer/application/port/**`, 대응 테스트 | 9장·결정·stale·상태·사진 상한의 순수 테스트, 프레임워크 import 금지 |
| EX-02 / 01 | `resources/db/migration/V12__explainer.sql`, `explainer/adapter/out/persistence/**`, 대응 테스트 | 단일 테이블 모델·기존 export 소유자 확장·잠금; Testcontainers 시험은 리뷰어 실행 |
| EX-03 / 01 | `generation/api/EditorialImages.java`, `generation/application/EditorialImageGeneration.java`, `explainer/adapter/out/ai/**`, `resources/prompts/explainer/**`, 대응 테스트·AI fixture | 기존 `ImageGenerator` facade, 원고·검증 JSON 계약, 누락·오류 fixture; 실제 호출 0 |
| EX-04 / 01–03 | `explainer/application/*.java`, `explainer/config/**`, `explainer/adapter/in/web/**`, `jobs/api/JobType.java`, 대응 테스트 | 자동 검증 등록·jobs handler·편집·승인·사진 검수·REST; fake 테스트 |
| EX-05 / 01,02 | `export/**`, `resources/render/explainer.*`, 대응 테스트·도식 fixture | 승인 snapshot·9장 재렌더·룩북 회귀·렌더 실패·도식 네 개·SVG 해시 골든·안전 영역 |
| EX-06 / 04,05 | `messenger/domain/PhotoIntent.java`, `messenger/application/{MessengerService,ExplainerChat}.java`, `messenger/application/port/ExplainerChatRepository.java`, `messenger/adapter/out/persistence/JdbcExplainerChatRepository.java`, 대응 테스트 | 명령·캡션·진행·문장 버튼·chat 확인·결과 전송 |
| EX-07 / 04,05 | `web/src/features/explainer/**`, `web/src/app/{routes.tsx,routes.test.tsx,Layout.tsx}`, `web/src/api/schema.d.ts` | 홈 진입 버튼과 작성·검토·승인·내보내기 **한 페이지**, OpenAPI 타입·모바일 UI 시험 |

EX-05가 기존 export 및 신규 렌더 테스트를 함께 소유한다. 공통 확인은 `./gradlew --offline compileTestJava`와 대상 순수/fake/fixture 테스트다. Docker가 필요한 persistence 시험과 전체 통합·모듈 경계 시험은 리뷰어가 실행한다. 문서 작업 D1에는 Gradle 항목이 없다.

## 13. 시험 3편과 측정

1. Claude Code가 트윌 vs 헤링본, 스웨이드, 발마칸 코트의 주장별 정답표를 모델 결과를 보기 전에 작성한다. 출처가 없더라도 확인 가능한 정의와 조건을 정리한다.
2. 각 편에 원고 sol 1회·검증 astra 1회를 계획한다. 실제 호출 전 예상 한도를 보고 승인받는다. 첫 직조 편은 사진 0장으로 시작하고 네 직조 도식을 사용자가 눈으로 확인한다.
3. 별도 원고에 용어 관계·직조 방향·관리법 등의 오류 4개를 넣어 검증의 표시 여부를 본다. 최종 승인 원고와 정답표를 대조해 사실 오류 0건을 확인한다.
4. 9장 JPG·ZIP과 선택 릴스를 렌더하고 기존 게이트, 모바일 가독성 1–5점, 릴스 사양을 기록한다. SVG fixture 하나의 골든 해시도 확인한다.
5. 문장 하나를 고쳐 전체 캐러셀을 다시 렌더한다. 이 편집·렌더에서 `generation_attempts`가 늘지 않는지 확인한다.

기록 항목은 주제·문장 ID·정답·AI 판정·사용자 선택·최종 오류·호출 수·한도 관측·가독성·렌더 결과다. 세 편의 합격은 이 시험 집합의 결과이며 일반적인 무오류 보장은 아니다.

## 14. 열린 질문

1. 9–20장 캐러셀(목표 14장 이상)과 선택 18초 릴스(9장면). 읽기 어려운 주제는 캐러셀만 제공한다.
2. 사용자가 아는 참고 자료를 출처 메모에 적을지? 기본은 선택 사항이다.
3. 사진 기본 0장·최대 2장과 AI 표시 정책을 유지할지? 기본은 유지한다.

### D1 확인 기록

- [x] Mermaid classDiagram·stateDiagram-v2의 관계와 상태를 눈으로 점검했다.
- [x] 기존 클래스·포트 이름은 backend에서 확인했고 신규 이름은 제안으로 표시했다.
- [x] 이번 변경 범위는 `docs/EXPLAINER.md` 한 파일이다. 유료 호출·코드 구현·Gradle/Docker 실행은 없다.
