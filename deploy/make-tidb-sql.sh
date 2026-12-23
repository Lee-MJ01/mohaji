#!/bin/bash
# TiDB Cloud 에 넣을 SQL 한 파일(tidb.sql)을 만든다. 임시 MySQL 에 01~40 을 채운 뒤 내보낸다.
set -euo pipefail
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1
root=$(cd .. && (pwd -W 2>/dev/null || pwd))
name=mohaji-make-tidb
trap 'docker rm -fv $name >/dev/null 2>&1 || true' EXIT

docker run -d --name $name -e TZ=Asia/Seoul -e MYSQL_DATABASE=ssafy_trip -e MYSQL_ROOT_PASSWORD=temp -e DATASET=sample \
  -v "$root/deploy/db-init:/docker-entrypoint-initdb.d:ro" \
  -v "$root/spring-project/src/main/resources/sql:/sql:ro" \
  mysql:8.4 --restrict-fk-on-non-standard-key=OFF >/dev/null
for _ in $(seq 60); do
  docker exec -e MYSQL_PWD=temp $name mysql -h127.0.0.1 -uroot -e 'SELECT 1 FROM ssafy_trip.deploy_loaded' >/dev/null 2>&1 && break
  sleep 2
done

# TiDB 는 외래 키의 참조 동작이 걸린 열을 CHECK 에 쓰지 못해 네 개를 뺀다. 그 값은 DB 가 아니라 서버 코드에서만 걸러진다
docker exec -e MYSQL_PWD=temp $name mysqldump -uroot --single-transaction --no-tablespaces --set-gtid-purged=OFF \
    --skip-add-locks --skip-comments ssafy_trip |
  perl -0pe 's/,\n  CONSTRAINT `(friendships_order_ck|friendships_requester_ck|ck_bookmarks_target|room_wishes_place_ck)` CHECK [^\n]*?(?=,?\n)//g' > tidb.sql
[ "$(grep -c 'CREATE TABLE' tidb.sql)" -ge 60 ]
echo "tidb.sql 완성"
