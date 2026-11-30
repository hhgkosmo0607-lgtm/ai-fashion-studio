# 맥에서 돌리기 (당분간 기본 방식)

미니PC를 사기 전까지는 이 맥이 서버다. 웹 앱과 텔레그램 봇이 맥에서 같이 돈다. 미니PC로 옮길 때는 [SERVER-SETUP.md](SERVER-SETUP.md).

## 메뉴 막대 앱 (추천)

화면 맨 위 메뉴 막대의 티셔츠 아이콘으로 켜고 끄고 연다. 화면은 웹 앱 그대로이고, 서버를 켜고 끄는 일은 아래 `deploy/mac.sh`를 대신 불러 준다.

- 설치 (한 번, 코드를 받은 뒤 다시 할 때도): `bash deploy/mac-app/build.sh` → `~/Applications/AI Fashion Studio.app`
- 처음 열기: Finder → 홈 → 응용 프로그램 → **AI Fashion Studio** 더블클릭 (Dock에는 안 보이고 메뉴 막대에 아이콘이 생긴다)
- 메뉴: 상태(켜짐/꺼짐) · ChatGPT 한도 · **앱 열기**(⌘O, 앱 창) · 브라우저로 열기 · 켜기/끄기 · **맥 켜면 자동 시작** · 로그 보기 · 메뉴 앱 끝내기
- 아이콘: 티셔츠 = 켜짐, 흐린 티셔츠 = 꺼짐, 모래시계 = 켜는 중/끄는 중 (처음 켤 때는 빌드 때문에 몇 분)
- "맥 켜면 자동 시작"을 체크하면 다음 로그인부터 메뉴 앱이 뜨고 서버도 켠다
- 앱 창에서 사진 올리기, 저장(다운로드 폴더), 복사·붙여넣기 모두 된다. 메뉴 앱을 끝내도 서버는 계속 돈다
- 메뉴 앱 기록: `~/ai-fashion-studio-data/logs/menubar.log`. 코드: `deploy/mac-app/` (작업 단위 [M1](work-units/M1-menubar-app.md))

## 명령 (터미널)

| 할 일 | 명령 |
|---|---|
| 켜기 (DB, 빌드, 앱을 한 번에) | `bash deploy/mac.sh start` |
| 끄기 | `bash deploy/mac.sh stop` |
| 코드를 바꾼 뒤 다시 켜기 | `bash deploy/mac.sh restart` |
| 켜져 있나 | `bash deploy/mac.sh status` |
| 로그 보기 (Ctrl+C로 나옴) | `bash deploy/mac.sh logs` |
| 지금 백업 | `bash deploy/mac.sh backup` |
| 지표 보기 (코디당 시도, 색 차이, 렌더 실패, AI 호출) | `bash deploy/mac.sh metrics` |

