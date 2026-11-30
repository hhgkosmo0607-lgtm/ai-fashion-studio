# L1 — 레이어드 판단 (Codex 작업 단위)

설계: [SIZE-CHART.md §8](../SIZE-CHART.md) — 먼저 전부 읽을 것. 규칙 표의 숫자와 문장을 그대로 구현한다.

## 범위 (이 파일들만)

백엔드 (`backend/src/main/java/com/aifashion/` 기준)
- 신규 `styling/domain/Thickness.java` — enum THIN/MEDIUM/THICK + `static Thickness of(Slot slot, String... texts)` (영문·한글 키워드, 대소문자 무시, 안쪽 옷이 OUTER면 THICK, 모르면 MEDIUM)
- 신규 `styling/domain/LayeringCheck.java` — 순수 계산. 입력: 한 코디의 `OutfitItem` 목록 + `WardrobeSnapshot`. 출력: `List<LayeringNote>`
- 신규 `styling/domain/LayeringNote.java` — record (innerGarmentId, outerGarmentId, verdict OK|TIGHT|NO, reasons: List<String> 한국어, notes: List<String> 참고 문장)
- `styling/domain/WardrobeSnapshot.java` — `Entry`에 `Fit fit` (nullable) 추가: `record Fit(Map<String, Double> cm, Thickness thickness)` (cm 키는 SizeChartView와 같은 LENGTH, SHOULDER, CHEST, SLEEVE … , 단면 값)
- `styling/domain/OutfitSelectionPolicy.java` — 내 옷장 모드에서 NO 짝마다 `SelectionViolation(position, "LAYERING_TOO_TIGHT", 이유)` 추가
- `styling/application/StylingService.java` — `snapshot()`이 `SizeCharts.confirmed(garmentId)`의 산 사이즈 행과 분석 문구(세부 유형, 소재, 디테일)로 `Fit`을 채운다. AI용 `description`에 치수 요약을 붙인다 (`, chest 58cm flat, shoulder 48cm, length 110cm` — 있는 것만).
  `view(...)`/`outfitView(...)`가 코디마다 `LayeringCheck` 결과를 붙인다 (보기 시점 계산, DB 저장 없음). static 이 아니어도 된다
- `styling/api/OutfitView.java` — `List<Layering> layering` 필드 추가: `record Layering(UUID innerGarmentId, UUID outerGarmentId, String verdict, List<String> reasons, List<String> notes)`
- 위 변경으로 컴파일이 깨지는 기존 생성자 호출부 (테스트 포함) 최소 수정
- 테스트: `backend/src/test/java/com/aifashion/styling/domain/LayeringCheckTest.java` (신규), 정책 테스트에 LAYERING_TOO_TIGHT 케이스 추가 (기존 정책 테스트 파일이 있으면 거기에)

웹
- `web/src/features/styling/StylingPage.tsx` (+ 같은 폴더 css) — 코디 카드마다 레이어드 결과: OK "레이어드 넉넉해요", TIGHT "빠듯해요", NO "겹쳐 입기 어려워요" + 이유/참고 문장. 결과가 없으면 아무것도 안 보임
- `web/src/api/schema.d.ts`는 리뷰어가 OpenAPI로 다시 만든다. 지금은 손으로 `layering` 타입을 맞추지 말고 `OutfitView`에 필드가 없으면 `(o as any)` 대신 로컬 타입 확장으로 처리 (`type OutfitWithLayering = OutfitView & { layering?: ... }`)

텔레그램
- `backend/src/main/java/com/aifashion/messenger/...` 는 **이번 범위 아님** (다음 단위)

`web/src/api/errors.ts` 에 `LAYERING_TOO_TIGHT: '겹쳐 입기 어려운 조합이 있어요 (바깥 옷이 작아요).'` 추가 (이 파일도 범위)

## 규칙 보충

- 이웃한 층만 비교: 코디 안에서 (TOP 또는 DRESS) → MID_LAYER → OUTER 순서로 실제 있는 층만 이어서 짝을 만든다
- 두 옷 모두 `fromWardrobe()`이고 둘 다 `fit`이 있을 때만 판단
- 가슴이 없으면 어깨 규칙만으로 판단(최대 TIGHT), 어깨도 없으면 짝을 만들지 않는다
- 이유 문장 예: `"코트 가슴 58 · 후드 62 → 4cm 작아서 안에 입기 어려워요"`, `"가슴 여유 6cm (두꺼운 옷 기준 빠듯)"`, `"안쪽 어깨가 4cm 더 넓어 어깨가 뭉칠 수 있어요"`. 이름은 `Entry.nameKo`
- 숫자 상수는 `LayeringCheck` 맨 위에 모으고 `VERSION = "layering-v1"`

## 수용 기준

- [ ] `LayeringCheckTest` 12개 이상 (SIZE-CHART.md §8 합격선 목록 포함), 경계값(정확히 3, 5, 7cm) 포함
- [ ] 내 옷장 모드 NO → `LAYERING_TOO_TIGHT` 위반 테스트, AI 자유 모드에서는 위반 아님
- [ ] `./gradlew --offline test --tests 'com.aifashion.styling.*' --tests 'com.aifashion.ArchitectureTests'` (Docker 필요한 통합 테스트는 컴파일만)
- [ ] `cd web && npx tsc -b` 통과
- domain 순수성: `styling/domain` 은 `analysis.api` 를 import 하지 않는다 (SizeChartView → Fit 변환은 application에서)
