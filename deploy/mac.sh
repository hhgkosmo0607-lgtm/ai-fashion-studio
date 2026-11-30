#!/usr/bin/env bash
# Runs the whole app (web + Telegram bot) on this Mac in the background (docs/MAC-RUN.md).
#   bash deploy/mac.sh start | stop | restart | status | logs | backup | metrics
# Secrets come from .env (git-ignored); only APP_PASSWORD, TELEGRAM_*, R2_* and INSTAGRAM_* are read here,
# the local Postgres keeps its dev password from compose.yaml.
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT=$(pwd)
DATA="$HOME/ai-fashion-studio-data"
PIDFILE="$DATA/app.pid"
LOG="$DATA/logs/app.log"
JAR="$ROOT/backend/build/libs/app.jar"
URL="http://127.0.0.1:8080"

# the pid file outlives a reboot, and macOS hands its number to another program: only our jar counts as running,
# otherwise start would say "already running" and stop would end that other program
running() {
  [ -f "$PIDFILE" ] || return 1
  local pid
  pid=$(cat "$PIDFILE")
  kill -0 "$pid" 2>/dev/null || return 1
  ps -p "$pid" -o command= 2>/dev/null | grep -qF "$JAR"
}

ensure_env() {
  if [ ! -f .env ]; then
    pw=$(openssl rand -hex 8)
    {
      echo "# Never commit this file."
      echo "APP_PASSWORD=$pw"
      echo "TELEGRAM_ENABLED=false"
      echo "TELEGRAM_BOT_TOKEN="
      echo "TELEGRAM_ALLOWED_CHAT_IDS="
    } > .env
    chmod 600 .env
    echo "== .env를 만들었어요 (앱 비밀번호는 .env의 APP_PASSWORD)"
  fi
  for key in APP_PASSWORD APP_ALLOWED_ORIGINS TELEGRAM_ENABLED TELEGRAM_BOT_TOKEN TELEGRAM_ALLOWED_CHAT_IDS \
      R2_ACCOUNT_ID R2_BUCKET R2_ACCESS_KEY_ID R2_SECRET_ACCESS_KEY R2_PUBLIC_BASE_URL INSTAGRAM_USER_ID INSTAGRAM_ACCESS_TOKEN; do
    value=$(grep -E "^$key=" .env | tail -1 | cut -d= -f2- || true)
    # KEY="value" and KEY='value' are common in .env files; the quotes are not part of the value
    value="${value%\"}"; value="${value#\"}"; value="${value%\'}"; value="${value#\'}"
    # a key that is missing or empty in .env is left unset, so the app uses its default (an empty value would not
    # parse as true/false or as a time of day)
    if [ -n "$value" ]; then export "$key=$value"; else unset "$key"; fi
  done
  if [ "${TELEGRAM_ENABLED:-false}" = "true" ] && [ -z "${TELEGRAM_BOT_TOKEN:-}" ]; then
    echo "!! TELEGRAM_ENABLED=true인데 TELEGRAM_BOT_TOKEN이 비어 있어요. .env를 확인하세요."
    exit 1
  fi
}

ensure_db() {
  if ! colima status >/dev/null 2>&1; then
    echo "== Docker 엔진(Colima) 시작"
    colima start
  fi
  docker compose up -d --wait >/dev/null
}

build() {
  index=backend/src/main/resources/static/index.html
  if [ ! -f "$index" ] || [ -n "$(find web/src web/index.html web/package.json -newer "$index" 2>/dev/null | head -1)" ]; then
    echo "== 웹 화면 빌드"
    (cd web && { [ -d node_modules ] || npm ci; } && npm run build >/dev/null)
  fi
  echo "== 서버 빌드"
  ./backend/gradlew -q -p backend bootJar -x test
  cp "$(ls -t backend/build/libs/*.jar | grep -v plain | head -1)" "$JAR.new"
  mv "$JAR.new" "$JAR"
}

start() {
  if running; then
    echo "이미 실행 중이에요 (pid $(cat "$PIDFILE")). $URL"
    return
  fi
  ensure_env
  ensure_db
  build
  mkdir -p "$(dirname "$LOG")"
  # the log is only ever appended to: start a new one past 10 MB and keep the one before
  if [ -f "$LOG" ] && [ "$(wc -c < "$LOG")" -gt 10485760 ]; then
    mv "$LOG" "$LOG.1"
  fi
  # once a day at most; a failed backup must not keep the app from starting
  bash deploy/backup.sh if-due || echo "!! 백업하지 못했어요 (앱은 그대로 켜요). 확인: bash deploy/mac.sh backup"
  # caffeinate -i: the Mac does not idle-sleep while the app runs, so the bot can answer from outside
  nohup caffeinate -i java -jar "$JAR" >>"$LOG" 2>&1 &
  echo $! > "$PIDFILE"
  echo -n "== 시작 중"
  for _ in $(seq 1 90); do
    if curl -fs "$URL/actuator/health" >/dev/null 2>&1; then
      echo
      echo "켜졌어요: $URL  (텔레그램 봇: ${TELEGRAM_ENABLED:-false})"
      return
    fi
    if ! running; then
      echo
      echo "!! 시작하지 못했어요. 로그: bash deploy/mac.sh logs"
      exit 1
    fi
    echo -n "."
    sleep 2
  done
  echo
  echo "!! 3분 안에 응답이 없어요. 로그: bash deploy/mac.sh logs"
  exit 1
}

stop() {
  if ! running; then
    echo "꺼져 있어요."
    rm -f "$PIDFILE"
    return
  fi
  pid=$(cat "$PIDFILE")
  pkill -TERM -P "$pid" 2>/dev/null || true
  kill -TERM "$pid" 2>/dev/null || true
  for _ in $(seq 1 20); do
    if ! kill -0 "$pid" 2>/dev/null; then
      break
    fi
    sleep 1
  done
  rm -f "$PIDFILE"
  echo "껐어요. (DB는 켜 둠. 완전히 끄려면: colima stop)"
}

status() {
  if running; then
    echo "실행 중 (pid $(cat "$PIDFILE")) $URL"
    curl -fs "$URL/actuator/health" || echo "응답 없음"
    echo
  else
    echo "꺼져 있어요."
  fi
}

case "${1:-}" in
  start) start ;;
  stop) stop ;;
  restart) stop; start ;;
  status) status ;;
  logs) tail -n 100 -f "$LOG" ;;
  backup) ensure_db; bash deploy/backup.sh ;;
  metrics) ensure_db; bash deploy/metrics.sh ;;
  *) echo "사용법: bash deploy/mac.sh start|stop|restart|status|logs|backup|metrics"; exit 1 ;;
esac
