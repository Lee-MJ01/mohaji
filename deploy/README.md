# 서버 배포

서버 한 대에 Caddy(HTTPS) → Spring Boot(Vue 포함) → MySQL 8.4를 Docker Compose로 올린다.
밖으로 여는 포트는 80, 443뿐이다. MySQL과 Spring Boot는 서버 안에서만 접속된다.

## 1. 서버 만들기 (Oracle Cloud 무료)

1. 가입할 때 가까운 홈 지역을 고른다. 2026-12-23 가입 화면에는 한국 지역이 없어 Japan Central (Osaka)를 골랐다. 홈 지역은 나중에 바꾸기 어렵고, 가입에 카드가 필요하다(없으면 6장).
2. Compute → Instances → Create instance
   - Image: Canonical Ubuntu 24.04
   - Shape: Ampere `VM.Standard.A1.Flex`, 2 OCPU, 12GB (무료 한도 전부)
   - 공인 IPv4 주소 할당, SSH 키 내려받기
3. 서버가 속한 서브넷의 Security List에 Ingress 규칙을 추가한다: `0.0.0.0/0`, TCP, 포트 `80`과 `443`.

"Out of host capacity"가 나오면 그 지역에 무료 서버 자리가 없는 것이다. 시간을 두고 다시 시도한다.

## 2. 주소 만들기

[DuckDNS](https://www.duckdns.org)에서 이름을 만들고 서버의 공인 IP를 넣는다. 예: `mohaji.duckdns.org`

## 3. 설치

서버에 SSH로 접속해 실행한다. 저장소를 받은 뒤 `deploy/`에서:

```bash
./setup.sh mohaji.duckdns.org
```

Docker 설치, 서버 방화벽 열기, 비밀번호 생성(`deploy/.env`), 빌드, 실행, 매일 05:20(서버 시간대 기준) 백업 등록까지 한다. HTTPS 인증서는 Caddy가 자동으로 받는다.

관리자 화면은 `/admin/login`, 아이디는 `admin`, 첫 비밀번호는 `deploy/.env`의 `ADMIN_INITIAL_PASSWORD`이다. README의 시연 계정 비밀번호는 운영 설정에서 모두 막힌다.

## 4. 운영

`deploy/`에서 실행한다.

| 할 일 | 명령 |
| --- | --- |
| 새 버전 반영 | `git pull && sudo docker compose up -d --build` |
| 상태·로그 | `sudo docker compose ps`, `sudo docker compose logs -f app` |
| 바로 백업 | `sudo ./backup.sh` (`backups/`에 7일치 보관) |
| DB 복원 | `gunzip -c backups/db-<시각>.sql.gz \| sudo docker compose exec -T db sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot ssafy_trip'` |
| 사진 복원 | `sudo docker compose exec -T app tar -C /data -xz < backups/files-<시각>.tar.gz` |

- 번호가 새로 붙은 SQL(`41_...`)은 자동으로 적용되지 않는다. 백업한 뒤 직접 넣는다. 처음 만들 때만 01~40을 자동으로 넣는다.
- `docker compose down -v`는 DB와 사진을 모두 지운다.
- 백업은 같은 서버에 있다. 서버가 사라질 때를 대비해 가끔 내려받는다.
- 서버를 다시 시작하면 로그인이 풀린다(세션이 메모리에 있다).

## 5. 외부 API 키

`.env`에 넣고 `sudo docker compose up -d`를 실행한다. 모두 비워도 동작한다.

- `GMS_API_KEY`: SSAFY 교육용이라 공개 서버에 넣지 않는다. 비우면 AI는 규칙 기반 답변을 한다.
- `AI_GUEST_SESSION_LIMIT`: 로그인하지 않은 방문자가 한 세션에서 하루에 쓸 AI 횟수(기본 10). `AI_DAILY_LIMIT`: 서버 전체의 하루 AI 호출 수(기본 500). 둘 다 서버를 다시 켜면 0부터 센다.
- `KAKAO_REST_KEY`: 길찾기 결과 저장이 약관에 맞는지 확인하기 전에는 비운다. 비우면 이동 시간은 추정값이다.
- `OPENWEATHER_KEY`, `DATA_GO_KR_KEY`: 날씨와 충전소·추가 사진.

## 6. 카드 없이 올리기 (Render + TiDB Cloud)

Oracle 가입에는 카드가 필요하다. 카드가 없으면 Spring Boot는 Render 무료, DB는 TiDB Cloud Starter 무료에 올린다.

| 한계 | 내용 |
| --- | --- |
| 대기 | 15분 동안 접속이 없으면 꺼진다. 다시 켜지는 데 1~3분 걸린다(CPU 0.1개 조건에서 앱 시작만 84초) |
| 사진 | 꺼지거나 새로 배포하면 올린 사진과 영수증이 사라진다. DB 내용은 남는다 |
| 전송량 | 월 5GB. 넘으면 다음 달까지 멈춘다 |
| 새벽 작업 | 꺼져 있는 동안에는 브리핑·뉴스·인기 지역 집계가 돌지 않는다 |

1. `./make-tidb-sql.sh` 로 `tidb.sql` 을 만든다(Docker 필요).
2. TiDB Cloud에서 Starter 인스턴스를 만들고(Tokyo) 비밀번호를 발급한 뒤, `deploy/`에서 아래 명령으로 DB를 채운다. 비밀번호는 실행하면 묻는다.

```powershell
docker run --rm -it -v "${PWD}/tidb.sql:/t.sql:ro" mysql:8.4 mysql -h <TiDB 호스트> -P 4000 -u "<사용자 이름>" -p --ssl-mode=VERIFY_IDENTITY --ssl-ca=/etc/pki/tls/certs/ca-bundle.crt --default-character-set=utf8mb4 -e "CREATE DATABASE ssafy_trip COLLATE utf8mb4_0900_ai_ci; USE ssafy_trip; \. /t.sql"
```

3. Render → New → Web Service → 저장소 선택
   - Language: Docker, Dockerfile Path: `deploy/Dockerfile`, Docker Build Context: `.`, Region: Singapore, Instance Type: Free
4. 환경변수

| 이름 | 값 |
| --- | --- |
| `SERVER_PORT` | `10000` |
| `TZ` | `Asia/Seoul` |
| `JAVA_TOOL_OPTIONS` | `-XX:+UseSerialGC -Xmx200m -Xss512k -XX:MaxMetaspaceSize=170m -XX:ReservedCodeCacheSize=48m -XX:TieredStopAtLevel=1` |
| `DB_URL` | `jdbc:mysql://<TiDB 호스트>:4000/ssafy_trip?sslMode=VERIFY_IDENTITY&connectionTimeZone=Asia/Seoul&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8` |
| `DB_USERNAME`, `DB_PASSWORD` | TiDB 화면의 값 (사용자 이름은 앞부분까지 전부) |
| `APP_ORIGIN` | `https://<서비스 이름>.onrender.com` |
| `ADMIN_INITIAL_PASSWORD` | 12자 이상 |
| `SERVER_TOMCAT_REMOTEIP_REMOTEIPHEADER` | `CF-Connecting-IP` |

`connectionTimeZone`과 `forceConnectionTimeZoneToSession`을 빼면 저장 시각이 9시간 어긋난다.
`SERVER_TOMCAT_REMOTEIP_REMOTEIPHEADER`를 빼면 서버가 방문자 대신 Cloudflare 중계 주소를 보게 되어 로그인 시도 제한이 제대로 걸리지 않는다. Render처럼 Cloudflare를 거치는 곳에서만 쓴다.
