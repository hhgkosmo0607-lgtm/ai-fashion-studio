# AI Fashion Studio — 내 옷장 코디

내 옷장 사진만 등록하면 매일 아침 날씨에 맞는 코디를 골라 주고, "이 옷 하나를 사면 새 코디가 몇 개 생기는지"로 살 만한 옷을 알려 주는 휴대폰 앱 (서버 `backend/`, 앱 `mobile/`).
코디는 AI에 매번 묻지 않고 규칙 엔진이 고른다: [docs/STYLE-RULES.md](docs/STYLE-RULES.md). 방향과 진행은 [docs/PLAN-CLOSET.md](docs/PLAN-CLOSET.md), 소개는 [docs/applications/사업계획서.md](docs/applications/사업계획서.md). 시연 영상과 화면: [docs/applications/demo/](docs/applications/demo/).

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
