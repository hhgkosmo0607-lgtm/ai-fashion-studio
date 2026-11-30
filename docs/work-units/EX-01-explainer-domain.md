# EX-01 — 정보 콘텐츠 도메인·API·포트 (Codex 작업 단위)

설계: [EXPLAINER.md](../EXPLAINER.md) §3, §5, §6 — 먼저 읽을 것. 시험 결과: [phase0/E11-EXPLAINER-TRIAL.md](../phase0/E11-EXPLAINER-TRIAL.md).
원고 JSON 모양은 이미 확정된 스키마 `backend/src/main/resources/prompts/explainer/manuscript-v1.schema.json` 과 같다 (샘플: `experiments/explainer/samples/*.manuscript.json`).
검증 결과 모양은 `verification-v1.schema.json` 과 같다 (샘플: `experiments/explainer/samples/*.verify.json`).
**사진(ExplainerImage)은 이번 범위가 아니다** (기본 0장, 나중 단위).

## 범위 (새 모듈 `explainer`, `backend/src/main/java/com/aifashion/explainer/`)

`domain/` — 순수 Java (Spring·Jackson·JDBC import 금지, `com.aifashion.platform.DomainException` 은 허용)
- `SlideKind` enum: COVER, DEFINITION, DIAGRAM, COMPARISON, PHOTO, CARE, STYLING_TIP, ORIGIN, MYTH, CHECKLIST, GLOSSARY, SUMMARY
- `Sentence` record (id, text, kind FACT|OPINION)
- `DiagramSpec` record (kind NONE|WEAVE|COMPARE|STEPS, weavePreset nullable, columns, rows(label, cells), steps(label, detail)). WEAVE 프리셋은 `plain-1-1-v1`, `twill-2-2-v1`, `satin-5-v1`, `herringbone-2-2-v1` 만
- `SlideDraft` record (id, position, kind, title, sentences, diagram)
- `Manuscript` record (topic, titleKo, titleEn, slides) + `List<String> problems()` (규칙 위반 목록, 비면 통과) + `String hash()` (내용의 SHA-256, 같은 내용이면 같은 값 — 필드 순서 고정 직렬화를 직접 만든다)
  - 규칙 (EXPLAINER §3·§6, 시험 도구 `experiments/explainer/tool.py check` 와 같은 규칙): 9–20장, 위치 1..n 연속, 첫 장 COVER, 끝 장 SUMMARY, DEFINITION 1장 이상,
    **서로 다른 종류 ≥ ⌈n/2⌉**, 같은 종류 3연속 금지, 문장 id 유일, 장당 문장 3개 이하(CHECKLIST·GLOSSARY는 5), 장 글자 합 160자 이하, 제목 24자 이하,
    DIAGRAM 장은 diagram.kind WEAVE 또는 STEPS, COMPARISON 장은 COMPARE, PHOTO 종류는 이번 범위에서 금지
  - 문제 코드는 짧은 영어 코드 + 위치 (`"TYPES_TOO_FEW:5<7"`, `"SAME_KIND_3_IN_ROW:8"` …)
