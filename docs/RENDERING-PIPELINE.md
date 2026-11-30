# RENDERING PIPELINE — AI Fashion Studio

> **2026-11-27**: 9:16 장은 없다. 릴스는 4:5 캐러셀 장을 이어 붙인 영상이고 (2026-11-20), 아래의 9:16 레이아웃·안전 영역 설명은 처음 설계의 기록이다.
>
> **구현 반영 (2026-11-07)**: `export` 모듈. 템플릿 `render/slide.mustache` + `slide.css` (4:5 분할형, 9:16 텍스트 띠 + 28px 테두리 사진), 사진 위치는 크롭 박스 대신 초점 `cropX/cropY`(%, CSS object-position). 렌더 게이트(`render/gate.js`): 폰트 로드 실패, 넘침, 18px 미만, 9:16 안전 영역. 릴스: 사진 층 2배 해상도 미세 줌 + 투명 글자 층 고정 → 장면별 클립 → xfade 8회 → BT.709 → 540프레임 검증. 실제 결과 `samples/`.

> Draft v0.1 · 2026-11-03
> 원칙: **이 문서의 모든 단계는 이미지 생성 API를 호출하지 않는다.** 입력은 선택된 `GeneratedAsset`과 슬라이드 내용(텍스트)뿐이다.

## 1. 흐름

```
선택된 에셋 (2:3 원본, ≥2000px 높이)
      │
      ▼
[ComposeSlides]  포맷별 9장 슬라이드 레코드 (template_key, crop_box, content)
      │                 ├─ CAROUSEL_4x5 (1080×1350)
      │                 └─ REEL_9x16   (1080×1920)
      ▼
[Mustache → HTML]  slide.html + theme.css + 셀프 호스팅 폰트 + 에셋 (로컬 경로)
      │
      ▼
[Playwright Chromium]  viewport = 출력 크기, deviceScaleFactor
      │   ├─ 렌더 게이트: 폰트 로드, 넘침, 겹침, 최소 글자 크기 (QUALITY-GATES §4)
      │   ├─ CAROUSEL: 스크린샷 → PNG → JPEG 인코딩 (q=92, sRGB, 4:4:4)
      │   └─ REEL: 장면마다 레이어 2장 → photo.png (사진만), overlay.png (텍스트, 투명 배경)
      ▼
[FFmpeg]  REEL만: 장면별 미세 줌(사진 레이어만) + 오버레이 + 크로스페이드 → MP4
      ▼
[Verify]  JPG 크기와 색공간 / ffprobe 길이, 프레임 수, 코덱 → media_exports.probe
      ▼
[Store]  exports/{exportId}/slide-01.jpg … carousel.zip, reel.mp4
```

`render_hash`가 바뀌지 않은 슬라이드는 다시 렌더링하지 않는다. 텍스트 1개를 고치면 해당 슬라이드만 다시 렌더링하고, ZIP과 MP4만 다시 조립한다.

## 2. 슬라이드 구성 (레퍼런스 분석 → 분리)

레퍼런스는 여러 요소가 한 장에 모인 합본 포스터다. 이를 Instagram 9장으로 나눈다.

| # | 유형 | 4:5 레이아웃 | 9:16 레이아웃 | 레퍼런스의 대응 요소 |
|---|---|---|---|---|
| 1 | COVER | 커버 사진 풀블리드, 좌하단 세리프 대제목 (예: "Suede Coat"), 부제 "Color Styling Guide", 하단 그라데이션 | 동일 + 상단 여백에 시리즈 표기, 하단 안전 영역 위에 제목 | 좌측 대형 커버 |
| 2–7 | OUTFIT | **분할형** (`outfit.split.v1`, 기본): 오른쪽 사진 672×1350 (전신이 잘리지 않음), 왼쪽 408px 아이보리 칼럼에 번호 "01", 코디 제목(한글), 한 줄 설명, 컬러칩 4–5개 세로 배치. 변형: 풀블리드 + 하단 그라데이션 텍스트 (`outfit.fullbleed.v1`, 상반신 위주 컷용) | 위쪽 텍스트 블록 y=220–460 (안전 영역 바로 아래), 사진 1080×1460 (y=460–1920). 아래 420px 비안전 영역에는 사진만 둔다 | 01–08 카드 |
| 8 | COLOR_GUIDE | 짙은 브라운 배경, "코트와 어울리는 포인트 컬러" + 6색 칩과 이름 (EN/KO, 설명) + 하단 "색 조합 레시피" 5줄 | 같은 내용을 세로로 넉넉하게 배치 | 좌측 컬러 리스트 + 하단 레시피 |
| 9 | LAYERING_GUIDE | 아이보리 배경, "레이어링 예시" 아이템 5개 + "+" 기호 + 이름. 이미지 소스는 D-05에 따름 (기본: 컬러 실루엣 아이콘 + 텍스트) | 세로 2열 | 하단 레이어링 예시 |

