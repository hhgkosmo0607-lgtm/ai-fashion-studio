# IMAGE PIPELINE — AI Fashion Studio

> **구현 반영 (2026-11-07)**: 모든 AI 호출은 Codex CLI(ChatGPT Plus 구독, `platform.codex.CodexCli`, 계정당 동시 1회). 모델: 분석·코디·심사 `gpt-6-astra`, 이미지 에이전트 `gpt-6-sol` + GPT Image 2 (edit 방식, 1024×1536). 실측: 분석 약 25초, 코디 약 2분, 이미지 1–3분, 룩북 1권 ≈ 5시간 한도 25–30%. 재시도: 일시 오류 backoff 30초부터 지수, 품질 FAIL은 실패 항목별 고정 지시 + 심사 의견으로 1회 자동 재생성, 구독 한도는 시도에서 빼고 30분 뒤 자동 재개.

> Draft v0.1 · 2026-11-03 · 모델 이름과 가격은 Phase 0 이후 확정

## 1. 전체 흐름과 비용 구분

```
 단계                          작업 유형                비용     사용자 승인
 ───────────────────────────────────────────────────────────────────────
 1  업로드 전처리               동기 (Java)              0
 2  의류 영역 제안 + 크롭        ANALYZE_GARMENT (VLM)    $       ✋ 크롭 확인
 3  의류 분석                  (같은 호출)               
 4  분석 확인/수정                                        0       ✋ 확정
 5  코디 6안 제안               SUGGEST_OUTFITS (LLM)    $
 6  코디 검증 (정책)            동기 (도메인)             0
 7  코디 승인                                            0       ✋ + 💰 예산 확인
 8  모델 레퍼런스 생성           GENERATE_MODEL_REF       $$      ✋ 모델 확정
 9  착장 이미지 생성 ×6 (+커버)   GENERATE_OUTFIT_IMAGE    $$$
10  자동 품질 평가               EVALUATE_ASSET (VLM+지표) $
11  자동 재시도 (FAIL만, 상한)    GENERATE_OUTFIT_IMAGE    $$
12  이미지 선택 / 수동 재생성                              ($$)    ✋
 ═══════════════ 여기부터 이미지 API 호출 없음 ═══════════════
13+ 렌더링 → RENDERING-PIPELINE.md                         0
```

## 2. 단계별 상세

### 2.1 업로드 전처리 (`wardrobe`)
1. 매직 바이트로 형식 확인 → 디코드 (TwelveMonkeys: JPEG/PNG/WebP)
2. 픽셀 수 64MP 초과면 거부. EXIF 방향 적용 → 메타데이터 없이 다시 인코딩
3. ICC 프로파일 → sRGB 변환
4. `ORIGINAL`(정규화 전 바이트, 로컬 보관만) + `NORMALIZED`(긴 변 2048px PNG) 저장
5. SHA-256 중복 검사

### 2.2 의류 영역과 분석 (`analysis`, VLM 1회 호출)
- 입력: NORMALIZED 이미지, 사용자 힌트 (선택: "코트만")
- 출력 (JSON 스키마 강제):
  ```json
  {
    "garments_detected": [{"label":"coat","bbox":[x0,y0,x1,y1],"is_primary":true}],
    "faces_detected": [{"bbox":[...]}],
    "attributes": {
      "category":"OUTER","subtype":"long single-breasted coat",
      "colors":[{"name_en":"chocolate brown","name_ko":"초콜릿 브라운","hex":"#3B2418","role":"PRIMARY"}],
      "material":{"guess":"suede","confidence":0.8},
      "pattern":"solid","fit":"relaxed","length":"below-knee",
      "details":["point collar","concealed button placket","raglan sleeves","welt pockets"],
      "season":["fall","winter"],"style_keywords":["british heritage","old money"],
      "visible_text":"ZARA Suede Coat"
    },
    "confidence": 0.82
  }
  ```
- **색상 보정**: VLM이 낸 HEX를 그대로 믿지 않는다. 크롭 영역에서 피부와 배경을 뺀 픽셀을 k-means(k=3)로 묶고, 가장 큰 군집의 Lab 평균을 `measured_hex`로 함께 저장한다. 둘의 차이가 ΔE00 > 12면 UI에 표시하고 사용자가 고른다
- 크롭 제안: 주 의류 bbox를 5% 넓히고, **얼굴 bbox와 겹치는 부분을 잘라낸다** → `GARMENT_CROP` 후보. 사용자가 조정
- `visible_text`는 참고만 하고 출력물에 자동으로 넣지 않는다