- 앱은 백그라운드에서 돈다. 터미널을 닫아도 계속 돈다
- 켜져 있는 동안 맥이 스스로 잠들지 않는다 (`caffeinate -i`). 단, **뚜껑을 닫으면 잠든다** (외부 모니터·전원이 모두 연결된 경우만 예외). 밖에서 봇을 쓰려면 뚜껑을 열어 두고 전원에 꽂아 둔다
- 맥을 재부팅하면 `bash deploy/mac.sh start`를 한 번 다시 실행한다
- 데이터: `~/ai-fashion-studio-data` (사진, 결과물, `logs/app.log`). DB는 Colima 안의 Docker 볼륨
- 작업 폴더 (`work/`)는 7일 동안 아무것도 바뀌지 않은 것을 앱이 6시간마다 지운다. `logs/app.log`는 10MB를 넘으면 켤 때 `app.log.1`로 넘긴다
- **백업** (`deploy/backup.sh`): 켤 때 하루에 한 번, `~/ai-fashion-studio-backups/날짜-시각/`에 DB (`db.sql.gz`), 사진·결과물 (`data/`, 안 바뀐 파일은 지난 백업과 같은 파일을 가리켜 자리를 거의 안 쓴다), git 기록 (`repo.bundle`), 커밋 안 된 변경 (`work.patch`, 새 파일은 `work-files.tar.gz`), `.env` (`env`)를 담는다. 최근 7개만 남긴다
  - 기본 위치는 앱과 같은 디스크라 DB가 깨지거나 폴더를 지운 경우만 막는다. 맥을 잃는 경우까지 막으려면 `.env`에 `BACKUP_DIR=/Volumes/외장디스크/...` (또는 동기화되는 폴더)를 넣는다. `~/...`도 된다
  - **비밀 정보**: `.env`와 DB(인스타그램 토큰)에 비밀이 있다. `.env`에 `BACKUP_PASSPHRASE=긴 문장`을 넣으면 둘을 암호화한다 (`env.enc`, `db.sql.gz.enc`). 이 문장은 **맥 밖에도** (비밀번호 관리자 등) 적어 둔다. 맥을 잃으면 그것 없이는 못 연다. 동기화 폴더인데 이 값이 없으면 백업할 때마다 경고가 나온다
  - **되살리기 연습**: `bash deploy/restore-check.sh` — 가장 최근 백업의 DB를 임시 DB에 넣어 보고 표 수, 마이그레이션 번호, 저장소 묶음 상태를 알려 준 뒤 지운다. 쓰고 있는 DB는 건드리지 않는다
  - **실제 되살리기** (앱을 끈 상태에서. 켜져 있는 DB에 덤프만 흘려 넣으면 덤프 뒤에 생긴 표가 남고 마이그레이션 기록만 과거로 가서, 다음에 켤 때 Flyway가 멈춘다):
    1. `bash deploy/mac.sh stop`
    2. `docker compose exec -T postgres psql -U aifashion aifashion -c 'DROP SCHEMA public CASCADE; CREATE SCHEMA public;'`
    3. `gzip -dc db.sql.gz | docker compose exec -T postgres psql -U aifashion aifashion` (암호화했으면 `openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -in db.sql.gz.enc | gzip -dc | …`, 문장을 물어본다)
    4. 파일 `rsync -a data/ ~/ai-fashion-studio-data/`
    5. 코드 `git clone repo.bundle ai-fashion-studio && cd ai-fashion-studio && git apply ../work.patch && tar -xzf ../work-files.tar.gz` (뒤의 두 파일은 있을 때만), `.env`는 `env`(또는 `openssl enc -d … -in env.enc -out .env`)
    6. `bash deploy/mac.sh start`

## 텔레그램 봇 연결 (한 번만)

1. 텔레그램에서 **@BotFather** → `/newbot` → 봇 이름 정하기 → **토큰**을 받는다. 토큰은 채팅이나 다른 곳에 붙여 넣지 않는다
2. 처음 `start`를 하면 프로젝트 폴더에 `.env`가 생긴다. 텍스트 편집기로 열어서
   - `TELEGRAM_ENABLED=true`
   - `TELEGRAM_BOT_TOKEN=` 뒤에 토큰
3. `bash deploy/mac.sh restart` → 내 봇에게 `/start`를 보내면 **chat id**를 알려 준다
4. `.env`의 `TELEGRAM_ALLOWED_CHAT_IDS=`에 그 숫자를 넣고 `bash deploy/mac.sh restart` 한 번 더. 이제 나만 쓸 수 있다

`.env`는 git에 올라가지 않는다 (`.gitignore`). 앱 비밀번호(`APP_PASSWORD`)도 여기 있다.

## 쓰는 법

- 봇에게 옷 사진을 보낸다 (캡션에 바라는 점, 예: "출근룩 위주"). 약 40분 뒤 사진 9장, 원본 파일, 릴스가 온다
- 옷장에만 넣기: 옷 사진 캡션에 `옷장` (예: "옷장 겨울 코트")
- 사이즈표: 사이즈표 캡처를 캡션 `사이즈 M`으로 보내면 마지막으로 보낸 옷에 치수가 저장된다 (1분쯤). 웹 앱에서는 내 옷장 → [사이즈]
- `/status` 진행 상황, `/mode confirm` 중간중간 확인받기, `/mode auto` 끝까지 알아서, `/cancel` 취소
- 자세한 흐름: [TELEGRAM-BOT.md](TELEGRAM-BOT.md)

## 문제가 생기면

| 증상 | 할 일 |
|---|---|
| `start`가 "시작하지 못했어요" | `bash deploy/mac.sh logs`로 마지막 오류 확인 |
| DB 연결 오류 | `colima status`. 꺼져 있으면 `colima start` 후 다시 `start` |
| Colima가 "input/output error" | 디스크가 가득 찬 것. 10GB 이상 비운 뒤 `colima stop && colima start` |
| 봇이 대답 없음 | `status`로 켜져 있나, 맥이 잠들지 않았나, `.env`의 `TELEGRAM_ENABLED=true`인가 |
| "한도" 안내 | ChatGPT Plus 5시간 한도. 30분마다 자동으로 다시 시도한다 |
