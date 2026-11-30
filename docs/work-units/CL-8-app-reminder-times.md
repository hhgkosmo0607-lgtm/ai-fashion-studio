# CL-8 — 앱: 알림 시각 바꾸기 (작업자 단위)

근거: [PLAN-CLOSET.md](../PLAN-CLOSET.md) §0.1 "시각은 앱 설정에서 바꾼다". 지금은 7:00·12:00 고정.
기존 패턴: `mobile/src/lib/notifications.ts` (`DEFAULT_TIMES`, `turnOnReminders`, DAILY 트리거), `mobile/src/app/settings.tsx`, `mobile/src/lib/server.tsx` (보안 저장소·웹 localStorage 읽고 쓰기 방식).
Expo 문서를 기억으로 쓰지 말 것: 설치된 `node_modules/expo-notifications`, `node_modules/expo-secure-store`의 `.d.ts`를 본다 (`mobile/AGENTS.md`).

## 범위 (이 파일들만 만들거나 고친다)

- 새 `mobile/src/lib/prefs.ts`: 알림 시각 두 개 `{ morning: {hour, minute}, midday: {hour, minute} }`를 저장·읽기
  - 휴대폰: `expo-secure-store` (키 `closet.reminders`), 웹: `localStorage`. 읽기 실패·값 없음 → `DEFAULT_TIMES`
  - 시각 검사: 시 0–23, 분 0·15·30·45만 (다른 값은 기본값으로)
- `mobile/src/lib/notifications.ts`: `turnOnReminders(times)`가 받은 시각으로 예약. 알림이 켜져 있을 때 시각을 바꾸면 다시 예약하는 함수 `reschedule(times)`
- `mobile/src/app/settings.tsx`: 아침·낮 시각을 고르는 줄 두 개. 각 줄에 [−] [+] 버튼으로 15분씩 움직이고, 가운데 "7:00"처럼 보인다 (외부 시간 선택 라이브러리를 새로 넣지 않는다)
  - 바꾸면 바로 저장하고, 알림이 켜져 있으면 다시 예약
  - 안내 한 줄: "아침 코디는 서버가 7시부터 만들어요. 그보다 이르게 알림을 맞추면 앱에서 [지금 만들기]를 눌러야 해요."

## 하지 않는 것

- 서버 쪽 시각 설정 (`app.closet.*`), 다른 화면, 새 패키지 설치

## 수용 기준

CHECK: cd mobile && npx tsc --noEmit
CHECK: cd mobile && npx expo lint

- [ ] 위 두 검사 통과
- [ ] 아침은 4:00–11:45, 낮은 11:00–18:00 밖으로 못 움직임