### 2.3 코디 제안 (`styling`, LLM 1회 + 필요 시 보정 1회)
- 입력: 확정 분석, 모드, 스타일 프리셋, 성별 모드, (WARDROBE 모드) `WardrobeSnapshot` — 의류마다 `{id, category, colors, material, keywords}`만 전달 (이미지는 보내지 않아 비용 절약)
- 출력 스키마: 6개 `{position, title_ko, title_en, concept, model_slot, items:[{slot, garment_id | suggestion}], palette:[{name_ko,name_en,hex}], rationale}`
- 프롬프트 규칙:
  - 6개 코디는 서로 다른 주 포인트 컬러를 쓴다 (프리셋별 팔레트 후보에서 고름. 예: 버건디, 포레스트 그린, 네이비, 머스터드, 스틸 블루, 아이보리)
  - 제안 아이템에 브랜드, 상품명, 가격 금지
  - WARDROBE 모드: 주어진 ID만 사용, 새 아이템 금지
- 후처리: `OutfitSelectionPolicy` 검증 → 위반이 있으면 위반 목록을 붙여 1회 재요청 → 그래도 위반인 코디는 버리고 부족하다고 안내

### 2.4 모델 레퍼런스 (`generation`)
- `AppearanceSpec`을 프리셋에서 무작위로 조합한다 (룩북마다 새 모델): 머리 스타일, 머리색 (검정–짙은 갈색), 체형, 얼굴 인상 (중립 묘사), 나이 인상 25–29
- 생성: **중립 배경, 같은 조명의 레퍼런스 시트** — 정면 상반신, 3/4 상반신, 전신 1장씩 (공급자가 한 장에 여러 뷰를 지원하면 한 장으로)
- 의상: 무지 니트와 슬랙스 같은 중립 의상 (나중에 착장 생성 때 옷이 섞이지 않도록)
- 후보 2–3개를 만들어 사용자가 하나를 고른다 → `ModelProfile.APPROVED`

### 2.5 착장 이미지 (`generation`)

**레퍼런스 구성** (공급자의 다중 이미지 입력 사용. 순서와 역할을 프롬프트에 명시):
1. 모델 레퍼런스 (선택된 시트) — "identity reference: keep face, hair, body proportions"
2. 앵커 의류 크롭 (1–2장) — "garment reference: reproduce color, material, silhouette, details exactly"
3. WARDROBE 모드: 다른 아이템 크롭 각각 (공급자 한도 안에서. 넘으면 텍스트 묘사로 대체하고 표시)
4. 스타일 레퍼런스 (선택, Phase 0에서 효과 측정): 조명과 색감 레퍼런스. **사용자가 준 룩북 이미지를 그대로 넣지 않는다** (서구풍 모델과 브랜드 텍스트가 섞일 위험) → 프리셋별로 직접 만든 무드 이미지 사용

**프롬프트 템플릿** (버전 관리, `prompts/outfit.v1.txt`):
```
[SHOT] Full-body fashion editorial photograph, 2:3 vertical, 50mm lens, eye level.
Model centered, occupying the middle 55% of the frame width, head top at ~10% and feet at ~92% of frame height.
Generous background margin on all sides (the image will be cropped to 4:5 and 9:16).
[MODEL] The person from reference image 1. Same face, hair, and body. Natural relaxed pose: {pose}.
Hands natural, relaxed, in pockets or holding {prop}.
[GARMENTS] Wearing: {anchor_description} exactly as in reference image 2
(color {anchor_hex}, {material} texture with visible nap, {details}).
{other_items: slot, color name + hex, material}
[SCENE] {background from preset, e.g. "weathered limestone colonnade, European old town, overcast soft daylight"}
[GRADE] Warm muted film color grade, soft contrast, slightly lifted blacks, natural skin tones.
[NEGATIVE] No text, no letters, no logos, no watermarks, no extra people, no brand labels.
```
- `pose`는 6개 코디마다 다르게 고르되 "옷이 잘 보이는 포즈"만 쓴다 (벽에 기댐, 걷기, 한 손 주머니, 가방 들기)
- **생성 방식 (E0 결과): edit 방식.** Image 1 = 승인된 모델 레퍼런스(편집 대상), Image 2 이상 = 의류 크롭. generate 방식은 참고 인물의 얼굴을 유지하지 못함 (t02). 바꿀 장면과 포즈는 "원래 배경과 포즈를 유지하지 말 것"처럼 명시적으로 부정해야 반영됨 (t04 vs t05)
- 생성 모델: **OpenAI GPT Image 2** (`/v1/images/edits`, 레퍼런스는 `image[]` 순서대로 "image 1, image 2 …"로 프롬프트에서 지칭)
- 생성 파라미터: 구독 방식은 **1024×1536 (2:3) 고정**, 크기 지정 불가 (E0 확인). 9:16은 사진 폭 1024px + 좌우 테두리로 확대 없이 배치
- 커버 (`GENERATE_COVER`): 같은 모델, 앵커 의류, 상반신 3/4 클로즈업, 레퍼런스 커버처럼 시선을 옆으로
- 플랫레이 (옵션, `GENERATE_FLATLAY`): 흰색 또는 아이보리 배경 위 단품 고스트 마네킹 스타일, 같은 조명