### 2.0 확장 캐러셀 16장 (개정 2026-11-11)

사용자: "꼭 20장일 필요는 없는데 꽉 차게 많이, 모든 게시글이". 인스타그램 앱 캐러셀은 최대 20장 (2024-08 확장, 앱 업로드 기준. API는 10장 — 이 앱은 자동 게시를 하지 않는다).
**추가 AI 비용 없이** 이미 만든 사진과 데이터로 장을 늘린다. 4:5 캐러셀만 늘리고, 9:16 릴스는 기존 9장면(위 표)을 그대로 쓴다.

| # | 유형 | 내용 | 비용 |
|---|---|---|---|
| 1 | COVER | 위 표와 같음 | 0 |
| 2, 4, 6, 8, 10, 12 | OUTFIT | 코디 n의 전신. 왼쪽 칸 아래에 **COLOR RECIPE**: 코디 색 3–4가지를 큰 띠로 쌓고 한글·영문 이름 (글자색은 바탕 밝기로 자동). 9:16은 한 줄 띠 (개정 2026-11-11, 사용자 "코디 옆쪽에 색조합을 바로"). **배치는 코디마다 번갈아**: 1·4 글 왼쪽, 2·5 글 오른쪽, 3·6 갤러리(2:3 사진을 자르지 않고 가운데, 아래 띠에 제목과 색) | 0 |
| 3, 5, 7, 9, 11, 13 | OUTFIT_DETAIL | **같은 코디 사진을 1.8배 확대**한 상반신·소재 클로즈업 (`zoom`, 초점 `cropX 50 / cropY 32` 기본, 편집 화면에서 조정) + 코디 색 조합 가로 띠 + 아이템 목록(슬롯 이름 포함) + 스타일링 근거 한두 문장 (코디 `rationale`) | 0 |
| 14 | COLOR_GUIDE | 위 표와 같음 | 0 |
| 15 | LAYERING_GUIDE | 위 표와 같음 | 0 |
| 16 | CLOSING | 6개 코디 썸네일 3×2 격자 + "6 Looks · {앵커 이름}" + 코디 제목 6개. 마무리 장 | 0 |

- 장수 규칙: 빈 장이나 같은 말 반복으로 채우지 않는다. 6장 코디 구조에서 16장이 의미 있는 최대다 (20장까지 여유)
- 확대 화질: 원본 1024×1536에서 1.8배 확대 영역은 약 570×850px → 1080×1350 업스케일. 육안 검사(G6)에서 흐림이 보이면 배율을 1.5로 낮춘다
- 파일 이름 `NN-type.jpg` (01–16), ZIP 16장. 텔레그램 앨범은 한 번에 10장까지라 10장 + 6장 두 앨범으로 보낸다
- 정보 콘텐츠(F11)는 [EXPLAINER.md](EXPLAINER.md)의 9–20장 규칙을 따른다

### 2.1 크롭 규칙
- **원본은 1024×1536 고정** (E0 결과: 구독 방식은 크기 지정 불가). 아래 비율 계산은 그대로 유효하고, 9:16 사진은 폭 1024px + 좌우 28px 아이보리 테두리로 확대 없이 배치한다. 단, E0 6장 모두 발끝이 높이 96–97%에 있어 9:16에서 높이 90%만 쓰면 발이 잘린다 → E6에서 해결 (와이드 컷 프롬프트 또는 사진 영역 높이 확대)
- (이전 목표) 최소 1344×2016 (원본 폭 w, 높이 1.5w로 표기)
- 4:5 분할형 사진 영역 672×1350 (비율 0.50) → 원본 높이 100%를 쓰고 폭의 약 75%를 쓴다. 피사체가 폭 가운데 55% 안에 있으면 안전
- 9:16 사진 영역 1080×1460 (비율 0.74) → 원본 폭 100%, 높이의 약 90%를 쓴다. 피사체가 높이 10–92% 안에 있으면 위아래 약 4% 여유
- 커버 4:5 풀블리드 (1080×1350) → 원본 폭 100%, 높이 83%
- 필요한 원본 해상도: 9:16 사진 폭 1080px → 원본 폭 ≥ 1080, 4:5 사진 높이 1350px → 원본 높이 ≥ 1350. 1344×2016이면 둘 다 만족 (업스케일 없음)
- 크롭 비율을 계산한 결과는 Phase 0 E6에서 실제 이미지로 검증한다 (모델이 프롬프트의 구도 지시를 지키는지가 관건)
- 모델 bbox (품질 평가의 VLM이 제공)를 이용해 머리와 발이 잘리지 않는 `CropBox`를 자동으로 계산한다. 불가능하면 `crop_warning`을 표시한다
- 사용자는 S7 편집기에서 드래그로 크롭 위치만 조정할 수 있다 (확대 범위 100–115%)
- **업스케일 금지 규칙**: 출력 픽셀 1개에 원본 픽셀이 1.0개 미만이면 (확대가 필요하면) 경고를 낸다

