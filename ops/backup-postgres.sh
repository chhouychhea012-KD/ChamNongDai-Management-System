#!/usr/bin/env bash
# Requires PostgreSQL client tools, GnuPG with the operator's public key and a private backup directory.
set -euo pipefail
umask 077
: "${PGDATABASE:?Set PGDATABASE to the database to back up}"
: "${BACKUP_DIR:?Set BACKUP_DIR to an existing private directory}"
: "${BACKUP_RECIPIENT:?Set BACKUP_RECIPIENT to the full verified GnuPG recipient fingerprint}"
[[ -d "$BACKUP_DIR" && -w "$BACKUP_DIR" ]] || { echo "Backup directory unavailable" >&2; exit 1; }
[[ "$BACKUP_RECIPIENT" =~ ^[[:xdigit:]]{40}$|^[[:xdigit:]]{64}$ ]] || { echo "Use a full key fingerprint" >&2; exit 1; }
stamp=$(date -u '+%Y%m%dT%H%M%SZ')
work=$(mktemp -d "$BACKUP_DIR/.capture.XXXXXXXX")
status_tmp=""
cleanup() {
    rm -f -- "$work/archive.pgp"
    rmdir -- "$work"
    if [[ -n "$status_tmp" ]]; then rm -f -- "$status_tmp"; fi
}
trap cleanup EXIT
pg_dump --no-password --format=custom | gpg --batch --no-tty --encrypt --recipient "$BACKUP_RECIPIENT" --output "$work/archive.pgp"
[[ -s "$work/archive.pgp" ]]
target="$BACKUP_DIR/ceremony-$stamp-${work##*.}.dump.pgp"
mv -- "$work/archive.pgp" "$target"
sha256sum "$target" > "$target.sha256"
if [[ -n "${APP_BACKUP_STATUS_PATH:-}" ]]; then
    status_tmp=$(mktemp "${APP_BACKUP_STATUS_PATH}.XXXXXXXX")
    read -r digest _ < "$target.sha256"
    printf 'completed_at=%s\nsha256=%s\n' "$(date -u '+%Y-%m-%dT%H:%M:%SZ')" "$digest" > "$status_tmp"
    chmod 0640 "$status_tmp"
    mv -T -- "$status_tmp" "$APP_BACKUP_STATUS_PATH"
    status_tmp=""
fi
echo "Encrypted PostgreSQL backup completed at $target"
