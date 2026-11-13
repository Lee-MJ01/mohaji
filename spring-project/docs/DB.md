# DB 구축

`src/main/resources/sql/` 의 스크립트를 MySQL Workbench 에서 순서대로 실행한다.

| 순서 | 파일 | 내용 |
|---|---|---|
| 0 (선택) | `00_create_user.sql` | root 로 실행, DB 계정 `ssafy` / `ssafy` 생성 (이미 있으면 생략) |
| 1 | `01_schema.sql` | 스키마 `ssafy_trip` + 제공 테이블 4개 (sidos, guguns, contenttypes, attractions) |
| 2 | `02_dump.sql` | 제공 데이터 (시도 17, 구군 234, 콘텐츠 유형 8, 관광지 50,915) |
| 3 | `03_enjoytrip.sql` | 콘텐츠 유형 39 이름 보정(음식점), 회원 테이블 `members`, 검색 인덱스, 테스트 계정 |

- 접속 정보 : `application.properties` → `jdbc:mysql://localhost:3306/ssafy_trip`, `ssafy` / `ssafy`
- 테스트 회원 : 아이디 `ssafy` / 비밀번호 `ssafy`

## ERD

```
sidos (sido_code) 1 ── N guguns (sido_code)
sidos (sido_code) 1 ── N attractions (area_code)
guguns (sido_code, gugun_code) 1 ── N attractions (area_code, si_gun_gu_code)
contenttypes      1 ── N attractions (content_type_id)
sidos (sido_code) 1 ── N members (sido_code)      ← 추가
```

## members

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| user_id | VARCHAR(20) | PK | 아이디 |
| user_name | VARCHAR(30) | NOT NULL | 이름 |
| user_pw | CHAR(64) | NOT NULL | 비밀번호 SHA-256 hex |
| email_id | VARCHAR(50) | NOT NULL, UNIQUE(email_id, email_domain) | 이메일 아이디 |
| email_domain | VARCHAR(50) | NOT NULL | 이메일 도메인 |
| sido_code | INT | FK → sidos.sido_code, ON DELETE SET NULL | 관심 지역 시도 |
| gugun_code | INT | NULL | 관심 지역 구군 (sido_code 와 함께 사용) |
| join_date | DATETIME | DEFAULT CURRENT_TIMESTAMP | 가입일 |

## 주의

- `guguns.gugun_code` 는 시도마다 1부터 반복된다 → 구군 조인은 항상 `(sido_code, gugun_code)` 두 컬럼으로 하고, 짝 없는 관광지가 빠지지 않게 `LEFT JOIN` 한다.
- 제공 스키마의 `attractions.si_gun_gu_code → guguns.gugun_code` FK 는 그대로 두었다.