## 3. 타이포그래피와 테마

| 역할 | 폰트 (OFL, 셀프 호스팅) | 사용처 |
|---|---|---|
| 영문 디스플레이 | Bodoni Moda 또는 Cormorant Garamond | 커버 제목, 코디 영문명 |
| 한글 제목 | Noto Serif KR (SemiBold) | 코디 제목 "버건디 클래식" |
| 한글 본문 | Pretendard (Regular/Medium) | 설명, 컬러 이름 |
| 숫자 | Cormorant Garamond (lining) | "01" |

- 한글 줄바꿈: `word-break: keep-all; line-break: strict;`, 제목은 `text-wrap: balance`
- 최소 글자 크기 (1080px 기준): 본문 26px, 컬러칩 라벨 22px, 제목 44px 이상 → 휴대폰 화면(약 390pt 폭)에서 본문이 약 9.4pt
- 색 토큰: `--paper:#F3EEE6; --ink:#2A1F1A; --cocoa:#3B2418; --rule:#CDBFAE` (프리셋별 테마)
- 여백: 바깥 64px (4:5), 텍스트 블록 간격 8의 배수 그리드
- AI 표시 (D-07): 슬라이드 하단 오른쪽 18px, 불투명도 60% — "AI-generated styling image"
- 폰트 서브셋: 한글 폰트는 KS X 1001 2,350자 + 사용자 입력 문자를 동적으로 확인. 로드되지 않은 글리프가 있으면 렌더 게이트 FAIL

## 4. Chromium 렌더링 (Playwright for Java)

```java
// export/adapter/out/render/PlaywrightHtmlRenderer — 개념
BrowserContext ctx = browser.newContext(new Browser.NewContextOptions()
    .setViewportSize(w, h).setDeviceScaleFactor(scale)   // 캐러셀 1, 릴스 사진 레이어 2
    .setJavaScriptEnabled(true)                          // 렌더 게이트 스크립트용
    .setOffline(true));
ctx.route("**/*", r -> allowOnly(r, "http://render.local/"));   // 외부 네트워크 차단
page.setContent(html);  // 에셋은 내부 핸들러 http://render.local/assets/... 로 제공
page.evaluate("document.fonts.ready");
RenderGateResult gate = page.evaluate(GATE_SCRIPT);   // 넘침, 겹침, 폰트
byte[] png = page.screenshot(new Page.ScreenshotOptions().setType(PNG).setOmitBackground(overlay));
```

- 브라우저 인스턴스 1개 재사용, 슬라이드마다 새 컨텍스트
- 같은 입력 → 같은 출력이 되도록 애니메이션 금지, 시간과 랜덤 사용 금지
- PNG → JPEG 변환은 Java (`ImageIO` + 품질 0.92, 크로마 서브샘플링 없음). 색공간 sRGB, ICC 포함

## 5. 릴스 (FFmpeg)

### 5.1 타임라인 (30fps, 정확히 540프레임 = 18.000초)

크로스페이드 9프레임(0.3초) × 8회. xfade는 겹치는 만큼 길이가 줄어든다:
`Σ 장면 프레임 − 8 × 9 = 540` → `Σ 장면 프레임 = 612`

