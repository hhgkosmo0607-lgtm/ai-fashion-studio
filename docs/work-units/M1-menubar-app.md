# M1 — 맥 메뉴 막대 앱 (Codex 작업 단위)

결정 2026-11-10: 화면은 지금 웹 앱을 그대로 쓰고, 맥에서는 작은 메뉴 막대 앱으로 켜고 끄고 연다 (사용자: "좋다 진행시켜").
서버를 켜고 끄는 일은 이미 `deploy/mac.sh start|stop|status` 가 한다. 이 앱은 그 스크립트를 부르는 얇은 껍데기다.

## 범위 (이 파일만 만든다)

- `deploy/mac-app/AIFashionStudio.swift` — 앱 전체 (한 파일, AppKit + WebKit, 외부 라이브러리 없음)
- `deploy/mac-app/Info.plist` — 번들 정보 템플릿
- `deploy/mac-app/build.sh` — 빌드와 설치

다른 파일은 수정 금지 (백엔드, 웹, `deploy/mac.sh`, 문서 모두). 문서는 리뷰어가 쓴다.

## 동작

**메뉴 막대 아이콘**
- SF Symbol `tshirt` (template image). 서버가 꺼져 있으면 흐리게 (`button.appearsDisabled = true`), 켜는 중·끄는 중이면 SF Symbol `hourglass`
- 5초마다 `GET http://127.0.0.1:8080/actuator/health` (타임아웃 2초). 200이고 본문에 `"UP"` 이면 켜짐
- 앱은 Dock에 나타나지 않는다 (`LSUIElement = true`). 같은 앱이 이미 떠 있으면 새로 뜬 쪽은 바로 종료

**메뉴 (위에서부터, 한국어)**
1. 상태 줄 (누를 수 없음): `● 켜짐` / `○ 꺼짐` / `켜는 중… (처음엔 몇 분)` / `끄는 중…` / `켜기 실패 — 로그를 확인하세요`
2. 한도 줄 (누를 수 없음): `ChatGPT 한도  5시간 63% · 주간 28%` — 아래 "한도 읽기" 참고. 못 읽으면 줄을 숨긴다
3. 구분선
4. `앱 열기` (⌘O) — 앱 창(아래)을 연다. 서버가 꺼져 있으면 먼저 켜고, 켜지면 창을 연다
5. `브라우저로 열기` — 기본 브라우저로 `http://127.0.0.1:8080`
6. `켜기` (꺼져 있을 때만) / `끄기` (켜져 있을 때만)
7. 구분선
8. `맥 켜면 자동 시작` (체크 표시 토글) — 아래 "자동 시작" 참고
9. `로그 보기` — `open -a Console ~/ai-fashion-studio-data/logs/app.log` (파일이 없으면 로그 폴더를 Finder로)
10. 구분선
11. `메뉴 앱 끝내기` (⌘Q) — 메뉴 앱만 끝낸다. 서버는 계속 돈다

**켜기 / 끄기**
- `/bin/bash <프로젝트>/deploy/mac.sh start` (또는 `stop`) 를 `Process` 로 백그라운드 실행. 메인 스레드를 막지 않는다
- 환경 변수: 상속한 환경에 `PATH=/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin` 를 덮어쓴다 (메뉴 앱은 셸 PATH가 없어서 colima, docker, node를 못 찾는다)
- 표준 출력과 오류는 `~/ai-fashion-studio-data/logs/menubar.log` 에 덧붙인다 (폴더가 없으면 만든다)
- 종료 코드가 0이 아니면 상태를 "켜기 실패" 로 두고 다음 health 확인에서 실제 상태로 돌아간다
- 실행 중에는 켜기/끄기 메뉴를 비활성화 (두 번 누르기 방지)
- 프로젝트 경로: `Bundle.main.object(forInfoDictionaryKey: "AIFSProjectPath")`. 없거나 `deploy/mac.sh` 가 없으면 상태 줄에 `프로젝트 폴더를 찾을 수 없어요 (build.sh 다시 실행)` 를 보이고 켜기를 비활성화
- `.env` 는 절대 읽지 않는다 (비밀번호, 토큰이 있다)

**앱 창**
- `NSWindow` + `WKWebView`, 제목 `AI Fashion Studio`, 처음 크기 440×900, 크기 조절 가능, 창 위치 기억 (`setFrameAutosaveName`)
- 이미 열려 있으면 앞으로 가져온다. 창을 열 때 `NSApp.activate`
- `WKWebsiteDataStore.default()` 사용 (로그인 쿠키가 남아서 30일 동안 다시 로그인 안 함)
- 웹 앱이 쓰는 기능이 WKWebView에서도 되도록 `WKUIDelegate` / `WKNavigationDelegate` / `WKDownloadDelegate` 를 구현한다
  - `<input type=file>`: `runOpenPanelWith` → `NSOpenPanel` (이미지 파일, 여러 개 허용 여부는 parameters 그대로)
  - `alert()` / `confirm()`: `runJavaScriptAlertPanel` / `runJavaScriptConfirmPanel` → `NSAlert` (확인/취소)
  - 다운로드 (JPG, ZIP, MP4 링크, `download` 속성, 표시할 수 없는 응답): `WKDownload` 로 `~/Downloads` 에 저장 (같은 이름이 있으면 ` (1)` 붙이기), 끝나면 Finder에서 그 파일을 선택해 보여 준다
  - `target=_blank` 나 `127.0.0.1:8080` 이 아닌 주소: 기본 브라우저로 연다
