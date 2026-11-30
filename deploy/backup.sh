#!/usr/bin/env bash
# Copies everything that cannot be made again into one dated folder (docs/MAC-RUN.md):
#   db.sql.gz    the database (pg_dump)
#   data/        uploaded clothes, generated photos, rendered posts (unchanged files are hard links to the last backup)
#   repo.bundle  the git history (this repository has no remote)
#   work.patch   changes not committed yet, and work-files.tar.gz the new files git does not track yet: the code on
#                disk can be ahead of the last commit (a migration the database already ran, for one)
#   env          .env
# The database holds the Instagram token and .env every other secret. With BACKUP_PASSPHRASE set in .env both are
# written encrypted (db.sql.gz.enc, env.enc; openssl, AES-256, PBKDF2). Keep the passphrase somewhere other than this
# Mac, or the backup cannot be opened when the Mac is lost. Without it a synced BACKUP_DIR puts the secrets in the
# cloud as plain text, so the script warns then.
# Default place: ~/ai-fashion-studio-backups, the last 7 are kept. That is the same disk as the app: it protects
# against a broken database or a deleted folder, not against a lost Mac. Put BACKUP_DIR=/Volumes/... (an external
# disk or a synced folder) in .env to cover that too.
#   bash deploy/backup.sh            make a backup now
#   bash deploy/backup.sh if-due     only when the last one is older than 20 hours (deploy/mac.sh start uses this)
set -euo pipefail
cd "$(dirname "$0")/.."
DATA="$HOME/ai-fashion-studio-data"
KEEP=7
env_value() {
  [ -f .env ] || return 0
  local value
  value=$(grep -E "^$1=" .env | tail -1 | cut -d= -f2- || true)
  value="${value%\"}"; value="${value#\"}"; value="${value%\'}"; value="${value#\'}"
  printf '%s' "$value"
}
DEST="${BACKUP_DIR:-$(env_value BACKUP_DIR)}"
DEST="${DEST:-$HOME/ai-fashion-studio-backups}"
# "~/..." in .env is not expanded by anything; it used to make a folder named "~" inside the repository
case "$DEST" in "~"|"~/"*) DEST="$HOME${DEST#\~}" ;; esac
PASSPHRASE="${BACKUP_PASSPHRASE:-$(env_value BACKUP_PASSPHRASE)}"
seal() { # file -> file.enc when a passphrase is set
  if [ -n "$PASSPHRASE" ]; then
    openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt -pass env:PASSPHRASE -in "$1" -out "$1.enc"
    rm -f "$1"
  fi
}
export PASSPHRASE

if [ "${1:-}" = "if-due" ] && [ -n "$(find "$DEST" -maxdepth 1 -type d -name '20*' -mmin -1200 2>/dev/null | head -1)" ]; then
  exit 0
fi

mkdir -p "$DEST"
chmod 700 "$DEST"
stamp=$(date +%Y%m%d-%H%M%S)
tmp="$DEST/.partial-$stamp"
rm -rf "$DEST"/.partial-*
mkdir -p "$tmp/data"

docker compose exec -T postgres pg_dump -U aifashion --clean --if-exists aifashion | gzip > "$tmp/db.sql.gz"
gzip -t "$tmp/db.sql.gz"
if [ "$(gzip -dc "$tmp/db.sql.gz" | grep -c '^CREATE TABLE')" -lt 5 ]; then
  echo "!! DB 덤프가 비어 있어요. 백업을 멈춰요."
  rm -rf "$tmp"
  exit 1
fi

last=$(find "$DEST" -maxdepth 1 -type d -name '20*' | sort | tail -1)
for dir in garments lookbooks explainers exports; do
  [ -d "$DATA/$dir" ] || continue
  if [ -n "$last" ] && [ -d "$last/data/$dir" ]; then
    rsync -a --link-dest="$last/data/$dir" "$DATA/$dir/" "$tmp/data/$dir/"
  else
    rsync -a "$DATA/$dir/" "$tmp/data/$dir/"
  fi
done

if ! out=$(git bundle create "$tmp/repo.bundle" --all 2>&1); then
  echo "!! 저장소를 묶지 못했어요. 백업을 멈춰요: $out"
  rm -rf "$tmp"
  exit 1
fi
git diff HEAD --binary > "$tmp/work.patch"
[ -s "$tmp/work.patch" ] || rm -f "$tmp/work.patch"
untracked=$(git ls-files --others --exclude-standard)
if [ -n "$untracked" ]; then
  git ls-files --others --exclude-standard -z | tar -czf "$tmp/work-files.tar.gz" --null -T -
fi
if [ -f .env ]; then
  cp .env "$tmp/env"
  chmod 600 "$tmp/env"
  seal "$tmp/env"
fi
seal "$tmp/db.sql.gz"
if [ -z "$PASSPHRASE" ]; then
  case "$DEST" in
    *CloudStorage*|*"Mobile Documents"*|*Dropbox*|*"Google Drive"*|*OneDrive*)
      echo "!! 동기화 폴더에 비밀 정보(.env, 인스타그램 토큰)가 암호화 없이 올라가요. .env에 BACKUP_PASSPHRASE를 넣으면 암호화해요." ;;
  esac
fi

mv "$tmp" "$DEST/$stamp"
find "$DEST" -maxdepth 1 -type d -name '20*' | sort | awk -v keep="$KEEP" '{ a[NR] = $0 } END { for (i = 1; i <= NR - keep; i++) print a[i] }' |
  while read -r old; do rm -rf "$old"; done
echo "백업했어요: $DEST/$stamp ($(du -sh "$DEST/$stamp" | cut -f1))"
