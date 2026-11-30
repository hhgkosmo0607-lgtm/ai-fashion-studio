# 옷장알라미

**옷장알라미**는 내 옷장 사진만 등록하면 매일 아침 날씨에 맞는 코디를 골라 주고, "이 옷 하나를 사면 새 코디가 몇 개 생기는지"로 살 만한 옷을 알려 주는 휴대폰 앱입니다. 1인 개발, MVP 단계입니다 (2026-11-30 기준).

## 먼저 볼 것

| 무엇 | 어디 |
|---|---|
| 시연 영상 (약 35초)과 화면 9장 | [docs/applications/demo/](docs/applications/demo/) |
| 사업계획서 | [docs/applications/사업계획서.md](docs/applications/사업계획서.md) |
| 코디 규칙 엔진 설명 | [docs/STYLE-RULES.md](docs/STYLE-RULES.md) |
| 제품 방향과 진행 | [docs/PLAN-CLOSET.md](docs/PLAN-CLOSET.md) |

## 화면

| 옷 등록 · AI 분석 | 오늘 입을 옷 | 오늘 살 만한 것 | 이걸 사면 |
|---|---|---|---|
| <img src="docs/applications/demo/02_closet_analysis.jpg" width="200"> | <img src="docs/applications/demo/05_today_look.jpg" width="200"> | <img src="docs/applications/demo/06_pick.jpg" width="200"> | <img src="docs/applications/demo/09_looks_buy.jpg" width="200"> |

시연에 쓴 옷 사진은 Unsplash의 무료 사진입니다.

## 무엇을 하나

- **옷 등록**: 옷 사진을 AI가 읽어 종류·색·소재·무늬·핏·기장 같은 속성으로 바꾸고, 사용자가 확인·수정합니다
- **오늘 입을 옷** (매일 아침): 내 옷만으로, 오늘 날씨와 최근 입은 기록에 맞춰 고릅니다
- **코디 짜기**: 옷 하나를 기준으로, 상황 (출근·면접·하객 등)에 맞춰 짭니다
- **살 만한 것**: 사면 좋은 코디가 여러 개 새로 생기는 옷만 알려 줍니다

## AI를 어디에 쓰나

| 단계 | 방식 |
|---|---|
| 옷 사진 분석 | AI (이미지 입력). 옷 한 벌에 1회 |
| 코디 고르기 (오늘 입을 옷, 코디 짜기, 살 만한 것) | **AI 호출 없음.** 규칙 엔진 |
| 규칙이 읽을 수 없는 요청 글 | AI. 그런 글이 있을 때만 |
| 입혀 보기 사진 (사람이 입은 모습) | 이미지 AI. 요청할 때만. **계획 단계, 아직 없음** |

규칙 엔진은 색채학 (CIELAB·CIEDE2000), 실루엣·비율, 드레스코드 격식, 소재·무늬 섞기, 기온별 보온 (ASHRAE clo 값)을 금지 규칙과 점수로 옮긴 것입니다. 같은 옷장·같은 날씨면 같은 답이 나오고, 추천 이유를 한 줄로 보여 줍니다.

## 지금 상태

| 항목 | 값 |
|---|---|
| 서버 | Java 25, Spring Boot 4, PostgreSQL (`backend/`) |
| 앱 | Expo (React Native), iPhone·안드로이드 공용 (`mobile/`) |
| 백엔드 자동 테스트 | 620여 개 |
| 규칙 엔진 시험 | 출처를 확인한 코디 공식 102개 중 70.6% 통과, 나쁜 코디 반례 43개 중 83.7% 거름 |
| 아직 안 한 것 | 실제 휴대폰 확인, 클라우드 서버 이전, OpenAI API 연결 (지금은 개인 구독으로 시험), 입혀 보기 |

이 저장소는 2026-11-30의 코드와 문서를 그대로 옮긴 사본입니다. 저장소와 코드 안의 이름 `ai-fashion-studio`는 개발용 이름입니다.

---

## 개발자용

아래는 2026-11-29 방향 전환 전에 만든 기능이다 (메뉴에서 숨겼고 코드는 남아 있다).

옷 캡처 한 장 → AI 분석 → 코디 6개 → 같은 모델의 착장 사진 → Instagram 캐러셀 16장(4:5)과 그 장들을 이어 붙인 릴스(4:5, 약 30초).
주제만 주면 옷 정보 글(한국어·중국어 캐러셀, 릴스)도 만들고, 텔레그램에서 요청·수령하고 버튼으로 인스타그램에 올린다.
개인용, 휴대폰에서 사용. 설계와 진행 상황은 [docs/PROJECT.md](docs/PROJECT.md), 휴대폰 연결은 [docs/PHONE-SETUP.md](docs/PHONE-SETUP.md).

## 필요한 것
- macOS, Java 25, Node 20+, FFmpeg, Colima(또는 Docker)
- Codex CLI에 ChatGPT Plus 계정으로 로그인 (`codex login`). 분석, 코디, 이미지, 품질 검사가 모두 이 구독 안에서 돈다 (추가 요금 없음, 5시간·주간 한도 있음)

## 실행

메뉴 막대 앱: `bash deploy/mac-app/build.sh` 한 번 → 응용 프로그램의 **AI Fashion Studio** 실행 → 메뉴 막대 티셔츠 아이콘. 터미널로는:

```bash
bash deploy/mac.sh start     # DB, 웹 빌드, 서버를 한 번에 (백그라운드). http://127.0.0.1:8080
bash deploy/mac.sh stop      # 끄기
```

텔레그램 봇 연결, 로그, 문제 해결은 [docs/MAC-RUN.md](docs/MAC-RUN.md). 나중에 미니PC로 옮길 때는 [docs/SERVER-SETUP.md](docs/SERVER-SETUP.md).

## 개발

| 할 일 | 명령 |
|---|---|
| 백엔드 테스트 (Testcontainers, 실제 Chromium·FFmpeg 렌더 포함) | `./backend/gradlew -p backend test` |
| 웹 개발 서버 (API는 8080으로 전달) | `cd web && npm run dev` |
| 웹 테스트 | `cd web && npm test` |
| API 타입 다시 만들기 | 백엔드 테스트 실행 → `cd web && npm run api` |
| ChatGPT 한도 사용률 | `experiments/codex_usage.sh` (앱 홈 화면에도 표시) |
