# SR-3c — 엔진 보정: 패딩 범위, 플란넬, 묵직한 신발 추측, 못 거른 반례 (작업자 단위)

근거: [STYLE-RULES.md](../STYLE-RULES.md) §8 진행의 "SR-3b 끝 … 남은 보정". SR-3b 작업 보고 (`experiments/harness/reports/SR-3b-counterexample-rules.md`)의 "Things I was unsure about".

## 할 것
1. **K1 패딩 범위**: `formality-modifiers.csv`의 matte·hoodless·coat-style·belted·glossy·big quilting 등은 **패딩 종류 겉옷** (세부 종류에 puffer·padding·down·패딩·다운·파카)에만. `traits/Formality.java`의 `field:SCOPE`에 `PADDED` 범위를 더한다 (낱말 목록은 `shape-words.csv`의 새 `PADDED` 행). 여러 보정 낱말이 맞으면 패딩 범위에 한해 **합산, 최대 ±1** (지금은 필드당 하나만 셈)
2. **플란넬**: `materials.csv`에서 flannel·플란넬을 AW → **AW_ONLY** (STYLE-RULES T1이 겨울 전용으로 봄). 린넨과 같이 입으면 T1이 걸리게
3. **B8 묵직한 신발 추측**: 신발 `shoeBulk`가 모를 때, 세부 종류 낱말로 추측 (chunky·dad·platform·lug·trainer·어글리·청키·플랫폼 → CHUNKY; loafer·oxford·derby·pump·ballet·flat·sandal·로퍼·펌프스·플랫 → SLEEK; 그 밖 null). `shape-words.csv`의 새 `SHOE_BULK` 행, `GarmentTraits`의 `shoeBulk`에 INFERRED로. S8·B8이 INFERRED 값으로도 감점 (금지가 아니라 감점이므로)
4. **못 거른 반례 7개** (F-BAD-8, 10, 11, 19, 27, 32, 37): 각각 왜 못 거르는지 보고에 이미 있다 (질감·무늬 크기 없음, 스트릿 예외 등). 1–3을 고친 뒤 다시 보고, **규칙의 범위를 바르게 고쳐서** 잡히는 것만 잡는다 (예외를 지우거나 점수를 키우지 않는다). 못 잡는 것은 이유를 요약에
5. 시험 목표 그대로: 공식 (금지 안 걸림 ≥ 90%, S ≥ θ ≥ 70%), 반례 (≥ 80%). θ·cap·가중치는 바꾸지 않는다. 새 시험: 패딩 범위 (벨트 트렌치는 보정 없음, 무광·후드 없는 코트형 롱패딩 +1까지), 플란넬 + 린넨 → T1, "chunky sneaker" 세부 종류 → CHUNKY INFERRED

## 범위
- `backend/src/main/java/com/aifashion/styling/domain/traits/{Formality,GarmentTraits,ShapeWords}.java` (필요한 것만)
- `backend/src/main/java/com/aifashion/styling/domain/engine/{Bans,ShapeRules,TextileRules,ColorRules,FormalityRules,WeatherRules,Kinds,Look}.java` (필요한 것만)
- `backend/src/main/resources/style/{formality-modifiers,materials,shape-words,engine-rules}.csv`
- 테스트 `backend/src/test/java/com/aifashion/styling/domain/{traits,engine}/**`

CHECK: cd backend && ./gradlew test --tests '*engine*' --tests '*traits*' --tests '*StyleTables*' --tests '*ArchitectureTests' --tests '*ModularityTests'

## 하지 않는 것
- `styling/domain/engine/buy/**`, `styling/application/**`, `buy-templates.csv` (SR-6이 동시에 진행 중)
- `StyleEngine`의 공개 메서드 모양 변경 (SR-6이 쓴다)
