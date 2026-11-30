# SR-10 — 새 속성으로 미뤄 둔 규칙을 엔진에 (작업자 단위)

근거: SR-9가 더한 `GarmentShape` 필드 (metal, heel, shaft, deepNeck, sheen, texture), [STYLE-RULES.md](../STYLE-RULES.md) §3 B 머리말·§4, [격식·소재·패턴 원본](../style-rules/research/formality-texture-pattern.md) LTH-01..05·TEX-08, [실루엣 원본](../style-rules/research/silhouette-proportion.md) SIL-33·34, 반례 (`formulas.jsonl`의 `expected: BAD`, `breaks`에 NEW가 있는 F-BAD-43..54), 한겨울 원리 7 (부츠와 바지 끝). 2026-11-30 사용자 "남은거 다음으로 할거 다 진행시켜".

## 할 것 (점수는 `engine-rules.csv`, 경계값은 `engine-weights.csv`; 모르는 값으로는 금지하지 않음)

| # | 규칙 | 점수 | 근거 |
|---|---|---|---|
| L1 | 벨트 (ACCESSORY, 세부 종류 belt·벨트)와 가죽 구두의 가죽색 계열이 다름 (검정 vs 갈색 계열, 색 분류 `ColorTraits`): 격식 ≥ 3.5 → −10 (검정+브라운 −12), 그 아래 −3. 캔버스·웨빙 벨트, 스니커즈면 건너뜀 | 격식 | LTH-01, F-BAD-46 |
| L2 | 금속 (`metal`, 가방·액세서리·신발·겉옷): 격식 ≥ 3.5에서 두 계열 −5, 세 계열 −8; 캐주얼 세 계열 이상 −3. MIXED 한 점이 있으면 두 계열 허용 | 색 | LTH-04 |
| L3 | 양말 (ACCESSORY, socks·양말): 샌들 + 양말 −6; 흰 운동 양말 (athletic·스포츠·흰) + 가죽 구두 또는 정장 바지 (격식 ≥ 3.5) −8; 흰 양말 + 어두운 앵클부츠 −3 | 격식 | F-BAD-43..45 |
| L4 | 바닥 기장 바지 (기장 12) + 낮은 굽 (`heel` FLAT): −4; 플레어·부츠컷 + FLAT: −4 (비 오면 W5가 더함) | 실루엣 | F-BAD-49·50, SIL-33 |
| L5 | 부츠 목 (`shaft`)과 하의 끝: 치마·원피스 밑단과 부츠 목 사이가 3단계 이상 맨다리 (기장 단계로; 타이츠 있으면 건너뜀) −2; 넓은 바지가 앵클·미드카프 부츠를 덮음 +1; 슬림 바지를 롱부츠 (KNEE·OVER_KNEE)에 넣음 +1; 바지 끝이 부츠 목 바로 위 1단계에서 끊김 −2 | 실루엣 | SIL-34, 한겨울 원리 7 |
| L6 | 재킷·니트 안 깊은 넥 (`deepNeck` true 상의 + 블레이저·카디건): −3 | 격식 | F-BAD-48 |
| L7 | 광택 (`sheen` HIGH)을 TEX-08에 반영: 지금 소재 표 값 대신 읽은 값 (SR-9 `withShape`) — 규칙 쪽은 HIGH를 광택 3으로 세는지 확인만 | 소재 | TEX-08 |
| L8 | 질감 (`texture`) KNIT를 엔진 질감 종류 (`MaterialTraits.Texture`)에 더한다 (SR-9가 범위 밖이라 못 함). T3 질감 대비·C10 톤 코디 질감이 KNIT를 다른 질감으로 센다 | 소재 | F-BAD-8, SR-9 결정 2 |
| L9 | 액세서리 많음: 눈에 띄는 액세서리 (모자·스카프·목걸이·시계·가방 중 큰 로고나 VIVID) 3개 이상 −4 | 색 | F-BAD-54 |

- 반례 시험 (`CounterexampleTest`)의 "NEW만 있는 사례 빼기" 목록에서 이번에 넣은 규칙이 잡는 사례 (F-BAD-8·43·44·45·46·48·49·50·54)를 시험 대상으로 넣는다 (이 사례들의 옷에 새 속성 값이 필요하면, 사례 JSON의 type·color 글에서 추측 — 예 "white athletic socks" → 흰 양말, "black belt" → 검정 벨트, "flats" → heel FLAT; 추측 표는 시험 안에)
- 목표: 반례 ≥ 80% (지금 83.3%보다 떨어지지 않게), 공식 (금지 안 걸림 ≥ 90%, S ≥ θ ≥ 70%; 지금 93.1% / 70.6%). θ·cap·가중치·기존 규칙 점수는 바꾸지 않는다. 새 규칙이 좋은 공식을 떨어뜨리면 그 규칙의 범위를 좁히고 요약에 적는다

## 범위
- `backend/src/main/java/com/aifashion/styling/domain/engine/**` (규칙 파일들, `Kinds`, `Look`)
- `backend/src/main/java/com/aifashion/styling/domain/traits/{MaterialTraits,GarmentTraits}.java` (KNIT, 필요한 것만)
- `backend/src/main/resources/style/{engine-rules,engine-weights,shape-words}.csv`
- 테스트 `backend/src/test/java/com/aifashion/styling/domain/{engine,traits}/**`

CHECK: cd backend && ./gradlew test --tests '*engine*' --tests '*traits*' --tests '*buy*' --tests '*StyleTables*' --tests '*Closet*' --tests '*ArchitectureTests' --tests '*ModularityTests'

## 하지 않는 것
- 속성·분석 지시문·앱 변경 (SR-9에서 끝남), 퍼스널컬러·체형