| 장면 | 프레임 | 초 (겹침 포함) | 움직임 |
|---|---|---|---|
| 1 COVER | 84 | 2.80 | 줌 100 → 102% |
| 2–7 OUTFIT ×6 | 66 × 6 = 396 | 2.20 each | 줌 100 → 101.5% (홀수 장면은 반대 방향 101.5 → 100) |
| 8 COLOR_GUIDE | 66 | 2.20 | 정지 |
| 9 LAYERING_GUIDE | 66 | 2.20 | 정지 |
| **합계** | **612 − 72 = 540** | **18.00** | |

`ReelTimeline` 값 객체가 합계 = 540을 검증한다. 장면 시간은 프리셋으로 바꿀 수 있지만 합계 규칙은 같다. 전환 방식은 `fade` (기본) 또는 `cut` (전환 0프레임, 장면 합계 540).

### 5.2 레이어 방식 (텍스트 떨림 방지)
- 사진 레이어 (`photo.png`, 2160×3840 = 2배 해상도) → `zoompan` 또는 `scale+crop` 표현식으로 줌 → 1080×1920
  - 2배 해상도에서 자르면 미세 줌의 계단 현상(jitter)이 줄어든다. Phase 0 E7에서 `zoompan`과 `crop` 표현식 두 방법을 비교한다
- 텍스트 레이어 (`overlay.png`, 1080×1920, 투명) → **고정**, `overlay`로 합성
- 장면 클립을 만든 뒤 `xfade`로 연결

```bash
# 장면 1개 (개념)
ffmpeg -loop 1 -framerate 30 -i photo.png -i overlay.png -filter_complex \
 "[0:v]scale=2160:3840,zoompan=z='1+0.02*on/83':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=84:s=1080x1920:fps=30[p];\
  [p][1:v]overlay=0:0,format=yuv420p[v]" -map "[v]" -frames:v 84 scene01.mp4
# 연결 후 인코딩
ffmpeg ... -filter_complex "[0][1]xfade=transition=fade:duration=0.3:offset=2.5[x1];..." \
 -c:v libx264 -profile:v high -level 4.1 -pix_fmt yuv420p -r 30 -preset slow -crf 18 \
 -g 30 -movflags +faststart -color_primaries bt709 -color_trc bt709 -colorspace bt709 \
 -an reel.mp4      # 무음. E7 결과에 따라 무음 AAC 트랙 추가 옵션
```
실제 명령은 `FfmpegVideoEncoder`가 인자 배열로 만든다. 위 내용은 설명용이다.

### 5.3 색 일관성
- Chromium PNG는 sRGB → FFmpeg에서 `zscale` 또는 `colormatrix`로 BT.709 변환 (`-colorspace bt709` 태그만 붙이고 변환을 안 하면 색이 틀어진다). Phase 0 E7에서 캐러셀 JPG와 영상 프레임의 ΔE를 비교한다

### 5.4 안전 영역 (9:16)
- 위 220px (상단 UI), 아래 420px (캡션, 버튼), 오른쪽 120px (좋아요, 댓글 아이콘)에 핵심 텍스트를 두지 않는다
- 템플릿에 `.safe-area` 가이드를 두고, 렌더 게이트가 텍스트 bbox가 안전 영역 안에 있는지 검사한다

### 5.5 영상 실패 격리
- `RENDER_REEL`은 `RENDER_CAROUSEL`과 별개 작업이다. 실패해도 캐러셀 `media_exports`는 `READY`로 남는다
- 영상만 다시 렌더링: `POST /lookbooks/{id}/exports {kind: REEL}` — 슬라이드 PNG 캐시가 있으면 FFmpeg 단계만 다시 실행

## 6. 출력 검증 (`VerifyExport`)

| 대상 | 검사 | 합격 |
|---|---|---|
| 캐러셀 JPG ×9 | 크기, 형식, 색공간, 파일 크기 | 정확히 1080×1350, baseline 또는 progressive JPEG, sRGB, 각 8MB 이하 |
| ZIP | 파일 9개, 이름 `01-cover.jpg` … `09-layering.jpg` | 일치 |
| MP4 | ffprobe `duration`, `nb_frames` (`-count_frames`), `r_frame_rate`, `codec_name`, `profile`, `pix_fmt`, `width/height`, `moov` 위치 | `nb_frames` 정확히 540, `duration` 18.000s (컨테이너 반올림 ±1/30s만 허용), 30/1, h264, High, yuv420p, 1080×1920, faststart |
| MP4 프레임 샘플링 | 장면 중앙 프레임을 추출해 캐러셀 대응 사진 영역과 비교 | 색 ΔE00 평균 ≤ 3 |
