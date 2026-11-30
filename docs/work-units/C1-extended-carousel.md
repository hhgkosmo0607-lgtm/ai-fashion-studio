# C1 — 룩북 캐러셀 16장 (Codex 작업 단위)

설계: [RENDERING-PIPELINE.md §2.0](../RENDERING-PIPELINE.md) — 먼저 읽을 것. 4:5 캐러셀만 9장 → 16장. **9:16 릴스 9장면은 그대로**.
추가 AI 호출 없음 (이미 있는 코디 사진과 코디 데이터만 사용).

## 범위

백엔드 (`backend/src/main/java/com/aifashion/` 기준)
- `export/domain/SlideType.java` — `OUTFIT_DETAIL`, `CLOSING` 추가
- `export/domain/Slide.java` — 위치 상한 9 → 20 (인스타 캐러셀 최대, 정보 콘텐츠도 20까지 씀). 메시지도 "1..20" (추가 2026-11-11: Codex가 범위 충돌로 멈춤 → 범위에 넣음)
- 신규 `backend/src/main/resources/db/migration/V11__carousel_slides.sql` — `lookbook_slides` 의 `lookbook_slides_position_check` 를 1..20 으로, `lookbook_slides_slide_type_check` 에 `OUTFIT_DETAIL`, `CLOSING` 추가 (DROP CONSTRAINT 후 같은 이름으로 ADD). 기존 데이터는 그대로 유효
- `export/domain/SlideComposer.java` — 4:5는 §2.0 표의 16장, 9:16은 지금의 9장 그대로. `Look`에 `rationale` 추가.
  OUTFIT_DETAIL 내용: number, titleKo, items(slot 한글 이름 포함, 기존 outfit과 같은 형식), rationale(최대 2문장, 120자 넘으면 문장 단위로 자름), `zoom` = 1.8, 초점 cropX 50 / cropY 32.
  CLOSING 내용: heading `"6 Looks · " + anchorTitleEn`, headingKo `anchorNameKo + " 6가지 코디"`, looks: [{number, titleKo, assetId}] 6개. 클래스 javadoc 갱신
- `export/application/SlideComposition.java` — Look 생성 시 rationale 전달, 주석의 "nine" 수정
- `export/application/MediaExports.java` — `slides(...)` 의 `size() != 9` 를 형식별 기대 장수로 (4:5 = 16, 9:16 = 9). 기대 장수는 `SlideComposer` 상수로
- `export/application/ExportRendering.java` — CLOSING 슬라이드는 사진 6장을 써야 한다. 지금 렌더링이 슬라이드당 `assetId` 사진 한 장을 작업 폴더에 넣는 구조라면, CLOSING의 6개 assetId 사진도 같은 방식으로 넣고 템플릿에 경로를 준다 (같은 `assets/<id>.png` 규칙)
- `export/application/CarouselJob.java` — 주석 "nine" 수정 (동작은 장수 무관이어야 함)
- `export/adapter/out/render/MustacheSlideTemplate.java` — 새 유형 렌더에 필요한 값 전달 (zoom, closing 사진 경로)
- `backend/src/main/resources/render/slide.mustache`, `slide.css` — OUTFIT_DETAIL (확대 사진: `transform: scale(var(--zoom))` + `transform-origin: var(--photo-x) var(--photo-y)` 또는 같은 효과, 텍스트는 `.t` 클래스와 `.box` 규칙을 지켜 렌더 게이트가 검사하게), CLOSING (3×2 격자 + 제목). 기존 4개 유형의 출력은 **바뀌지 않아야** 한다
- `messenger/application/MessengerService.java` — `deliver()` 의 `photos.size() != 9` 제거 (1장 이상이면 됨), 정렬된 순서 유지
- `messenger/adapter/out/telegram/TelegramClient.java` — `sendFiles` 가 10장 넘으면 10장씩 나눠 여러 앨범으로 보낸다 (캡션은 첫 앨범에만). 한 장이면 기존 단일 전송
- 테스트: `export/domain` 의 컴포저 테스트 (16/9 장수, 위치 1–16 연속, 유형 순서, detail의 zoom·rationale 자르기, closing 6개), `RenderPipelineTest`(실제 Chromium) 기대 장수 갱신 — 새 유형도 렌더 게이트 문제 0, `TelegramClient` 10장 초과 분할 테스트, `MessengerServiceTest` 의 9장 가정 수정

웹
- `web/src/features/results/ResultsPage.tsx` — "(9장)", "사진 9장 저장" 을 실제 파일 수로 (`slides.length`)
- `web/src/features/lookbook-editor/LookbookEditorPage.tsx` — 안내 문구 "캐러셀 9장" → "캐러셀 16장", 새 유형 이름(한글: 디테일, 마무리)이 목록에 나오게. 편집 화면이 유형별 한글 이름 표를 쓰면 거기에 추가

## 지키지 말아야 할 것 (하지 말 것)

- 9:16 릴스 구성, `ReelTimeline`, `ReelJob` 변경 금지
- 새 이미지 생성, 새 AI 호출 금지
- `gate.js`, 폰트 변경 금지

## 수용 기준

- [ ] `./gradlew --offline test --tests 'com.aifashion.export.*' --tests 'com.aifashion.messenger.*' --tests 'com.aifashion.ArchitectureTests'` (실제 Chromium 렌더 테스트가 샌드박스에서 안 되면 컴파일만 하고 요약에 적기)
- [ ] `cd web && npx tsc -b`
- [ ] 기존 COVER/OUTFIT/COLOR_GUIDE/LAYERING_GUIDE 의 content 맵이 바뀌지 않았음을 테스트로 확인 (기존 테스트 통과)