### 2.6 품질 평가 → [QUALITY-GATES.md](QUALITY-GATES.md)
- 생성 직후 `EVALUATE_ASSET` 작업을 자동으로 등록 (이벤트 `AssetGenerated`)
- 결과: PASS / WARN / FAIL + 항목별 점수

### 2.7 재시도와 재생성 정책

| 상황 | 동작 | 상한 |
|---|---|---|
| 공급자 일시 오류 (429, 5xx, 타임아웃) | 같은 요청 재시도, 지수 백오프 (10s, 40s, 160s) + 지터 | 작업당 3회 |
| 공급자 정책 거부 (안전 필터) | 재시도하지 않음 → FAILED, 원인 표시 | 0 |
| 자동 평가 FAIL | 실패 항목을 반영한 수정 프롬프트로 **새 작업** 1회 (예: "hands: keep both hands in coat pockets") | 코디당 자동 재생성 1회 |
| 자동 평가 WARN | 자동 재시도 없음, 사용자에게 표시 | — |
| 사용자 재생성 | 새 작업 (선택적 수정 지시 포함) | 코디당 기본 5회 (설정 가능), 넘으면 확인 창 |
| 예산 초과 예상 | `BLOCKED_BUDGET`, 사용자 확인 후 진행 | — |

**한 코디당 최악의 자동 비용** = 원래 생성 1 + 자동 재생성 1 = 이미지 2장 + 평가 2회. 무한 루프는 구조적으로 불가능하다 (재생성은 항상 사용자 행동이나 1회 자동 규칙에서만 시작됨).

### 2.8 동시성
- 이미지 생성 워커 동시 실행: 기본 3 (공급자 속도 제한에 맞춰 설정)
- VLM 평가 워커: 4
- 렌더링: 1 (Chromium 메모리 보호)

## 3. 비용 모델

### 3.1 예상 비용 계산 (`generation-estimate`)
```
estimate = Σ(planned images × unit_price[provider, model, resolution])
         + Σ(VLM calls × avg_tokens × token_price)
         + expected_retry_rate × image_cost          (초기값 0.3, 이후 실제 이력으로 갱신)
```
가격표는 `config/pricing.yml`에 두고 **날짜와 출처 URL을 함께 기록**한다. 공급자가 응답에 사용량을 주면 그 값으로 `actual_cost`를 계산한다.

### 3.2 룩북 1권 예상 (가정, Phase 0에서 실측으로 교체)

| 항목 | 수량 | 단가 가정 (저 / 고) | 소계 (저 / 고) |
|---|---|---|---|
| 의류 분석 VLM | 1 | $0.01 / $0.03 | $0.01 / $0.03 |
| 코디 제안 LLM | 1–2 | $0.02 / $0.06 | $0.02 / $0.12 |
| 모델 레퍼런스 | 3 (공용 6) | $0.04 / $0.14 | $0.12 / $0.42 |
| 착장 6 + 커버 1 | 7 | $0.04 / $0.14 | $0.28 / $0.98 |
| 재생성 (30%) | ~2 | $0.04 / $0.14 | $0.08 / $0.28 |
| 품질 심사 VLM | ~11 | $0.005 / $0.02 | $0.06 / $0.22 |
| **합계** | | | **약 $0.6 / $2.1** |
| (옵션) 플랫레이 5 | 5 | $0.04 / $0.14 | +$0.2 / +$0.7 |

→ 룩북당 상한 초안 $3 (D-10)은 고가 모델을 써도 여유가 있다.

### 3.3 예산 판정 (`jobs.Budget`)
- `decide(estimate)`: `spent_today + reserved + estimate > daily_cap` 또는 월/룩북 상한 초과 → `REQUIRE_CONFIRMATION`
- 실행 중인 작업의 예상 비용은 `reserved`로 잡아 두어, 동시 실행 때문에 상한을 넘지 않게 한다
- 하드 상한 (설정의 `hard_cap_multiplier=1.5`)을 넘으면 사용자가 확인해도 거부한다

