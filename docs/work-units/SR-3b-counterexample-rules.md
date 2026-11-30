# SR-3b — 반례·한겨울 규칙을 엔진에 (작업자 단위)

근거: [STYLE-RULES.md](../STYLE-RULES.md) §3 **B** (B1–B10, H13–H15)와 **K** (K1–K4), 반례 60개 (`docs/style-rules/formulas/formulas.jsonl`의 `"expected":"BAD"`, 걸려야 할 규칙은 `breaks`), 한겨울 공식 51개 (`F-KW-*`). SR-3 엔진 (`styling/domain/engine`)에 더한다. 2026-11-30 사용자 "계속 쭉 하면서 완료되면 합치고".

## 할 것
- B1–B10, H13–H15를 `engine-rules.csv` (점수·문구)와 엔진 코드에. H13–H15는 금지 (H 규칙과 같은 자리, 모르는 값으로는 금지하지 않음)
- K1: `formality-modifiers.csv`에 패딩 종류에만 적용되는 보정 (무광·matte·퀼팅 없음·no quilting·후드 없음·hoodless·코트형·coat-style·벨트·belted +0.5; 광택·glossy·shiny·큰 퀼팅·후드 −0.5). SR-2의 `field:SCOPE` 방식으로
- K2: `clo-by-kind.csv`에 패딩 조끼 (`down vest`, `padded vest`, `패딩 조끼`)와 인너 다운 (`inner down`, `light down`, `경량 패딩`)을 상의 칸 (TOP)에 MID 성격으로 (얇음 0.25 · 보통 0.35, est). 엔진의 중간 겹 판정 (SR-3의 Kinds)에 이 낱말을 더한다
- K3: 체감 ≤ −5 °C에 비니·장갑 (ACCESSORY 세부 종류 낱말: beanie, gloves, 비니, 장갑)·목도리 (SCARF) 각 +1, 부츠 + 미끄럼 방지 (lug, non-slip, 미끄럼) +1 — 날씨 차원. 조합에 ACCESSORY는 넣지 않는 SR-3 규칙을 이 경우에만 바꾸지 않는다: **SCARF·ACCESSORY 0–1개를 체감 ≤ −5 °C일 때만** 조합에 넣는다 (가지치기에 영향이 작게)
- K4: 확인만 (N4가 이미 함). B5 (짧은 볼륨 겉옷 + 풍성한 치마 −4)가 N4보다 먼저
- **반례 시험** (`CounterexampleTest`, `FormulaEngineTest`와 같은 방식으로 공식을 옷으로 바꿈): `expected: BAD`이고 consensus HIGH·MEDIUM인 사례 중, `breaks`가 이번에 넣은 규칙이나 이미 있는 규칙을 하나라도 가리키는 것 (NEW만 있는 것은 뺌). 사례의 `"rain":true`면 비 확률 70%, `"event":"INTERVIEW"`면 OFFICE_BUSINESS, `"event":"FUNERAL"`이면 FUNERAL. **금지되거나 S < θ인 비율 ≥ 80%**. 못 잡은 사례 id와 그때의 점수·걸린 규칙을 실패 메시지에
- 공식 시험 (`FormulaEngineTest`)은 그대로 통과해야 한다 (금지 안 걸림 ≥ 90%, S ≥ θ ≥ 70%). 지금 93.5% / 70.4%로 여유가 거의 없다. 새 규칙이 좋은 공식을 떨어뜨리면 그 규칙의 범위를 좁히고 요약에 적는다 — θ·cap·가중치는 바꾸지 않는다

## 범위
- `backend/src/main/java/com/aifashion/styling/domain/engine/**`
- `backend/src/main/resources/style/{engine-rules,engine-weights,formality-modifiers,clo-by-kind}.csv`
- `backend/src/test/java/com/aifashion/styling/domain/engine/**`

CHECK: cd backend && ./gradlew test --tests '*engine*' --tests '*traits*' --tests '*StyleTables*' --tests '*ArchitectureTests' --tests '*ModularityTests'

## 하지 않는 것
- 양말·벨트·액세서리 개수·깊은 V넥·굽 높이·성별 규칙 (속성이 없음, STYLE-RULES §3 B 머리말)
- 아침 코디 연결 (SR-4가 동시에 진행 중: `styling/application/ClosetJobs.java`와 새 application 클래스는 건드리지 않는다)
