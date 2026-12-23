#!/bin/bash
# Ubuntu 서버에서 처음 한 번: ./setup.sh <도메인>
set -euo pipefail
cd "$(dirname "$0")"
domain=${1:?사용법: ./setup.sh mohaji.duckdns.org}

if ! command -v docker >/dev/null; then
  curl -fsSL https://get.docker.com | sudo sh
fi

# Oracle 의 Ubuntu 이미지는 22번 말고는 서버 안에서도 막혀 있다
for port in 80 443; do
  sudo iptables -C INPUT -p tcp --dport $port -j ACCEPT 2>/dev/null || sudo iptables -I INPUT -p tcp --dport $port -j ACCEPT
done
if command -v netfilter-persistent >/dev/null; then sudo netfilter-persistent save; fi

if [ ! -f .env ]; then
  umask 077
  sed -e "s/^DOMAIN=.*/DOMAIN=$domain/" \
      -e "s/^DB_PASSWORD=.*/DB_PASSWORD=$(openssl rand -hex 24)/" \
      -e "s/^DB_ROOT_PASSWORD=.*/DB_ROOT_PASSWORD=$(openssl rand -hex 24)/" \
      -e "s/^ADMIN_INITIAL_PASSWORD=.*/ADMIN_INITIAL_PASSWORD=$(openssl rand -hex 12)/" .env.example > .env
fi

sudo docker compose up -d --build
(sudo crontab -l 2>/dev/null | grep -v "$PWD/backup.sh" || true; echo "20 5 * * * $PWD/backup.sh >> /var/log/mohaji-backup.log 2>&1") | sudo crontab -
echo "https://$domain 에서 확인하세요. 관리자 첫 비밀번호는 deploy/.env 에 있습니다."