### 3.4 구독 방식 (Codex CLI)일 때
- 요금제: **ChatGPT Plus** (D-10). 이미지 생성 금액은 0으로 기록하고, 대신 **장수 한도**로 관리한다: 하루 15장, 룩북당 15장 (초안)
- Plus 한도는 공개된 정확한 수치가 없고, 이미지는 텍스트보다 한도를 3–5배 빨리 쓴다고 알려져 있다. Codex는 짧은 시간대 한도와 주간 한도가 따로 있을 수 있으므로 E0에서 실제로 몇 장에서 막히는지 측정해 상한을 고친다
- 같은 Plus 계정으로 ChatGPT나 Codex를 다른 용도로 쓰면 한도를 함께 쓴다. 앱이 보는 "남은 장수"는 추정치다
- 룩북 1권에 필요한 장수: 모델 레퍼런스 3 + 착장 6 + 커버 1 + 재생성 약 2 = **약 12장** (공용 모드는 약 15장)
- 생성 전 화면에 "이번 작업 예상 12장 / 오늘 남은 18장"처럼 보여준다
- 한도 오류가 나면 `BLOCKED_QUOTA`로 멈추고 자동 재시도하지 않는다. 화면에서 "나중에 이어서" 또는 "API 방식으로 전환"을 고른다
- Claude 호출 (분석, 코디, 품질 심사)은 계속 금액으로 관리한다 (룩북당 약 $0.1–0.4 추정)

## 4. 실패 시나리오

| # | 시나리오 | 영향 | 대응 |
|---|---|---|---|
| F-01 | 캡처에 의류가 여러 벌이고 주 의류를 잘못 고름 | 엉뚱한 분석 | bbox 후보를 모두 보여주고 사용자가 선택 |
| F-02 | 캡처 해상도가 낮음 (Instagram 1080px, 의류는 그중 일부) | 디테일 손실 | 크롭이 512px 미만이면 경고. 디테일 이미지를 추가하라고 안내 |
| F-03 | VLM 색상 오판 (조명, 필터) | 색 충실도 저하 | 측정값과 비교 (§2.2), 사용자가 스포이드로 확정 |
| F-04 | LLM이 존재하지 않는 garment ID를 냄 | 정책 위반 | P1 검증 → 재요청 → 제외 (테스트 필수) |
| F-05 | 옷장 의류 부족 | 6개 미만 | `WardrobeCapacity`로 부족한 슬롯 안내, 가능한 개수만 진행할지 선택 |
| F-06 | 생성 이미지가 레퍼런스 의류의 디테일(단추 수, 칼라)을 바꿈 | 충실도 FAIL | 자동 재생성 1회 → 그래도 실패면 WARN으로 사용자 판단. "완벽 재현은 보장하지 않음"을 UI에 명시 |
| F-07 | 6장 사이에 모델 얼굴이 달라짐 | 일관성 FAIL | 레퍼런스 시트 재사용 + 실패한 장만 재생성. 공급자가 일관성에 약하면 Phase 0에서 탈락 |
| F-08 | 손, 다리 왜곡 | FAIL | 손을 숨기는 포즈 우선 (주머니, 가방). 실패하면 재생성 |
| F-09 | 생성 이미지에 글자나 가짜 로고가 생김 | 텍스트 오염 | VLM 검사 항목. 네거티브 프롬프트. 실패하면 재생성 |
| F-10 | 공급자 안전 필터 거부 | 작업 실패 | 재시도하지 않음. 거부 사유를 기록하고 프롬프트 템플릿 점검 |
| F-11 | 공급자 장애, 키 만료 | 전체 중단 | 상태 페이지 안내. 작업은 QUEUED로 남겨 두고 나중에 재개 |
| F-12 | 워커가 호출 도중 죽음 (앱 재시작) | 비용은 나갔는데 결과 없음 | 리스 만료 → attempt로 계산. 공급자가 요청 ID 조회를 지원하면 결과 회수를 시도 |
| F-13 | 생성 결과 해상도 부족 | 9:16 품질 저하 | 해상도 검사 FAIL → 업스케일(Phase 0 결정) 또는 재생성 |
| F-14 | 생성 얼굴이 실존 인물과 닮음 | 초상권 위험 | 캡처 얼굴 제거 (§2.2), 유명인 이름 금지. 사용자 육안 체크리스트 항목 |
| F-15 | 가격표가 오래됨 | 비용 오차 | 공급자 보고 사용량 우선. 가격표에 확인 날짜, 30일 지나면 경고 |
| F-16 | 예산 초과 직전에 동시 작업 시작 | 초과 | `reserved` 예약 방식 |

## 5. 프롬프트와 재현성

- 모든 생성 요청의 `PromptSpec` (템플릿 ID, 버전, 변수, 레퍼런스 에셋 ID, 공급자, 모델, 파라미터, seed가 있으면 seed)을 에셋에 저장한다
- 같은 `PromptSpec`을 다시 실행해도 결과는 달라질 수 있다 (seed를 지원하지 않는 공급자). 재현성의 목적은 "같은 결과"가 아니라 "같은 조건 추적"이다
- 프롬프트 템플릿 변경은 버전을 올리고, Phase 0의 평가 세트로 회귀 평가를 한다 (QUALITY-GATES.md §7)
