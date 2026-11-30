# EX-05 — 정보 콘텐츠 렌더링·도식·내보내기 (Codex 작업 단위)

설계: [EXPLAINER.md](../EXPLAINER.md) §3, §4, §7, [RENDERING-PIPELINE.md](../RENDERING-PIPELINE.md) §2.0·§4. 기존 룩북 export 흐름(`SlideComposer`, `SlideComposition`,
`MediaExports`, `CarouselJob`, `ReelJob`, `ExportRendering`, `MustacheSlideTemplate`, `slide.mustache`, `gate.js`)을 먼저 읽을 것.
explainer 쪽은 `explainer.api.Explainers` / `ExplainerView` / `ManuscriptView` 만 쓴다 (승인된 것만 내보낸다: status `APPROVED`).

## 결과물

1. **소유자 확장**: 슬라이드와 내보내기가 룩북 **또는** 정보 콘텐츠에 속한다
   - 신규 `backend/src/main/resources/db/migration/V13__export_owner.sql`: `lookbook_slides`, `media_exports` 에 `explainer_id UUID REFERENCES explainers(id)` 추가,
     `lookbook_id` NOT NULL 해제, **정확히 하나의 소유자** XOR CHECK, 정보 콘텐츠용 유니크 `(explainer_id, format, position)`, 슬라이드 유형 CHECK에 정보 콘텐츠 유형 추가(아래), 위치 CHECK 1..20 유지
   - `export/domain/Slide`, `MediaExport`: 소유자를 값 객체 `ExportOwner(Kind LOOKBOOK|EXPLAINER, UUID id)` 로. 기존 룩북 코드와 데이터는 LOOKBOOK으로 그대로 동작해야 한다
   - `ExportRendering.finished`: LOOKBOOK일 때만 `Lookbooks.advanceTo(...EXPORTED)`
2. **정보 콘텐츠 슬라이드 구성**: 신규 `export/application/ExplainerSlideComposition.java` + 순수 `export/domain/ExplainerSlideComposer.java`
   - 4:5: 승인 원고의 장 그대로 n장 (위치 1..n), `SlideType` 에 `EX_` 접두 유형 12개 추가 (`EX_COVER`, `EX_DEFINITION`, `EX_DIAGRAM`, `EX_COMPARISON`, `EX_PHOTO`, `EX_CARE`, `EX_STYLING_TIP`, `EX_ORIGIN`, `EX_MYTH`, `EX_CHECKLIST`, `EX_GLOSSARY`, `EX_SUMMARY`)
   - 9:16 릴스: 최대 9장면 = 표지 + 요약 + 그 사이에서 **종류가 겹치지 않게** 앞에서부터 고른 최대 7장 (원고 순서 유지)
   - content 맵: title, sentences(문장 텍스트), diagram(아래), kicker(`"%02d / %02d"`), topic, titleEn(표지)
   - `MediaExports.slides(...)` 의 장수 검사: 룩북은 지금처럼 16/9, 정보 콘텐츠는 4:5 9–20장, 9:16 3–9장면
   - `ReelJob.motion`: EX_ 유형은 모두 STILL (도식·글이 흔들리지 않게)
3. **템플릿**: 신규 `backend/src/main/resources/render/explainer.mustache`, `explainer.css`. `MustacheSlideTemplate` 이 EX_ 유형이면 이 템플릿을 고른다
   - 같은 폰트·색 변수(룩북과 같은 매거진 톤: 아이보리 바탕, 코코아 강조, 세리프 제목). 4:5와 9:16 둘 다 (9:16은 기존 안전 영역 규칙)
   - 유형별 배치: COVER(큰 제목+영문 부제+주제), DEFINITION(큰 정의 문장), DIAGRAM(도식 위, 문장 아래), COMPARISON(표), ORIGIN/MYTH/CARE/STYLING_TIP(번호·아이콘 없이 제목+문장, MYTH는 "오해 / 실제" 두 칸), CHECKLIST(체크 표시 목록), GLOSSARY(용어—설명 2열), SUMMARY(번호 매긴 3줄)
   - 모든 글 요소는 `.t` 클래스, 넘칠 수 있는 상자는 `.box` → 기존 `gate.js` 가 검사한다. 사용자 글은 Mustache 이스케이프 (`{{ }}`), SVG는 서버가 만든 문자열만 `{{{ }}}`
   - "AI 생성" 표시는 사진 장에만 (이번엔 사진 없음 → 표시 없음)
