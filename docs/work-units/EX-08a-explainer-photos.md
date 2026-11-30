# EX-08a — 정보 콘텐츠 사진 생성·저장·검수 (Codex 작업 단위)

사용자 결정 2026-11-11: 정보 콘텐츠는 **도식 + AI 원단 사진** (편당 최대 2장, 질감용, 사용자가 보고 고름). 원고 쪽(사진 장 지정)은 EX-08b에서 끝났다:
`explainer.domain.PhotoSpec`, `SlideDraft.photo()`, `Manuscript.photoCount()`, `Explainer.photos()` (예산 0–2). 시험: [phase0/E11-EXPLAINER-TRIAL.md](../phase0/E11-EXPLAINER-TRIAL.md) "AI 원단 사진 시험".
기존 이미지 생성 경로를 재사용한다: `generation.application.port.ImageGenerator` + `generation.adapter.out.ai.CodexImageGenerator` (GPT Image 2, Codex, 6분 제한, 결과 회수). 기존 예: `generation/application/*Jobs*.java`.

## 범위

**generation 모듈 (작은 공개 입구만)**
- 신규 `generation/api/EditorialImages.java` + 구현 `generation/application/EditorialImageGeneration.java`: `Result generate(String promptText, Path workDir, String fileName)` → 기존 `ImageGenerator.generate(PromptSpec, List.of(), workDir, fileName)` 호출. Result(Path image, int width, int height, AttemptRecord attempt). 실패는 기존 예외를 그대로 넘기지 말고 `EditorialImages.Failure(FailureKind kind, String code, String message, AttemptRecord attempt)` (RuntimeException) 로. 모델은 기존 `app.codex.image-model`
- 이 입구는 jobs 핸들러에서만 부른다 (컨트롤러 금지)

**explainer 모듈**
- `domain/ExplainerImage.java` aggregate: id, explainerId, slideId, attempt(1..3), status `GENERATING|READY|ACCEPTED|REJECTED|FAILED`, storageKey, sha256, width, height, failure, createdAt, updatedAt, version.
  전이: `generating → ready(stored) | failed(code)`, `ready → accepted | rejected`. 같은 슬라이드의 새 시도가 생기면 이전 READY/ACCEPTED는 REJECTED
- `application/port/ExplainerImageRepository` (insert, update(낙관적 잠금), findById, forExplainer, latestForSlide), `application/port/ExplainerImageGenerator` (`Result generate(PhotoSpec photo, String imageId)`, Result(byte[] png, width, height, AttemptRecord)), 실패는 `ExplainerAiException`
- `adapter/out/ai/EditorialImageAdapter` — 위 포트 구현: 프롬프트 파일 `prompts/explainer/image-v1.txt`(신규) + brief, `generation.api.EditorialImages` 호출, 파일을 바이트로 읽어 돌려줌
- `prompts/explainer/image-v1.txt` (신규): `experiments/explainer/photos/twill.txt` 의 형식 그대로 (내장 이미지 도구로 새 이미지 1장, 작업 폴더에 `{fileName}` 저장, 다른 일 금지, 끝에 `SAVED:` 한 줄) + 고정 조건: 실제 사진 같은 직물·가죽 촬영, 세로 2:3, 화면을 꽉 채움, 글자·로고·워터마크·사람·손·얼굴 없음 + `BRIEF:` 다음에 `PhotoSpec.briefEn`
- `adapter/out/persistence/JdbcExplainerImageRepository` + 신규 `backend/src/main/resources/db/migration/V16__explainer_images.sql`: `explainer_images` 표 (위 필드, `(explainer_id, slide_id, attempt)` 유니크, `job_id`), `generation_jobs.job_type` CHECK 에 `GENERATE_EXPLAINER_IMAGE` 추가 (기존 종류 전부 유지 — V12 목록 + 새 것)
- `jobs/api/JobType.java`: `GENERATE_EXPLAINER_IMAGE(2)`
- 파일 저장: `platform.storage.FileStorage` 키 `explainers/{explainerId}/{imageId}.png`
- `application/ExplainerJobs.java`: 원고 작성 commit에서 PHOTO 장마다 이미지 1장(attempt 1)을 만들고 `GENERATE_EXPLAINER_IMAGE` 작업 등록 (검증 작업과 함께). 새 핸들러 `GenerateImage`: 이미지가 GENERATING이 아니면 끝, 성공 → 저장 후 READY, PERMANENT/POLICY 실패 → FAILED (+사유)
- `application/ExplainerService.java` + `api/Explainers.java`:
  - `acceptImage(explainerId, imageId)`, `regenerateImage(explainerId, slideId)` (슬라이드당 최대 3번째 시도까지, 넘으면 `EXPLAINER_PHOTO_LIMIT`; REVIEW·APPROVED 상태에서만; APPROVED였으면 REVIEW로 — `Explainer` 에 이미지 변경을 알리는 작은 메서드 추가 허용), `removePhotoSlide(explainerId, slideId)` (원고에서 그 PHOTO 장을 빼고 위치를 다시 매긴 원고로 `edit` — 규칙을 깨면 `EXPLAINER_INVALID_MANUSCRIPT` 그대로)
  - `approve`: 원고의 모든 PHOTO 장에 ACCEPTED 이미지가 있어야 한다, 아니면 `EXPLAINER_PHOTO_PENDING`
  - `Optional<InputStream> imageContent(UUID imageId)` (export·웹·텔레그램이 씀)
  - `ExplainerView` 에 `List<ImageView> images` 추가 (slideId, imageId, status, attempt, failure) — 슬라이드마다 가장 최근 시도만. 기존 생성자 호환용 보조 생성자 유지
- `adapter/in/web/ExplainerController.java`: `GET /api/v1/explainers/{id}/images/{imageId}` (image/png, 해당 explainer 소속만), `POST /api/v1/explainers/{id}/images/{imageId}/accept`, `POST /api/v1/explainers/{id}/slides/{slideId}/photo` (다시 만들기), `DELETE /api/v1/explainers/{id}/slides/{slideId}` (사진 장 빼기)

## 테스트 (실제 Codex 호출 0)
- 도메인: ExplainerImage 전이, 같은 슬라이드 새 시도 시 이전 것 REJECTED
- `ExplainerFlowIntegrationTest` 와 같은 방식의 새 통합 테스트 (가짜 writer가 PHOTO 장 1개 있는 원고를 내고, 가짜 `ExplainerImageGenerator` 가 작은 PNG를 냄): 쓰기 → 이미지 READY → 승인 전엔 `EXPLAINER_PHOTO_PENDING` → accept → 승인됨 / regenerate 3회 한도 / 사진 장 빼기 / 이미지 파일 GET
- `EditorialImageGeneration` 단위 테스트 (가짜 ImageGenerator)

## 하지 말 것
- 기존 `CodexImageGenerator`, 룩북 이미지 흐름, export 모듈, 웹 (EX-08c)
- 프롬프트 v3·스키마 v2 수정

CHECK: cd backend && ./gradlew test --tests 'com.aifashion.explainer.*' --tests 'com.aifashion.generation.*' --tests 'com.aifashion.ArchitectureTests' --tests 'com.aifashion.ModularityTests' -q
