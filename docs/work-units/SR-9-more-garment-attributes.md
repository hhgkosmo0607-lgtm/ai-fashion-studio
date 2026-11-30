# SR-9 — 옷 속성 더하기: 금속 색, 굽, 부츠 목, 깊은 넥, 질감·광택 (작업자 단위)

근거: [STYLE-RULES.md](../STYLE-RULES.md) §3 B 머리말과 §4 (속성이 없어 미룬 규칙), [격식·소재·패턴 원본](../style-rules/research/formality-texture-pattern.md) §4 Missing attributes, [실루엣 원본](../style-rules/research/silhouette-proportion.md) §0 G·H. SR-1 (`GarmentShape`)과 같은 방식: 사진 분석 AI가 채우고 앱에서 고친다. 2026-11-30 사용자 "남은거 다음으로 할거 다 진행시켜".

## 정한 것 (총괄)
`analysis/api/GarmentShape`에 null 가능 필드를 더한다 (모름 = null, SR-1의 `forCategory` 규칙대로 적용 종류 밖은 지움):

| 필드 | 값 | 적용 종류 | 쓰는 규칙 (SR-10) |
|---|---|---|---|
| `metal` | NONE, SILVER, GOLD, ROSE_GOLD, GUNMETAL, MIXED | BAG, ACCESSORY, SHOES, OUTER (단추·지퍼·버클이 보이면) | LTH-04 금속 맞춤 |
| `heel` | FLAT, LOW (≤ 5 cm), HIGH | SHOES | 바닥 기장 + 낮은 굽 (F-BAD-49·50), SIL-33 |
| `shaft` | LOW, ANKLE, MID_CALF, KNEE, OVER_KNEE | SHOES | 부츠 목 ↔ 하의 끝 (SIL-34, 한겨울 원리 7) |
| `deepNeck` | Boolean (깊게 파인 V·스쿱) | TOP, DRESS | 재킷·니트 안 깊은 넥 (F-BAD-48) |
| `sheen` | MATTE, SOFT, HIGH (새틴·메탈릭·에나멜·광택 나일론) | 전부 | TEX-08 광택, K1 패딩 무광 |
| `texture` | SMOOTH, BRUSHED, ROUGH, NAPPED, RIBBED, FUZZY, QUILTED, PILE, KNIT | 옷 (OUTER, TOP, BOTTOM, DRESS) | C10·T3 질감 대비 (F-BAD-8) |

- 사진에서 보이는 것만, 모르면 null (지시문에 그대로)
- 규칙 엔진은 `sheen`·`texture`가 있으면 그것을, 없으면 지금처럼 소재 표 (`materials.csv`)의 값을 쓴다 (`GarmentTraits`의 `material.texture`/`sheen` 계산에 반영, Provenance READ)
- 양말·벨트·시계는 새 필드가 아니라 ACCESSORY의 세부 종류 낱말로 SR-10에서 읽는다 (belt·socks·watch·벨트·양말·시계)

## 범위
- `backend/src/main/java/com/aifashion/analysis/api/GarmentShape.java` (필드·enum·`forCategory`)
- 새 지시문 `backend/src/main/resources/prompts/garment-analysis-v3.txt` (v2 + 새 필드 설명), `garment-analysis.schema.json` (shape에 새 필드, null 허용 enum, required), `CodexGarmentAnalyzer.java` (`PROMPT_VERSION = "garment-analysis-v3"`, 새 필드 읽기; 이상한 값은 그 필드만 null)
- `backend/src/main/java/com/aifashion/styling/domain/traits/GarmentTraits.java` (sheen·texture 읽은 값 우선)
- 테스트: `GarmentShapeTest`, `CodexGarmentAnalyzerTest`, `GarmentTraitsTest` (예전 JSON → 새 필드 null)
- API 타입: `cd backend && ./gradlew test --tests '*OpenApiExportTest'` 뒤 `cd web && npm run api`, `cd mobile && npm run api` (작업자가 못 돌리면 손으로 고치지 말고 요약에 적는다 — 총괄이 돌린다)
- 앱: `mobile/src/components/garment-editor.tsx`의 [모양 고치기]에 새 항목 칩 (금속: 없음·실버·골드·로즈골드·건메탈·섞임 / 굽: 낮음(플랫)·중간·높음 / 부츠 목: 낮음·발목·종아리·무릎·무릎 위 / 깊은 넥: 예·아니오 / 광택: 무광·은은함·광택 / 질감: 매끈·기모·거침·스웨이드결·골지·털·퀼팅·벨벳·니트), 적용 종류에서만

CHECK: cd backend && ./gradlew test --tests '*GarmentShape*' --tests '*CodexGarmentAnalyzer*' --tests '*Analysis*' --tests '*traits*' --tests '*engine*' --tests '*Closet*' --tests '*OpenApiExportTest' --tests '*ArchitectureTests' --tests '*ModularityTests'
CHECK: cd mobile && npx tsc --noEmit
CHECK: cd mobile && npx expo lint

## 하지 않는 것
- 새 규칙 (SR-10), 기존 옷 다시 분석, DB 마이그레이션 (JSON이라 필요 없음)
- `mobile/src/app/settings.tsx`, `styling/application/**` (SR-11이 동시에 진행)
