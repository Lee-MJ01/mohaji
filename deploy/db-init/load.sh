#!/bin/bash
# DB 볼륨이 비어 있을 때 한 번만 실행된다. 01~40 SQL 을 번호순으로 넣는다.
set -euo pipefail

skip=02_dump.sql
[ "${DATASET:-sample}" = full ] && skip=02_sample.sql

for f in /sql/[0-9][0-9]_*.sql; do
  name=$(basename "$f")
  # 00 은 로컬 개발용 계정(ssafy/ssafy)이라 운영에는 만들지 않는다
  if [ "$name" = 00_create_user.sql ] || [ "$name" = "$skip" ]; then continue; fi
  echo "[mohaji] $name"
  MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4 ssafy_trip < "$f"
done
MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot ssafy_trip -e 'CREATE TABLE deploy_loaded (loaded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP); INSERT INTO deploy_loaded VALUES ()'
