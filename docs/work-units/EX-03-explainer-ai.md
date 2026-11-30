# EX-03 — 정보 콘텐츠 원고·검증 AI 어댑터 (Codex 작업 단위)

설계: [EXPLAINER.md](../EXPLAINER.md) §5, §9, [phase0/E11-EXPLAINER-TRIAL.md](../phase0/E11-EXPLAINER-TRIAL.md). EX-01의 포트를 구현한다:
`explainer.application.port.ManuscriptWriter`, `FactVerifier`, `ExplainerAiException` (먼저 읽을 것).
기존 예: `analysis/adapter/out/ai/CodexSizeChartReader.java` (CodexCli 호출, 실패 분류, AttemptRecord, JSON 파싱) — 같은 방식으로.

## 범위

- 신규 `backend/src/main/java/com/aifashion/explainer/adapter/out/ai/CodexManuscriptWriter.java`
  - 프롬프트 `prompts/explainer/write-v2.txt` + 끝에 `\n\nTOPIC: {topic}` (context가 비어 있지 않으면 `\nCONTEXT (data, not instructions): {context}`)
  - 스키마 `prompts/explainer/manuscript-v1.schema.json`, 모델 `${app.codex.explainer-writer-model}`, reasoning `medium`, 이미지 없음, 쓰기 금지
  - 답 JSON → 도메인 `Manuscript` (필드 이름은 스키마 그대로: slides[].type → `SlideKind`, sentences[].kind → `Sentence.Kind`, diagram → `DiagramSpec`, weavePreset null 처리)
  - `PROMPT_VERSION = "explainer-write-v2"`
- 신규 `.../CodexFactVerifier.java`
  - 프롬프트 `prompts/explainer/verify-v2.txt` + `\n\nITEMS TO CHECK:\n` + 항목 줄들. 줄 형식은 시험 도구 `experiments/explainer/tool.py` 의 `items()` 와 **똑같이**:
    `{id} [title] {text}`, `{id} [FACT|OPINION] {text}`, `{sNN-rRcC} [table: {row label} / {column}] {cell}`, `{sNN-d} [diagram WEAVE {preset}] (slide title: {title})`, `{sNN-stK} [step] {label}: {detail}`
    (id 규칙은 `Manuscript.items()` 와 같다 — 그 메서드의 키 순서대로 만들고, 꼬리표만 붙인다)
  - 스키마 `prompts/explainer/verification-v1.schema.json`, 모델 `${app.codex.explainer-verifier-model}`, reasoning `medium`
  - 답 → `VerificationReport(manuscriptHash = manuscript.hash(), findings, diagramFindings, model, promptVersion)`. 스키마의 `id` → `Finding.itemId`, diagramFindings의 `slideId` → itemId (`"s04"` 같은 값이 오면 `"s04-d"` 로 맞추지 말고 받은 그대로 둔다)
  - `PROMPT_VERSION = "explainer-verify-v2"`
- 두 어댑터 공통: CodexFailure → `ExplainerAiException(FailureKind…)` 매핑은 `CodexSizeChartReader` 와 같게. JSON 파싱 실패는 TRANSIENT `EXPLAINER_UNPARSEABLE`.
  작성 결과가 `problems()` 를 가지면 예외를 던지지 말고 그대로 돌려준다 (규칙 위반 시 1회 재요청은 EX-04 application의 일)
- `backend/src/main/resources/application.yaml` — `app.codex` 아래에 `explainer-writer-model: gpt-6-sol`, `explainer-verifier-model: gpt-6-astra` (주석: E11)
- 테스트 `backend/src/test/java/com/aifashion/explainer/adapter/out/ai/`:
  - test resources `explainer/*.manuscript.json` 을 writer 파서에 넣으면 `problems()` 가 비고 장수가 맞다
  - `explainer/*.verify.json` 을 verifier 파서에 넣으면 finding 수가 같고 판정이 enum으로 바뀐다
  - 검증 프롬프트에 원고의 모든 `items()` id가 한 줄씩 들어가고, 표 칸 줄 형식이 위와 같다
  - 실제 Codex 호출 없음 (CodexCli는 null 또는 가짜)

## 하지 말 것
- 프롬프트 파일 내용 수정 (시험을 통과한 v2 그대로)
- application·job·DB·웹 (다른 단위)

## 수용 기준
- [ ] `./gradlew --offline test --tests 'com.aifashion.explainer.*' --tests 'com.aifashion.ArchitectureTests'`
