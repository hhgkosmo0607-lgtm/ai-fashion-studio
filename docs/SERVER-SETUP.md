# 집 서버 만들기 (N100 미니PC + Ubuntu)

> 2026-11-07 결정: 항상 켜 두는 집 서버는 **N100 미니PC (메모리 16GB, 저장 256GB 이상) + Ubuntu Desktop 24.04 LTS**.
> 이유: 코덱스 CLI가 정식 지원하는 OS, 강제 재부팅 없음, 가벼움, Docker로 설치·업데이트가 명령 한 줄. 화면이 있어 직접 쓸 수도 있다.

## 1. 미니PC 준비 (30분, 한 번)
1. 다른 PC에서 [Ubuntu Desktop 24.04 LTS](https://ubuntu.com/download/desktop) 이미지를 받아 USB에 굽기 (balenaEtcher 등)
2. 미니PC에 USB를 꽂고 켜서 설치 ("Ubuntu 설치" → 디스크 전체 사용). 사용자 이름과 비밀번호 정하기
3. 설치가 끝나면 터미널을 열고:
   ```bash
   sudo apt-get update && sudo apt-get install -y git
   git clone <이 저장소 주소> ai-fashion-studio && cd ai-fashion-studio
   bash deploy/install-ubuntu.sh
   ```
   처음 실행은 Docker만 설치하고 끝난다. **로그아웃 후 다시 로그인**하고 같은 명령을 한 번 더 실행한다
4. ChatGPT 로그인 (코덱스, 한 번):
   ```bash
   docker compose -f compose.server.yaml exec -it app codex login --device-auth
   ```
   나오는 주소와 코드를 폰 브라우저에서 입력하고 ChatGPT Plus 계정으로 승인
5. BIOS 설정 (권장): "AC 전원 복구 시 자동 켜짐(Restore on AC Power Loss: Power On)" — 정전 뒤에도 서버가 다시 켜진다

## 2. 텔레그램 봇 연결 (5분, 한 번)
1. 텔레그램에서 **@BotFather** → `/newbot` → 봇 이름 정하기 → **토큰**을 받는다 (채팅이나 다른 곳에 붙여 넣지 말 것)
2. 미니PC의 `.env` 파일을 열어 `TELEGRAM_BOT_TOKEN=` 뒤에 토큰을 넣고 `TELEGRAM_ENABLED=true` 로 바꾼다
3. `bash deploy/update.sh`로 다시 시작 → 내 봇에게 `/start`를 보내면 **chat id**를 알려 준다
4. `.env`의 `TELEGRAM_ALLOWED_CHAT_IDS=`에 그 숫자를 넣고 `bash deploy/update.sh` 한 번 더 — 이제 나만 쓸 수 있다

## 3. 평소 사용
- **밖에서**: 봇에게 옷 사진을 보낸다 (캡션에 바라는 점). 약 40분 뒤 사진 9장과 릴스가 온다 → [TELEGRAM-BOT.md](TELEGRAM-BOT.md)
- **집에서**: 같은 와이파이의 PC나 폰 브라우저로 `http://<미니PC 주소>:8080` → 앱 비밀번호 → 편집, 사진 고르기
- **미니PC 앞에서**: 바탕화면의 브라우저로 `http://localhost:8080`
- 업데이트: `bash deploy/update.sh` (데이터와 로그인은 그대로)

## 4. 문제가 생기면
| 증상 | 확인 |
|---|---|
| 봇이 답이 없음 | `docker compose -f compose.server.yaml ps` 에서 app이 running인지, `docker compose -f compose.server.yaml logs --tail 50 app` |
| "ChatGPT 사용 한도" | 5시간 한도. 풀리면 자동으로 이어서 진행 |
| 코덱스 로그인 풀림 | 1.4의 로그인 명령을 다시 실행 |
| 앱 비밀번호를 잊음 | `.env`의 `APP_PASSWORD` 확인 |