4. **도식** 신규 `export/adapter/out/render/DiagramRenderer.java` (같은 입력 → 같은 바이트)
   - WEAVE (SVG, 12×12 칸, 칸 하나 = 정사각형, 경사(세로실)가 위면 `--cocoa` 칸, 위사(가로실)가 위면 아이보리 칸, 칸 사이 1px 선). **행은 아래에서부터 r=0**, 열 c=0 왼쪽:
     - `plain-1-1-v1`: 경사 위 ⇔ (r + c) mod 2 = 0
     - `twill-2-2-v1` (오른쪽 위로 오르는 능선): 경사 위 ⇔ (c − r) mod 4 ∈ {0, 1}
     - `satin-5-v1` (5매, 이동수 2): 경사 위 ⇔ (c − 2r) mod 5 = 0 (한 줄에 한 점만)
     - `herringbone-2-2-v1`: 열을 폭 6의 띠로 나눈다 (띠 b = ⌊c / 6⌋). b 짝수: (c − r) mod 4 ∈ {0, 1}, b 홀수: (c + r) mod 4 ∈ {2, 3} (방향이 바뀌며 경계에서 한 칸 어긋남 = 헤링본의 "끊김")
     - 아래에 작은 범례: "■ 경사가 위 · □ 위사가 위" (HTML 텍스트 층, `.t`)
   - COMPARE: HTML 표 (머리행 = columns, 행 머리 = label), 칸 글자는 이스케이프
   - STEPS: 번호 원 + 라벨 + 설명, 세로로 쌓은 HTML (화살표는 CSS)
5. **API·웹 진입점**: `export/api/ExportCommands` 에 `composeExplainer(UUID)`, `explainerSlides(UUID)`, `requestExplainerExport(UUID, String kind)`, `explainerExports(UUID)` 추가 + `ExportCommandsFacade`, `ExportController` 에 `/api/v1/explainers/{id}/slides` (GET 목록, POST 구성), `/api/v1/explainers/{id}/exports` (GET, POST kind=CAROUSEL|REEL). 승인 안 된 원고면 `EXPLAINER_NOT_APPROVED` (409)
   - 구성은 승인 원고의 **스냅샷**을 슬라이드 content로 저장한다 (이후 원고를 고쳐도 이미 구성한 슬라이드는 그대로, 다시 구성하면 바뀜)

## 테스트

- `DiagramRendererTest`: 네 프리셋 행렬을 위 식대로 검사 (예: twill 각 행에서 위 칸이 2개씩 연속, 위 행으로 가면 오른쪽으로 1칸 이동 / satin 한 줄에 1점, 같은 열에 다시 오기까지 5줄 / herringbone 띠 경계에서 방향 반전) + twill SVG 바이트 SHA-256 골든 값(처음 실행 값 고정)
- `ExplainerSlideComposerTest`: 표본 원고 3개(test resources `explainer/*.manuscript.json`, 읽기 도우미 `SampleManuscriptsTest.read`) → 4:5 장수=원고 장수, 9:16 ≤ 9장면이고 종류 중복 없음, 첫/끝 = 표지/요약
- 실제 Chromium 렌더 (기존 `RenderPipelineTest` 와 같은 방식, 새 테스트 클래스): 표본 3편의 모든 4:5 장과 9:16 장면 → **렌더 게이트 문제 0**, PNG를 `build/render-check-explainer/{주제}-{NN}.png` 로 저장
- 룩북 회귀: 기존 export 테스트·`GenerationFlowIntegrationTest` 그대로 통과, 기존 룩북 슬라이드 데이터가 V13 뒤에도 읽힘 (Testcontainers 테스트는 컴파일만 해도 됨 — 리뷰어 실행)

## 하지 말 것
- `gate.js`, 폰트, 룩북 템플릿(`slide.mustache/css`)의 기존 유형 모양 변경
- explainer 모듈 수정 (api만 사용)

## 수용 기준
- [ ] `./gradlew --offline test --tests 'com.aifashion.export.*' --tests 'com.aifashion.ArchitectureTests' --tests 'com.aifashion.ModularityTests'` (샌드박스에서 Gradle이 안 되면 요약에 적기)
