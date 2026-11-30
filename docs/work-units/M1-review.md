# M1 리뷰 의견 (Claude Code, 2026-11-10) — 모두 고쳐 주세요

범위는 M1과 같음 (`deploy/mac-app/` 세 파일만).

1. **[높음] 창을 닫았다 다시 열면 죽을 수 있음** — 코드로 만든 `NSWindow` 는 `isReleasedWhenClosed` 기본값이 true라서
   빨간 버튼으로 닫으면 해제되는데 `AppWindow.window` 가 계속 그 객체를 가리킨다. `created.isReleasedWhenClosed = false`

2. **[높음] 복사·붙여넣기가 안 됨** — `LSUIElement` 앱은 메인 메뉴가 없어서 웹 입력칸에서 ⌘C ⌘V ⌘X ⌘A ⌘Z 가 동작하지 않는다
   (비밀번호 붙여넣기도 안 됨). 화면에 안 보이는 메인 메뉴를 만들어 `NSApp.mainMenu` 로 둔다: 앱 메뉴(창 닫기 ⌘W),
   편집 메뉴(실행 취소 ⌘Z `undo:`, 다시 실행 ⇧⌘Z `redo:`, 오려두기 `cut:`, 복사 `copy:`, 붙여넣기 `paste:`, 모두 선택 `selectAll:`).
   target은 nil (first responder로 가게)

3. **[중간] 서버 꺼짐 안내가 브라우저로 나감** — `showOffline()` 의 `loadHTMLString(..., baseURL: nil)` 은 `about:blank` 로
   이동하는데 `decidePolicyFor action` 이 host가 127.0.0.1이 아니라서 기본 브라우저로 열고 취소한다.
   `http`/`https` 가 아닌 scheme (`about`, `data`, `blob`) 은 창 안에서 허용할 것. `blob:` 은 웹 앱의 사진 저장에 쓰인다

4. **[중간] 앱 열기 때마다 새로고침** — 이미 열린 창이면 `load` 하지 말고 앞으로만 가져온다. 창을 처음 만들 때,
   또는 지금 보이는 페이지가 서버 주소가 아닐 때 (꺼짐 안내를 보고 있을 때) 만 서버 주소를 불러온다

5. **[낮음] 경로에 공백이 있으면 build.sh 실패** — `PlistBuddy -c "Set :AIFSProjectPath $PROJECT_ROOT"` 는 공백에서 끊긴다.
   `plutil -replace AIFSProjectPath -string "$PROJECT_ROOT" "$CONTENTS/Info.plist"` 로 바꿀 것

확인: M1의 수용 기준 세 가지를 다시 통과시킬 것.
