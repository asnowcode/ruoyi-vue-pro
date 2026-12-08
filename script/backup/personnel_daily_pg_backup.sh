#!/usr/bin/env bash
# Install in cron (load the required environment before invoking this script):
# CRON_TZ=Africa/Niamey
# 50 23 * * * /absolute/path/personnel_daily_pg_backup.sh
# Authenticate using ~/.pgpass (chmod 600); never put a password in this script.
# Restore drill on a separate empty database:
# pg_restore --exit-on-error --no-owner -d personnel_restore_drill /backup/daily/personnel-YYYY-MM-DD.dump
set -euo pipefail
umask 077
export TZ=Africa/Niamey

: "${PGHOST:?required}"
: "${PGPORT:?required}"
: "${PGDATABASE:?required}"
: "${PGUSER:?required}"
: "${BACKUP_DIR:?required}"
: "${NAS_MOUNT_DIR:?required}"
export PGHOST PGPORT PGDATABASE PGUSER

# Refuse a missing NAS mount instead of silently filling the host filesystem.
mountpoint -q -- "$NAS_MOUNT_DIR"
mkdir -p -- "$BACKUP_DIR/daily" "$BACKUP_DIR/monthly" "$NAS_MOUNT_DIR/daily" "$NAS_MOUNT_DIR/monthly"
backup_date=$(date +%F)
backup_name="personnel-$backup_date.dump"
tmp_file=$(mktemp "$BACKUP_DIR/daily/.personnel.XXXXXX")
nas_tmp=''
trap 'rm -f -- "$tmp_file"; if [[ -n "$nas_tmp" ]]; then rm -f -- "$nas_tmp"; fi' EXIT

pg_dump --no-password -Fc --file="$tmp_file"
test -s "$tmp_file"
nas_tmp=$(mktemp "$NAS_MOUNT_DIR/daily/.personnel.XXXXXX")
cp -- "$tmp_file" "$nas_tmp"
cmp -- "$tmp_file" "$nas_tmp"
mv -- "$nas_tmp" "$NAS_MOUNT_DIR/daily/$backup_name"
mv -- "$tmp_file" "$BACKUP_DIR/daily/$backup_name"

for destination in "$BACKUP_DIR" "$NAS_MOUNT_DIR"; do
    if [[ "$backup_date" == *-01 ]]; then
        cp -- "$destination/daily/$backup_name" "$destination/monthly/.personnel.tmp"
        mv -- "$destination/monthly/.personnel.tmp" "$destination/monthly/personnel-${backup_date%-*}.dump"
    fi
    find "$destination/daily" -maxdepth 1 -type f -name 'personnel-????-??-??.dump' -mtime +29 -delete
    # ISO month names sort chronologically; retain the latest twelve snapshots.
    count=0
    while IFS= read -r snapshot; do
        count=$((count + 1))
        if (( count > 12 )); then
            rm -- "$snapshot"
        fi
    done < <(find "$destination/monthly" -maxdepth 1 -type f -name 'personnel-????-??.dump' | LC_ALL=C sort -r)
done
printf 'Backup complete: %s and %s\n' "$BACKUP_DIR/daily/$backup_name" "$NAS_MOUNT_DIR/daily/$backup_name"
