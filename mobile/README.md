# 내 옷장 (휴대폰 앱)

옷장 코디 앱의 화면. 서버는 저장소의 `backend/`이고, 설계는 [docs/PLAN-CLOSET.md](../docs/PLAN-CLOSET.md).

```bash
npm install
npx expo start        # 휴대폰의 Expo Go 앱으로 QR을 찍는다
npx tsc --noEmit      # 타입 검사
npx expo lint
npm run api           # 서버 API 타입 다시 만들기 (web/openapi.json에서)
```

- 처음 열면 서버 주소와 앱 비밀번호를 묻는다. 서버는 Mac 안에서만 열려 있으므로 휴대폰은 Tailscale 주소로 연결한다 ([docs/PHONE-SETUP.md](../docs/PHONE-SETUP.md))
- 화면은 `src/app/` (오늘 `index`, 코디 `looks`, 옷장 `closet`, 설정 `settings`), 서버 호출은 `src/lib/`
- Expo는 버전마다 API가 바뀐다. 고치기 전에 설치된 버전의 문서나 `node_modules`의 타입을 먼저 본다 ([AGENTS.md](AGENTS.md))
