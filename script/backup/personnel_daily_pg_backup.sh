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

# Monthly snapshot on the 1st plus 30-day rolling dailies and the last twelve monthlies.
rotate() {
    local destination=$1
    if [[ "$backup_date" == *-01 ]]; then
        cp -- "$destination/daily/$backup_name" "$destination/monthly/.personnel.tmp"
        mv -- "$destination/monthly/.personnel.tmp" "$destination/monthly/personnel-${backup_date%-*}.dump"
    fi
    find "$destination/daily" -maxdepth 1 -type f -name 'personnel-????-??-??.dump' -mtime +29 -delete
    # ISO month names sort chronologically; retain the latest twelve snapshots.
    local count=0 snapshot
    while IFS= read -r snapshot; do
        count=$((count + 1))
        if (( count > 12 )); then
            rm -- "$snapshot"
        fi
    done < <(find "$destination/monthly" -maxdepth 1 -type f -name 'personnel-????-??.dump' | LC_ALL=C sort -r)
}

mkdir -p -- "$BACKUP_DIR/daily" "$BACKUP_DIR/monthly"
backup_date=$(date +%F)
backup_name="personnel-$backup_date.dump"
tmp_file=$(mktemp "$BACKUP_DIR/daily/.personnel.XXXXXX")
nas_tmp=''
trap 'rm -f -- "$tmp_file"; if [[ -n "$nas_tmp" ]]; then rm -f -- "$nas_tmp"; fi' EXIT

# Stage 1: dump locally first, so a NAS outage never costs the local backup (RPO).
pg_dump --no-password -Fc --file="$tmp_file"
test -s "$tmp_file"
mv -- "$tmp_file" "$BACKUP_DIR/daily/$backup_name"
rotate "$BACKUP_DIR"
printf 'Local backup complete: %s\n' "$BACKUP_DIR/daily/$backup_name"

# Stage 2: copy to the NAS. A missing mount fails loudly (cron alert) only after
# the local dump is already safe, and never mkdir's into an unmounted path.
if ! mountpoint -q -- "$NAS_MOUNT_DIR"; then
    printf 'ERROR: NAS mount %s is missing; local backup kept at %s\n' \
        "$NAS_MOUNT_DIR" "$BACKUP_DIR/daily/$backup_name" >&2
    exit 1
fi
mkdir -p -- "$NAS_MOUNT_DIR/daily" "$NAS_MOUNT_DIR/monthly"
nas_tmp=$(mktemp "$NAS_MOUNT_DIR/daily/.personnel.XXXXXX")
cp -- "$BACKUP_DIR/daily/$backup_name" "$nas_tmp"
cmp -- "$BACKUP_DIR/daily/$backup_name" "$nas_tmp"
mv -- "$nas_tmp" "$NAS_MOUNT_DIR/daily/$backup_name"
rotate "$NAS_MOUNT_DIR"
printf 'Backup complete: %s and %s\n' "$BACKUP_DIR/daily/$backup_name" "$NAS_MOUNT_DIR/daily/$backup_name"
