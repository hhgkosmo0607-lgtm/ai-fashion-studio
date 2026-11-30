# DOMAIN MODEL — AI Fashion Studio

> **구현 반영 (2026-11-07)**: 클래스 다이어그램은 [UML.md §4](UML.md#4-도메인-클래스). 이 문서 이후 추가된 것: `AssetSelection` (GA1 도메인 서비스), `GeneratedAsset.markStaleIfOlderThan` (O2를 이벤트 `OutfitRevised`로 연결), `Slide.editText` (편집 규칙), `MediaExport` 상태 전이 검사, `NormalizedBox` (platform), messenger의 `BotSession`·`Autopilot` (TELEGRAM-BOT.md). Wardrobe는 계획대로 애그리거트가 아니라 조회 개념(`activeGarments`)으로 구현.

> Draft v0.1 · 2026-11-03

## 1. 요청된 객체 검토 결과

| 객체 | 판정 | 이유 |
|---|---|---|
| Garment | **유지** (애그리거트 루트) | 옷장의 기본 단위 |
| GarmentImage | **유지** (Garment 내부 엔티티) | 원본, 크롭, 전처리 버전을 관리 |
| Wardrobe | **제거 → 조회 개념** | 상태나 불변식이 없다. "OWNED이고 보관되지 않은 Garment 집합"이라는 쿼리일 뿐이다. `WardrobeSnapshot`(값 객체)으로 정책에 전달 |
| GarmentAnalysis | **유지** (별도 애그리거트) | 버전과 확정 상태가 있고, 비동기로 만들어진다 |
| StylingRequest | **유지** (Lookbook 하위, 별도 테이블) | 재제안 이력을 남기기 위해 |
| Outfit | **유지** (애그리거트 루트) | 승인 상태와 리비전 |
| OutfitItem | **유지** (Outfit 내부 엔티티) | 옷장 의류 또는 AI 제안 아이템 |
| OutfitSelectionPolicy | **유지** (도메인 서비스) | 내 옷장 모드의 핵심 불변식 |
| ModelProfile | **유지** (generation 모듈) | 룩북 안 인물 일관성의 기준 |
| GenerationJob | **유지** (jobs 모듈) | 비동기, 재시도, 멱등성, 비용 |
| GenerationAttempt | **추가** | 시도별 비용, 공급자 요청 ID, 오류. 원장 역할 |
| GeneratedAsset | **유지** | 생성 이미지 후보와 선택 |
| Lookbook | **유지** (최상위 애그리거트 루트) | 사용자 작업 단위 |
| LookbookSlide | **유지** (Lookbook 내부 엔티티) | 포맷별 슬라이드 |
| MediaExport | **유지** | 렌더링 결과물과 검증 결과 |
| ExportPreset | **값 객체 (코드 상수)** | 1080×1350 JPG 등 고정 사양. DB 테이블은 필요 없음 |
| QualityReport | **유지** | 자동 평가와 육안 평가 결과 |
| Budget / CostEntry | **추가** (jobs) | 예산 상한 판정 |

## 2. 애그리거트 다이어그램

```mermaid
classDiagram
    class Garment {
      GarmentId id
      OwnershipStatus ownership  // OWNED | WISHLIST
      GarmentCategory category
      String displayName
      GarmentStatus status       // DRAFT | ACTIVE | ARCHIVED
      List~GarmentImage~ images
      +addImage()
      +crop(imageId, box) GarmentImage
      +archive()
    }
    class GarmentImage {
      ImageId id
      ImageKind kind  // ORIGINAL | NORMALIZED | GARMENT_CROP
      int version
      ImageId parentId
      StorageKey key
      Sha256 hash
    }
    class GarmentAnalysis {
      AnalysisId id
      GarmentId garmentId
      ImageId sourceImageId
      int version
      AnalysisStatus status // PENDING | DRAFT | CONFIRMED | FAILED
      GarmentAttributes attributes
      +edit(attrs)
      +confirm()
    }
    class Lookbook {
      LookbookId id
      LookbookStatus status
      StylePreset preset
      ModelGenderMode genderMode
      List~LookbookSlide~ slides
      +advanceTo(stage)
      +composeSlides(selectedAssets)
    }
    class StylingRequest {
      StylingMode mode // AI_FREE | WARDROBE
      GarmentId anchor
      boolean includeWishlist
      int revision
    }
    class Outfit {
      OutfitId id
      int position  // 1..6
      OutfitStatus status // PROPOSED | APPROVED | REJECTED
      Palette palette
      ModelSlot modelSlot // PRIMARY | SECONDARY
      List~OutfitItem~ items
      +replaceItem()
      +approve()
    }
    class OutfitItem {
      Slot slot
      ItemSource source // WARDROBE | SUGGESTED
      GarmentId garmentId  // WARDROBE일 때 필수
      SuggestedItem suggestion // SUGGESTED일 때 필수
    }
    class ModelProfile {
      ModelProfileId id
      Gender presentation
      AppearanceSpec spec
      AssetId referenceAssetId
      ProfileStatus status
    }
    class GeneratedAsset {
      AssetId id
      AssetKind kind // MODEL_REFERENCE | OUTFIT | COVER | FLATLAY
      AssetStatus status // CANDIDATE | SELECTED | REJECTED
      int version
      PromptSpec prompt
    }
    class QualityReport
    class GenerationJob
    class GenerationAttempt
    class MediaExport
    class LookbookSlide

    Garment "1" *-- "1..*" GarmentImage
    Garment "1" <-- "0..*" GarmentAnalysis
    Lookbook "1" *-- "1..*" StylingRequest
    Lookbook "1" *-- "0..*" LookbookSlide
    StylingRequest "1" <-- "0..6" Outfit
    Outfit "1" *-- "1..*" OutfitItem
    OutfitItem ..> Garment : garmentId
    Lookbook "1" <-- "1..2" ModelProfile
    Outfit "1" <-- "0..*" GeneratedAsset
    ModelProfile "1" <-- "0..*" GeneratedAsset
    GeneratedAsset "1" <-- "0..*" QualityReport
    GenerationJob "1" *-- "1..*" GenerationAttempt
    GenerationAttempt "1" --> "0..*" GeneratedAsset
    LookbookSlide ..> GeneratedAsset : assetId
    Lookbook "1" <-- "0..*" MediaExport
```

애그리거트 간 참조는 **ID로만** 한다 (객체 참조 금지).

## 3. 핵심 불변식

### Garment
- G1. 이미지는 최소 1장. `ORIGINAL`은 수정하지 않는다 (크롭은 새 버전 `GARMENT_CROP`)
- G2. `ARCHIVED` 의류는 새 코디에 쓸 수 없다. 이미 만든 코디와 룩북은 그대로 남는다
- G3. 같은 SHA-256 원본이 이미 있으면 새 Garment 대신 기존 것을 안내한다

### GarmentAnalysis
- A1. 의류마다 `CONFIRMED`는 최대 1개 (새로 확정하면 이전 것은 `SUPERSEDED`)
- A2. 코디 생성은 `CONFIRMED` 분석이 있는 앵커만 허용한다

### OutfitSelectionPolicy (내 옷장 모드)

```java
// domain/styling — 프레임워크 의존 없음
public final class OutfitSelectionPolicy {
    public SelectionResult validate(OutfitDraft draft, WardrobeSnapshot wardrobe, StylingRequest req) { ... }
}
```

| 규칙 | 위반 코드 |
|---|---|
| P1. 모든 아이템의 `garmentId`가 스냅샷에 있어야 한다 | `UNKNOWN_GARMENT` |
| P2. `source=SUGGESTED` 아이템 금지 | `SUGGESTION_NOT_ALLOWED` |
| P3. 앵커 의류를 반드시 포함 | `ANCHOR_MISSING` |
| P4. 앵커 외 아이템은 `OWNED`. `includeWishlist=true`면 `WISHLIST`도 허용 | `NOT_OWNED` |
| P5. `ARCHIVED` 금지 | `ARCHIVED_GARMENT` |
| P6. 슬롯 중복 금지 (ACCESSORY는 최대 2개) | `SLOT_CONFLICT` |
| P7. 필수 슬롯 (TOP 또는 원피스, BOTTOM 또는 원피스, SHOES는 권장) | `INCOMPLETE_OUTFIT` |
| P8. 6개 코디 사이에 아이템 구성이 완전히 같은 코디 금지 | `DUPLICATE_OUTFIT` |

AI 자유 코디 모드: P3, P6, P7, P8만 적용하고, `SUGGESTED` 아이템에는 **상품명, 브랜드, 가격, URL 필드가 없다** (타입으로 막음).

`WardrobeCapacity.check(wardrobe, anchor)` → 슬롯별 후보 수로 가능한 조합 수를 계산하고, 6개가 안 되면 `InsufficientWardrobe(missingSlots)`를 반환한다.

### Outfit
- O1. StylingRequest 리비전마다 position 1–6은 하나씩만
- O2. `APPROVED` 상태에서 아이템을 바꾸면 `PROPOSED`로 돌아가고, 이미 만든 이미지는 `STALE` 표시를 받는다 (삭제하지 않음)

### ModelProfile
- M1. 룩북당 `PRIMARY` 1개, 공용 모드면 `SECONDARY` 1개 추가
- M2. `APPROVED` 프로필이 없으면 코디 이미지를 생성할 수 없다
- M3. 프로필 외모 설명에 실존 인물 이름, 국적, 민족 판정 표현 금지 (`AppearanceSpec` 생성 시 검증)

### GeneratedAsset
- GA1. 코디 × 종류마다 `SELECTED`는 최대 1개 (DB 부분 유니크 인덱스로도 보장)
- GA2. 에셋은 수정할 수 없다. 재생성은 새 에셋을 만든다 (`supersedes_id`)
- GA3. FAIL 판정 에셋도 사용자가 직접 선택할 수 있다 (경고 표시). 자동 선택은 PASS만

### Lookbook
- L1. 상태 전이: `DRAFT → ANALYZING → STYLING → OUTFITS_APPROVED → MODEL_READY → GENERATING → REVIEW → COMPOSED → EXPORTED`. 뒤로 가는 전이는 정해진 경로만 허용한다 (예: REVIEW → GENERATING 재생성)
- L2. 슬라이드 구성 (포맷마다): COVER 1, OUTFIT 6, COLOR_GUIDE 1, LAYERING_GUIDE 1 = 9
- L3. OUTFIT 슬라이드는 해당 코디의 `SELECTED` 에셋만 참조한다

### GenerationJob
- J1. `idempotency_key` 유니크. 같은 키로 요청하면 기존 작업을 반환한다
- J2. `attempt_count ≤ max_attempts`. 넘으면 `FAILED`가 되고 자동 재시도는 없다
- J3. 유료 작업은 시작 전 `Budget.decide(estimate)`가 `ALLOW`여야 한다

## 4. 주요 값 객체

| 값 객체 | 내용 |
|---|---|
| `ColorSpec` | name(ko/en), hex, Lab (계산값), role(PRIMARY/SECONDARY/ACCENT) |
| `GarmentAttributes` | category, subtype, colors, material, pattern, fit, length, details[], season[], keywords[], confidence |
| `Palette` | 3–5개 ColorSpec, 레퍼런스처럼 "브라운 + 버건디 + 아이보리" 레시피 문구 |
| `SuggestedItem` | slot, description(ko), color, material — 상품 식별 정보 없음 |
| `AppearanceSpec` | presentation, ageRange(25–29), hair, build, features(중립 묘사), forbiddenTerms 검증 |
| `PromptSpec` | templateId, templateVersion, 변수 맵, 레퍼런스 이미지 ID 목록, 공급자, 모델, 파라미터 → `hash()` |
| `CropBox` | 정규화 좌표 (0–1), 포맷별 |
| `ExportPreset` | `CAROUSEL_4x5_JPG(1080,1350,q=92,sRGB)`, `REEL_9x16_MP4(1080,1920,30fps,18s,h264 high,yuv420p)` |
| `Money` | 소수 6자리 USD (`BigDecimal`) |
| `ReelTimeline` | 장면별 프레임 수, 전환 프레임 수, 합계가 540과 같은지 검증 |
