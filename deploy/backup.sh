#!/bin/bash
# DB 와 업로드 사진을 backups/ 에 저장하고 7일치만 남긴다
set -euo pipefail
cd "$(dirname "$0")"
umask 077
mkdir -p backups
stamp=$(date +%Y%m%d-%H%M%S)
docker compose exec -T db sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump -uroot --single-transaction --no-tablespaces ssafy_trip' | gzip > "backups/.db-$stamp.part"
docker compose exec -T app tar -C /data -cz . > "backups/.files-$stamp.part"
mv "backups/.db-$stamp.part" "backups/db-$stamp.sql.gz"
mv "backups/.files-$stamp.part" "backups/files-$stamp.tar.gz"
find backups -type f -mtime +7 -delete
echo "백업 완료 $stamp"