- 서버가 꺼져서 페이지를 못 불러오면 창 안에 간단한 HTML 안내 (`서버가 꺼져 있어요. 메뉴 막대에서 켜기를 눌러 주세요.`)

**한도 읽기** (서버 API는 로그인이 필요해서 쓰지 않는다)
- `~/.codex/sessions/` 아래 `.jsonl` 중 수정 시각이 최신인 30개를 최신부터 본다
- 각 파일에서 `"rate_limits"` 가 있는 줄을 JSON으로 읽어 `payload.rate_limits` 중 `primary` 와 `secondary` 가 **둘 다 객체인 것** 의 마지막 값을 쓴다 (`limit_id: "premium"` 에 `primary: null` 인 줄은 한도 초과로 거절된 실행이라 건너뛴다)
- 처음 찾은 파일의 값으로 `5시간 {primary.used_percent}% · 주간 {secondary.used_percent}%` 를 만든다. `primary.resets_at` (초 단위 epoch) 가 지났으면 `5시간 초기화됨` 으로 보인다
- 60초마다, 그리고 메뉴를 열 때 (`menuWillOpen`) 다시 읽는다. 파일 IO는 메인 스레드 밖에서

**자동 시작**
- 켜면: `~/Library/LaunchAgents/com.aifashion.studio.menubar.plist` 를 쓴다 (`Label`, `ProgramArguments = ["/usr/bin/open", "-a", <이 앱 번들 경로>]`, `RunAtLoad = true`). `UserDefaults` 의 `autoStartServer = true`
- 끄면: plist를 지우고 `autoStartServer = false`
- 체크 표시는 plist 파일이 있는지로 정한다
- 앱이 시작될 때 `autoStartServer` 가 true이고 서버가 꺼져 있으면 켜기를 실행한다
- `launchctl` 은 부르지 않는다 (다음 로그인부터 적용되면 충분)

## build.sh

- `set -euo pipefail`, 스크립트 위치 기준으로 프로젝트 루트를 찾는다
- `swiftc -O -swift-version 5 -target arm64-apple-macos13 -framework AppKit -framework WebKit` 로 빌드
- 번들: `AI Fashion Studio.app/Contents/{MacOS/AIFashionStudio, Info.plist}`. Info.plist는 템플릿을 복사한 뒤 `/usr/libexec/PlistBuddy` 로 `AIFSProjectPath` 에 프로젝트 루트 절대 경로를 넣는다
- 설치 위치: 기본 `~/Applications`, 환경 변수 `APP_DIR` 로 바꿀 수 있다 (테스트용). 기존 번들이 있으면 교체
- `codesign --force --deep --sign - <번들>` (ad-hoc 서명)
- 끝나면 경로와 `open "<번들>"` 안내를 출력
- 빌드 중간 파일은 `mktemp -d` 에

## Info.plist 템플릿

`CFBundleIdentifier = com.aifashion.studio.menubar`, `CFBundleName = AI Fashion Studio`, `CFBundleExecutable = AIFashionStudio`,
`CFBundlePackageType = APPL`, `CFBundleShortVersionString = 1.0`, `LSMinimumSystemVersion = 13.0`, `LSUIElement = true`,
`NSAppTransportSecurity` 에 `NSAllowsLocalNetworking = true` (http://127.0.0.1), `AIFSProjectPath` = 빈 문자열 (build.sh가 채움)

## 코드 규칙

- 한 파일 안에서 역할별로 나눈다: `ServerControl` (스크립트 실행, health), `UsageReader` (한도), `AppWindow` (WKWebView와 delegate), `LoginItem` (LaunchAgent), `StatusMenu` (메뉴와 상태), `AppDelegate`
- UI 갱신은 메인 스레드에서. 강제 언래핑(`!`)과 `try!` 금지
- 클래스마다 한 줄 주석 (왜 있는지). 주석과 코드는 영어, 사용자에게 보이는 글은 한국어

## 수용 기준 (Codex가 확인할 것)

- [ ] `swiftc -typecheck -swift-version 5 -target arm64-apple-macos13 deploy/mac-app/AIFashionStudio.swift` 경고 없이 통과
- [ ] `APP_DIR=$(mktemp -d) bash deploy/mac-app/build.sh` 성공, 번들 안 `Info.plist` 의 `AIFSProjectPath` 가 프로젝트 루트
- [ ] `plutil -lint deploy/mac-app/Info.plist` 통과
- 샌드박스에서 빌드가 막히면 막힌 명령과 오류를 요약에 적는다. 실제 실행과 클릭 확인은 리뷰어가 한다
