# EX-08c — 사진 장 렌더링과 웹 검수 화면 (Codex 작업 단위)

EX-08a에서 사진 생성·저장·검수 API가 생겼다: `explainer.api.Explainers` 의 `acceptImage`, `regenerateImage`, `removePhotoSlide`, `imageContent(imageId)`,
`ExplainerView.images` (slideId, imageId, status, attempt, failure), 웹 API `ExplainerController` (`GET /explainers/{id}/images/{imageId}`, `POST .../images/{imageId}/accept`,
`POST .../slides/{slideId}/photo`, `DELETE .../slides/{slideId}`). 원고의 PHOTO 장: `ManuscriptView.Slide.photo()` (purpose, briefEn), 문장 = 한글 캡션.
기존 정보 콘텐츠 렌더(EX-05): `ExplainerSlideComposer`, `ExplainerSlideComposition`, `MustacheSlideTemplate`, `explainer.mustache/css`, `ExportRendering`. 웹(EX-07): `web/src/features/explainer/`.

## 범위

**export (백엔드)**
- `ExplainerSlideComposer`: PHOTO 장 content에 `imageId` (해당 슬라이드의 ACCEPTED 이미지, `ExplainerView.images` 에서) 를 넣는다. 승인된 원고만 구성하므로 ACCEPTED가 없으면 `EXPLAINER_NOT_APPROVED` 와 같은 409 오류 코드 `EXPLAINER_PHOTO_MISSING`
- `ExportRendering`: EX_PHOTO 장이면 `Explainers.imageContent(imageId)` 바이트를 작업 폴더 `assets/{imageId}.png` 로 넣고 템플릿에 경로 전달 (룩북 사진과 같은 방식)
- `explainer.mustache` / `explainer.css`: EX_PHOTO 배치 — 사진이 위 약 75%를 꽉 채움 (`object-fit: cover`), 아래 아이보리 띠에 제목·캡션 문장, 오른쪽 아래 작은 **"AI 생성 이미지 · 설명용"** (`.t`, 18px 이상, 사진 위가 아니라 띠 안). 9:16도 안전 영역 지킴. 글은 `{{ }}` 이스케이프
- `ExplainerSlideComposition.java`: composer에 승인된 사진 정보(`ExplainerView.images`)를 넘기도록 호출부 수정 (추가 2026-11-11: Codex가 범위 밖이라 멈춤 → 범위에 넣음)
- `MustacheSlideTemplate.java`: EX_PHOTO면 사진 경로를 템플릿에 넘김 (같은 이유로 범위에 넣음)
- `ReelJob`: EX_PHOTO 는 다른 EX_ 유형처럼 STILL (그대로)
- 테스트: `ExplainerSlideComposerTest` 에 PHOTO 장 imageId 확인, 실제 Chromium 렌더 테스트(`ExplainerRenderPipelineTest`)에 PHOTO 장 1개를 가진 원고 추가 → 렌더 게이트 0, PNG 저장. 사진 파일은 테스트에서 만든 작은 PNG

**web**
- `web/src/features/explainer/ExplainerPage.tsx` (+css): PHOTO 장 카드에 이미지 미리보기 (`/api/v1/explainers/{id}/images/{imageId}`), 상태별 — GENERATING "사진을 만드는 중 (1–2분)"(3초마다 새로고침), READY → [쓰기] [다시 만들기 (남은 n번)] [빼기], ACCEPTED "사용함" + [다시 만들기], FAILED 사유 + [다시 만들기]. [빼기]는 확인 대화상자 후 DELETE (원고 규칙을 깨면 서버 오류 문구 표시)
- 승인 버튼 옆 안내: 받아들이지 않은 사진이 있으면 "사진을 먼저 골라 주세요"
- 새로 만들기 폼(`ExplainerListPage.tsx`): "원단 사진 넣기" 체크 (기본 켬 = photos 2, 끄면 0) → `POST /explainers {topic, garmentId, write:true, photos}`
- `web/src/features/explainer/types.ts` 대신 생성 타입 `web/src/api/schema.d.ts` 의 `ExplainerView` 를 쓰도록 바꾼다 (생성 타입은 이미 최신: 필요하면 `npm run api` 는 리뷰어가 다시 함)
- `web/src/api/errors.ts`: `EXPLAINER_PHOTO_PENDING`, `EXPLAINER_PHOTO_LIMIT`, `EXPLAINER_PHOTO_MISSING`, `EXPLAINER_PHOTOS` 한국어
- 테스트: `ExplainerPage.test.tsx` 에 READY 사진 [쓰기] → accept 호출, 남은 횟수 표시, GENERATING 안내

## 하지 말 것
- explainer 모듈 수정 (api 사용만), `gate.js`, 폰트, 룩북 템플릿

CHECK: cd backend && ./gradlew test --tests 'com.aifashion.export.*' --tests 'com.aifashion.ArchitectureTests' --tests 'com.aifashion.ModularityTests' -q
CHECK: cd web && npx tsc -b && npx vitest run
