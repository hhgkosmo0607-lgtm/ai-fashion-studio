#!/usr/bin/env bash
# One-time setup of the home server on Ubuntu 24.04 (docs/SERVER-SETUP.md).
# Run from the project folder:  bash deploy/install-ubuntu.sh
set -euo pipefail
cd "$(dirname "$0")/.."

if ! command -v docker >/dev/null; then
  echo "== Docker 설치"
  sudo apt-get update
  sudo apt-get install -y docker.io docker-compose-v2
  sudo usermod -aG docker "$USER"
  echo "Docker를 설치했어요. 로그아웃 후 다시 로그인한 뒤 이 스크립트를 한 번 더 실행해 주세요."
  exit 0
fi

if [ ! -f .env ]; then
  cp .env.example .env
  pw=$(openssl rand -hex 8)
  db=$(openssl rand -hex 12)
  sed -i "s/^APP_PASSWORD=.*/APP_PASSWORD=$pw/; s/^DB_PASSWORD=.*/DB_PASSWORD=$db/" .env
  echo "== .env를 만들었어요. 앱 비밀번호: $pw (나중에 .env에서 바꿀 수 있어요)"
  echo "   텔레그램을 쓰려면 .env의 TELEGRAM_BOT_TOKEN, TELEGRAM_ALLOWED_CHAT_IDS를 채운 뒤 update.sh를 실행하세요."
fi

echo "== 빌드하고 시작 (처음에는 10분 정도 걸려요)"
docker compose -f compose.server.yaml up -d --build

# never sleep: the bot must be able to work at any time
sudo systemctl mask sleep.target suspend.target hibernate.target hybrid-sleep.target >/dev/null 2>&1 || true

echo
echo "== 남은 한 단계: ChatGPT 로그인 (코덱스)"
echo "   docker compose -f compose.server.yaml exec -it app codex login --device-auth"
echo "   화면에 나오는 주소와 코드를 폰이나 PC 브라우저에서 입력하면 끝나요."
echo
echo "앱 주소: http://$(hostname -I | awk '{print $1}'):8080  (같은 와이파이에서)"
