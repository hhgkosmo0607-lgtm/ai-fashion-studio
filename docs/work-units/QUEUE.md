# 작업 큐

규칙: [HARNESS.md](../HARNESS.md). 위에서부터 진행. 사용자 결정이 필요한 것은 [DECISIONS.md](../DECISIONS.md).

| 순서 | 단위 | 담당 | 상태 | 메모 |
|---|---|---|---|---|
| 1 | EX-01 정보 콘텐츠 도메인 | codex | DONE | |
| 2 | EX-02 DB·저장소 | claude | DONE | |
| 3 | EX-03 AI 어댑터 | codex | DONE | |
| 4 | EX-04 유스케이스·작업·REST | claude | DONE | |
| 5 | EX-06a 텔레그램 (승인까지) | claude | DONE | |
| 6 | EX-05 렌더링·도식·내보내기 | codex | DONE | 리뷰 보정 5건 |
| 7 | EX-07 웹 화면 | codex | DONE | |
| 8 | EX-06b 텔레그램 결과물 보내기 | claude | DONE | 승인 → 캐러셀 자동 생성 → 앨범+원본 전송 |
| 9 | EX-T 실제 한 편 끝까지 | claude | DONE | 트윌 vs 헤링본 15장, 한도 약 20% |
| 10 | L2 텔레그램 코디 안내에 레이어드 결과 | claude | DONE | 확인 모드는 승인 질문에, 자동 모드는 알림으로 |
| 11 | EX-08b 원고에 사진 장 지정 (프롬프트 v3, 사진 예산 0–2) | claude | DONE | 사용자 결정: 도식+사진 |
| 12 | EX-08a 사진 생성·저장·쓰기/다시/빼기 | codex | DONE | 하네스 첫 사용: 한 번에 PASS, 리뷰에서 스타일만 보정 |
| 13 | EX-08c 사진 장 렌더·웹 화면 | codex→claude | DONE | 코덱스 한도 95%라 사용자 요청으로 Claude가 마무리 |
| 14 | CA-1 CLOSET ARCHIVE 틀·레이아웃 (옷 정보, 한국어) | claude | DONE | 폰트, 고정 틀, cover·split·top-photo·text·figure·table·list·closing. 마지막 로고 장 (V18) |
| 15 | CA-2 원고 구조 v3·작성 지시 v5 (장르 테마 6종, 영문 라벨, 장별 사진·종류, 연표·색 견본, 사진 0..10) | claude | DONE | docs/CLOSET-ARCHIVE.md §8–9. 실제 AI 작성은 아직 안 돌려 봄 |
| 16 | CA-3 사진 모아 고르는 화면, 장르 바꾸기 | claude | DONE | 디테일 4분할 장은 미룸 (DECISIONS) |
| 17 | CA-4 중국어판 (번역 작업, 내보내기, 웹 화면) | claude | DONE | 아메카지 편으로 실제 확인. 텔레그램 전달은 TR-3에서 |
| 18 | CA-5 룩북을 같은 시스템으로 | claude | DONE | 스웨이드 코트 룩북 다시 렌더 |
| 19 | CA-6 실제 한 편 끝까지 + 한도 측정 | claude | DONE | MA-1 항공점퍼 15장, 사진 8장 = 5시간 한도 약 4%p (E11) |
| 20 | TR-1 매일 자동 트랙 설계 | claude | DONE | docs/TRACKS.md. 사용자 결정 #4·#5 대기 |
| 21 | CA-7 쓰지 않게 된 9:16 장 정리 (구성·CSS·편집 화면의 릴스 탭) | claude | DONE | 2026-11-27. 9:16 장을 더는 만들지 않음, 남아 있던 9:16 장은 V25가 지움 (4:5 장과 같은 데이터에서 다시 만들 수 있는 것). 안전 영역 검사·CSS·편집 화면 탭 삭제 |
| 22 | TR-2·3 요청하면 알아서 만들기 (`/post`, 주제 풀, 자동 검토, 텔레그램 3단 전달, 웹 카드) | claude | DONE | 매일 시각 시작은 사용자 결정으로 뺌. 실제 텔레그램 전달은 봇 토큰 뒤 확인 |
| 23 | TR-4 인스타그램 게시 (단계 B): `publishing` 모듈, R2, 텔레그램·웹 버튼 | claude | DONE | 실제 게시는 키를 넣은 뒤 확인 (DECISIONS #5). 단계 C (버튼 없이 자동)는 만들지 않음 |
| 24 | 알아서 만들기: AI 주제 제안, 사진 품질 자동 검사 | claude | DONE | 2026-11-27. 사진 검사는 한 편의 사진을 한 번의 호출로 (V27), 주제 제안은 웹 카드의 버튼 (갈래마다 3개). 실제 Codex로 확인함 (2026-11-27, 앱 밖에서 같은 명령으로): 주제 제안은 갈래마다 3개, 풀과 겹침 없음 (입력 약 1.4만 토큰). 사진 검사는 이미 고른 아메카지 편 12장 전부 통과 (입력 약 3.8만 토큰), 일부러 넣은 글자·워터마크·요청과 다른 종류 4장은 전부 탈락. 손·얼굴 오류는 표본이 없어 못 봄 |
| 25 | 인스타그램 토큰 자동 연장 (60일 만료 전 `refresh_access_token`, 토큰을 DB에 보관) | claude | DONE | 2026-11-27. V26 `instagram_token`, 12시간마다 확인해 약 10일마다 연장. 실제 연장은 키를 넣은 뒤 확인 |
| 26 | 고친 내용을 다음 글에 반영 (수정 기록 → 글쓰기 규칙 → 작성 지시에 포함) | — | 대기 | 사용자가 물어봄 (2026-11-20), 만들지는 아직 정하지 않음 |
| 27 | 상태 점검 수정 4건 (게시 중복 방지, 리스 연장, 백업, 작업 폴더·로그 정리) | claude | DONE | 2026-11-26. 이어서 같은 날: Codex 한도 문구는 실패한 실행의 모델 글 밖에서만 찾음 (해제 시각도 이제 읽힘), 비밀번호 5번 틀리면 5분 멈춤, README·PROJECT·PRD의 장수·릴스 표현, 웹 테스트 추가 |
| 28 | North Star 지표 읽기 (`bash deploy/mac.sh metrics`) | claude | DONE | 2026-11-27. 기록된 것만: 코디당 시도, 색 차이, 비용, 렌더 실패, AI 호출. 눈으로 본 "게시 가능"과 조작 시간은 기록이 없어 못 낸다 |
| 29 | 전체 검토 (다섯 영역, 고치지는 않음) | claude | DONE | 2026-11-27. [REVIEW-2026-11-27.md](../REVIEW-2026-11-27.md). 잠금 우회는 실행으로 확인. 무엇부터 고칠지는 사용자 결정 |
| 30 | 검토 수정 1차: 잠금 우회, 작업 최종 실패 알림·다시 걸기, 항목 id, 웹 생성 화면, 텔레그램 전달 | claude | DONE | 2026-11-27. 사용자 "순서대로 고치기". 내용과 남은 것은 REVIEW 문서 맨 위 표 |
| 31 | 검토 수정 2차: Codex 프로세스 정리, 재시작 뒤 회수, 잠든 뒤 리스, 한도 대기, FFmpeg 제한 시간, Chromium 다시 띄우기, 자동 글의 두 틈, 인스타그램 중복의 두 틈, API 타입 다시 만들기, 문서 사실 불일치 | claude | DONE | 2026-11-27. [REVIEW-2026-11-27.md](../REVIEW-2026-11-27.md) 맨 위 표 |
| 32 | 검토 수정 3차: 글자 수 한도(실측), 도식 데이터 검증·판정 연결, `/post` 하나씩, 사이즈표 칸 수, 색 게이트, 심사 빈 값, 이미지 지시문의 옷 종류, 세션 키, 웹 401·저장·한도 알림·한국어 문구, 백업(작업 중 코드·암호화·되살리기 연습), pid | claude | DONE | 2026-11-27. Codex에 넘긴 웹 단위(W-32a)는 한도로 시작하지 못해 직접 했다. [REVIEW-2026-11-27.md](../REVIEW-2026-11-27.md) 3차 표 |
| 33 | 남은 검토 항목: 예산 장치 정리, 9:16 잔재 문서, 안 쓰는 API·컴포넌트, 문서에만 있는 게이트, 코디 슬롯 검사, 내 옷장 모드 사진 첨부 | — | 대기 | 예산 장치와 PRD·AGENTS 규칙은 사용자 결정 |
| 34 | 방향 전환 CL-1~CL-4: 옷장 코디 세트 (가진 옷 3 + 이걸 사면 3 + 살 만한 것), 매일 아침 오늘 코디·낮 살 만한 것, iPhone 앱 | claude (+codex 앱) | 진행 중 (서버 CL-1~3, 앱 뼈대 CL-3a 끝, 2026-11-29. 실제 휴대폰 확인 전) | [PLAN-CLOSET.md](../PLAN-CLOSET.md) §5. 33은 숨긴 기능에 관한 것이라 보류 |
| 35 | CL-7 앱: 옷 정보 고치기·옮기기·보관 | codex | DONE | [CL-7](CL-7-app-garment-edit.md) |
| 36 | CL-8 앱: 알림 시각 바꾸기 | codex | DONE | [CL-8](CL-8-app-reminder-times.md) |
| 37 | CL-9 오늘 날씨를 코디에 반영 (Open-Meteo) | 작업자 Claude | DONE | [CL-9](CL-9-weather.md). 약관·라이선스는 총괄이 확인 (비상업 무료, CC BY 표시) |
| 38 | CL-10 날씨 위치: 도시 고르기 + 휴대폰 위치 (약 10km로 반올림) | 작업자 Claude | DONE | [CL-10](CL-10-weather-location.md). 사용자 "도시 설정도 되고 휴대폰 위치도 되게" |
| 39 | SR-1 옷 모양 속성 (핏·기장 단계·바지/치마 모양·두께·방수 등): 분석 지시문 v2, 앱 편집 | 작업자 Claude | DONE | [SR-1](SR-1-garment-shape.md). 규칙 엔진 2단계 ([STYLE-RULES](../STYLE-RULES.md) §8) |
| 40 | SR-2 글→값 표: 색 (CIELAB·CIEDE2000·중립 분류), clo, 격식·소재·무늬·스타일 표, 모양 추측 | 작업자 Claude | DONE | [SR-2](SR-2-garment-traits.md). 외부 자료는 [THIRD-PARTY-NOTICES](../../THIRD-PARTY-NOTICES.md) |
| 41 | SR-3 규칙 엔진: 금지 H1–H12, 점수 6개 (C·S·F·T·W·P + N), MMR로 3개 고르기, 한 줄 설명, 공식 시험 | 작업자 Claude | DONE | [SR-3](SR-3-rule-engine.md) |
| 42 | SR-3b 반례·한겨울 규칙 (B1–B10, H13–H15, K1–K4) + 반례 시험 | 작업자 Claude | DONE | [SR-3b](SR-3b-counterexample-rules.md) |
| 43 | SR-4 아침 오늘 코디를 엔진으로 (AI 안 부름, 못 만들면 AI로) | 작업자 Claude | DONE | [SR-4](SR-4-daily-look-engine.md) |
| 44 | SR-3c 엔진 보정: 패딩 범위, 플란넬 겨울 전용, 묵직한 신발 추측, 못 거른 반례 | 작업자 Claude | DONE | [SR-3c](SR-3c-engine-fixes.md) |
| 45 | SR-6 "이걸 사면" (낮 살 만한 것)을 엔진으로: 위시리스트 → 틀 후보, 새 코디 수 ≥ 3 | 작업자 Claude | DONE | [SR-6](SR-6-buy-engine.md). 후보 틀 `style/buy-templates.csv` (총괄) |
| 46 | SR-7 "코디 짜기"를 엔진으로: 기준 옷 고정, 바라는 점이 상황 낱말뿐이면 엔진 (출근·데이트·하객 …), 이걸 사면 3개 | 작업자 Claude | DONE | [SR-7](SR-7-request-looks-engine.md) |
| 47 | SR-8 `ClosetJobs` 나누기 (엔진 갈래를 `ClosetRules`로, 동작 그대로) | 작업자 Claude | DONE | [SR-8](SR-8-closet-jobs-split.md) |
| 48 | SR-9 옷 속성 더하기: 금속 색, 굽, 부츠 목, 깊은 넥, 광택, 질감 (분석 v3, 앱 편집) | 작업자 Claude | DONE | [SR-9](SR-9-more-garment-attributes.md) |
| 49 | SR-11 추위 민감도·내복 설정 (V30, 앱 설정, 엔진 체감 보정) | 작업자 Claude | DONE | [SR-11](SR-11-cold-sensitivity.md) |
| 50 | SR-10 새 속성 규칙: 벨트·구두 가죽색, 금속, 양말, 바닥 기장 + 굽, 부츠 목, 깊은 넥, 니트 질감, 액세서리 수 | 작업자 Claude | DONE | [SR-10](SR-10-attribute-rules.md) |