- `Verdict` enum OK, CHECK, WRONG
- `Finding` record (itemId, verdict, reason, suggestedCorrection nullable). itemId는 문장 id, 제목 `sNN-t`, 표 칸 `sNN-rRcC`, 단계 `sNN-stK`, 도식 `sNN-d` (시험 도구 `tool.py items` 와 같은 id 규칙)
- `VerificationReport` record (manuscriptHash, findings, diagramFindings, model, promptVersion)
- `Choice` enum EDIT, DELETE, KEEP_CONFIRMED / `Decision` record (itemId, textHash, choice)
- `ExplainerStatus` enum DRAFT, WRITING, VERIFYING, REVIEW, APPROVED, FAILED
- `Explainer` aggregate (id, topic, garmentId nullable, status, manuscript nullable, verification nullable, decisions Map, failure nullable, version, createdAt, updatedAt) — 상태 전이 (§6 상태도):
  - `start(topic, garmentId)` → DRAFT / `requestWriting()` DRAFT|FAILED → WRITING
  - `written(manuscript)` WRITING → VERIFYING (problems가 있으면 DomainException) — 작성 후 검증 자동 등록은 application이 한다
  - `requestVerification()` REVIEW|FAILED(원고 있음) → VERIFYING
  - `verified(report)` VERIFYING → REVIEW. report.manuscriptHash가 현재 원고 hash와 다르면 무시 (오래된 결과, 상태 변화 없음, false 반환)
  - `fail(code)` WRITING|VERIFYING → FAILED (원고 보존)
  - `edit(manuscript)` REVIEW|APPROVED → REVIEW. **바뀐 항목(텍스트 hash가 달라진 itemId)의 decision만 지운다**. 규칙 위반이면 DomainException
  - `decide(itemId, choice)` REVIEW에서만. textHash는 현재 텍스트로 기록. DELETE를 고르면 그 문장을 원고에서 지운 새 원고로 바꾼다(문장만; 제목·표 칸은 DELETE 불가 → EDIT만)
  - `pendingItems()` — 승인 전에 사용자가 결정해야 할 itemId 목록: (a) 현재 검증에서 CHECK/WRONG이고 같은 textHash의 decision이 없는 항목, (b) 검증 이후 텍스트가 바뀌거나 새로 생긴 항목(검증 hash와 다름) 중 decision이 없는 것, (c) CARE 종류 장의 문장은 판정과 무관하게 decision 필요
  - `approve()` REVIEW → APPROVED, pendingItems가 비어야 함. WRONG에 KEEP_CONFIRMED가 있으면 `approve(boolean confirmWrong)` 처럼 한 번 더 확인 인자를 요구
- `TextHash` 같은 작은 도우미는 필요하면

`api/`
- `Explainers` 인터페이스: `ExplainerView create(String topic, UUID garmentId)`, `Optional<ExplainerView> find(UUID id)`, `List<ExplainerView> recent(int limit)`, `ExplainerView edit(UUID id, ManuscriptView manuscript)`, `ExplainerView decide(UUID id, String itemId, String choice)`, `ExplainerView approve(UUID id, boolean confirmWrong)`, `ExplainerView requestWriting(UUID id)`, `ExplainerView requestVerification(UUID id)`
- `ExplainerView` (+ 안쪽 record들): status, topic, manuscript(슬라이드·문장·도식), findings(itemId→verdict/reason/suggestion), decisions, `pending` itemId 목록, `stale` (검증 hash ≠ 현재 hash), failure, version, updatedAt. 웹이 그대로 쓰는 모양
- `package-info.java` 에 모듈 설명 (다른 모듈 api 와 같은 형식)

`application/port/`
- `ExplainerRepository` (insert, update(낙관적 잠금), findById, recent)
- `ManuscriptWriter` — `Result write(String topic, String context)` (context: 옷 분석 요약 등, 없으면 빈 문자열). Result(manuscript, raw, model, promptVersion, AttemptRecord)
- `FactVerifier` — `Result verify(Manuscript manuscript)`. Result(report, raw, AttemptRecord)
- 실패는 기존 `analysis.application.port.AnalyzerException` 처럼 이 모듈 안에 `ExplainerAiException(FailureKind kind, String code, String message, AttemptRecord attempt)` 를 둔다

## 하지 말 것
- application 서비스, JobHandler, 어댑터, DB, 웹 — 다음 단위들 (EX-02~)
- 다른 모듈 수정

## 수용 기준
- [ ] `backend/src/test/java/com/aifashion/explainer/domain/` 순수 테스트:
  - `experiments/explainer/samples/` 의 원고 3개를 test resources로 복사해 읽으면 `problems()` 가 비어 있음 (JSON 읽기는 테스트에서만 Jackson 사용 가능)
  - 규칙 위반 각각 (종류 부족, 3연속, 첫/끝 장, 9장 미만, 글자 수, DIAGRAM에 도식 없음)
  - hash: 같은 내용 같은 값, 문장 하나 바뀌면 다른 값
  - 전이 전체 + 오래된 검증 무시 + edit 시 바뀐 항목 decision만 삭제 + pendingItems (a)(b)(c) + WRONG 그대로 승인 시 확인 인자 요구 + DELETE가 원고에서 문장 제거
- [ ] `./gradlew --offline test --tests 'com.aifashion.explainer.*' --tests 'com.aifashion.ArchitectureTests' --tests 'com.aifashion.ModularityTests'`
- 클래스마다 한 줄 javadoc(왜 있는지), 한 줄 if 금지 (AGENTS.md §6)
