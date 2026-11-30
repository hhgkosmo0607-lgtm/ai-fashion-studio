#!/usr/bin/env bash
# Pull the latest code and restart. Data, the ChatGPT login and .env are kept.
set -euo pipefail
cd "$(dirname "$0")/.."
git pull --ff-only
docker compose -f compose.server.yaml up -d --build
docker image prune -f >/dev/null
echo "업데이트 완료"
