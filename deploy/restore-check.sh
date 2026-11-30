#!/usr/bin/env bash
# Restore drill (docs/MAC-RUN.md): loads a backup's database into a throwaway database next to the real one, reports
# what came back, and drops it again. The app's own database is not touched.
#   bash deploy/restore-check.sh                 the newest backup
#   bash deploy/restore-check.sh <backup folder>
set -euo pipefail
cd "$(dirname "$0")/.."
env_value() {
  [ -f .env ] || return 0
  local value
  value=$(grep -E "^$1=" .env | tail -1 | cut -d= -f2- || true)
  value="${value%\"}"; value="${value#\"}"; value="${value%\'}"; value="${value#\'}"
  printf '%s' "$value"
}
DEST="${BACKUP_DIR:-$(env_value BACKUP_DIR)}"
DEST="${DEST:-$HOME/ai-fashion-studio-backups}"
case "$DEST" in "~"|"~/"*) DEST="$HOME${DEST#\~}" ;; esac
dir="${1:-$(find "$DEST" -maxdepth 1 -type d -name '20*' | sort | tail -1)}"
[ -d "$dir" ] || { echo "!! 백업 폴더가 없어요: $dir"; exit 1; }
export PASSPHRASE="${BACKUP_PASSPHRASE:-$(env_value BACKUP_PASSPHRASE)}"

dump() {
  if [ -f "$dir/db.sql.gz.enc" ]; then
    openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass env:PASSPHRASE -in "$dir/db.sql.gz.enc" | gzip -dc
  else
    gzip -dc "$dir/db.sql.gz"
  fi
}
psql() { docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -U aifashion "$@"; }
DRILL=aifashion_restore_check
psql postgres -c "DROP DATABASE IF EXISTS $DRILL" -c "CREATE DATABASE $DRILL OWNER aifashion"
trap 'psql postgres -c "DROP DATABASE IF EXISTS $DRILL" >/dev/null' EXIT
dump | psql "$DRILL" >/dev/null
tables=$(psql "$DRILL" -tA -c "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'")
version=$(psql "$DRILL" -tA -c "SELECT max(version::int) FROM flyway_schema_history WHERE success")
code=$(git bundle verify "$dir/repo.bundle" >/dev/null 2>&1 && echo "저장소 묶음 정상" || echo "!! 저장소 묶음이 깨졌어요")
echo "되살리기 연습: $dir"
echo "  DB 표 ${tables}개, 마이그레이션 V${version}까지 / $code"
[ -f "$dir/work.patch" ] && echo "  커밋 안 된 변경 있음 (work.patch)"
[ -f "$dir/work-files.tar.gz" ] && echo "  새 파일 $(tar -tzf "$dir/work-files.tar.gz" | wc -l | tr -d ' ')개 (work-files.tar.gz)"
echo "  사진 등 파일 $(find "$dir/data" -type f | wc -l | tr -d ' ')개"
