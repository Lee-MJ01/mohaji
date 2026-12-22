# 뭐하지 | 활용 데이터 셋 안내

> 서비스명: **뭐하지** (구 EnjoyTrip) — 공공 관광데이터 기반 여행 계획·AI 일정 초안·친구 여행방 서비스

본 문서는 **뭐하지** 서비스에 적재된 정적 데이터셋, 실시간 외부 API 수집 데이터, 시연·테스트용 합성·시드 데이터의 구성, 적재 순서, 캐시·저장 정책 및 출처 표기를 정리한다.

---

## 1. 데이터셋 목록

| 번호 | 데이터셋 이름 | 출처 / 제공기관 | 형식 | 파일 또는 수집 방식 | 규모 | 쓰는 기능 |
| :---: | :--- | :--- | :---: | :--- | :--- | :--- |
| 1 | 한국관광공사 국문 관광정보 (시도·구군·유형·관광지) | 한국관광공사 (공공데이터포털 `15101578`, 교육용으로 정리된 사본) | SQL (MySQL dump) | 정적 파일 적재 (`sql/02_dump.sql`, `sql/03_enjoytrip.sql` 보정) | 시도 17건, 구군 234건, 콘텐츠 유형 8건, 관광지 50,915건 (총 51,174행, 약 14.3MB) | 관광지 검색·상세·지도(F101~F103), 여행 계획(F104), AI 일정·추천(F116·F120·F133), 여행방 찜(F119), 장소 후기 |
| 2 | 한국관광공사 관광지 추가 사진 (`detailImage2`) | 한국관광공사 국문 관광정보 서비스 (공공데이터포털 `15101578`) | REST JSON | 실시간 API 호출 (`TourPhotoClient`) | 관광지당 최대 10장 | 관광지 사진 갤러리(F112) |
| 3 | 한국관광공사 관광지 소개정보 (`detailIntro2`) | 한국관광공사 국문 관광정보 서비스 (공공데이터포털 `15101578`) | REST JSON | 실시간 API 호출 + DB 캐시 (`TourIntroClient` → `attraction_hours`) | 조회된 관광지별 영업시간·휴무일·브레이크타임 1행 | 관광지 상세 및 일정 영업시간·휴무 안내(F132) |
| 4 | 한국환경공단 전기자동차 충전소 정보 (`getChargerInfo`) | 한국환경공단 (공공데이터포털 `15076352`) | REST JSON | 실시간 API 호출 (`EvChargerClient`) + 오프라인 폴백(`sample/ev-sample.json`) | 실시간: 시도(`zcode`)별 최대 9,999기 조회 후 반경 내 최대 50곳 묶음 / 샘플: 23개소 61기 | 전기차 충전소 지도·목록(F114), AI 도우미 충전소 조회(F116) |
| 5 | 국토교통부 TAGO 광역 교통편 (열차·고속·시외버스·항공) | 국토교통부 (공공데이터포털 `15098552`·`15098522`·`15098541`·`15098526`) | REST JSON | 실시간 API 호출 (`TagoClient`) | 역·터미널·공항 목록 및 일별 운행편 최대 300건/구간 | 도시 간 교통편·시간표 조회 및 계획 저장(F124) |
| 6 | 전국주차장정보표준데이터 · 부산 공영주차장 정보 | 공공데이터포털(`tn_pubr_prkplce_info_api`) · 부산광역시(`15004683`) | REST JSON | 백그라운드 페이지 적재 후 메모리 색인 (`PublicParkingClient`, `BusanParkingClient`) | 전국 표준데이터(최대 50페이지 × 1,000건) + 부산 공영주차장(약 615곳) | 계획 장소 주변 주차장 예상 요금 계산(F125) |
| 7 | OpenWeatherMap 5일 기상 예보 (`forecast`) | OpenWeatherMap | REST JSON | 실시간 API 호출 (`WeatherServiceImpl`) | 좌표별 3시간 단위 예보를 한국 날짜 기준 최대 5일로 요약 | 관광지·계획 5일 날씨(F111·F1313), AI 일정 날씨·이슈 판단(F116) |
| 8 | 카카오 로컬 (키워드·카테고리 검색, 역지오코딩) | 카카오 디벨로퍼스 (카카오 로컬 REST API) | REST JSON | 실시간 API 호출 (`KakaoLocalClient`, `KakaoRouteClient.keyword`) | 키워드·카테고리 1회 최대 15건 | 직접 고른 위치·숙소 검색·지도 찍기(F126), 역·터미널 좌표 보완(F124), 주변 주차장 PK6(F125), 찜 확장 |
| 9 | 카카오 길찾기 (자동차·대중교통·도보 경로) | 카카오모빌리티 · 카카오맵 REST API | REST JSON | 실시간 API 호출 + DB 캐시 (`KakaoRouteClient` → `route_cache`) | 구간별 소요시간·거리·요금·경로선(최대 200점), 대중교통 대안 최대 10개 | 동선·구간 이동시간·경로선 표시 및 이동 방법 고르기(F104·F123) |
| 10 | Google 뉴스 검색 RSS | Google 뉴스 (공개 RSS 피드) | XML (RSS) | 스케줄·배치·관리자 수동 수집 (`NewsCrawler` → `news`, `daily_briefing_articles`) | 20개 피드(공통 키워드 3 + 17개 시도) × 피드당 최대 20건, 90일 보관 | 관광 뉴스 목록(F106), AI 일정 이슈 근거(F116), 지역 여행 이슈 데일리 브리핑(F135) |
| 11 | OpenStreetMap 지도 타일 | OpenStreetMap contributors | PNG 타일 | 브라우저 직접 요청 (Leaflet `useLeafletMap.js`, 줌 1~19) | 전국 지도 타일 | 관광지·계획·핫플·충전소 배경 지도(F101·F104·F105·F114) |
| 12 | 시연·테스트용 합성·시드 데이터 (회원·커뮤니티·계획·핫플) | 팀 자체 작성 (시연용) | SQL, JPEG | 정적 파일 적재 (`03`·`04`·`05`·`06`·`35` SQL, `static/sample/hotplaces/*.jpg`) | 회원 10명(관리자 1·일반 9), 게시글 36건, 댓글 114건, 공지 9건, QnA 15건(답변 9), 계획 3건(장소 16), 핫플 6건(사진 6장) | 로그인·권한 검증(F107~F109), 커뮤니티·장소 후기·QnA(F110·F115), 예시 계획·핫플 화면(F104·F105) |

---

## 2. 정적 데이터 파일 설명

정적 데이터 파일은 `spring-project/src/main/resources/` 아래에 있다. 공개 저장소에는 `02_dump.sql` 전체 대신 일부만 담은 `02_sample.sql`을 둔다.

| 파일 (저장소 상대 경로) | 형식 | 크기 | 대상 테이블 / 구조 | 적재 건수(확인값) | 설명 |
| :--- | :---: | ---: | :--- | :--- | :--- |
| `sql/02_dump.sql` | SQL | 14,953,744 B (약 14.3MB) | `sidos`, `guguns`, `contenttypes`, `attractions` | `sidos` 17, `guguns` 234, `contenttypes` 8, `attractions` 50,915 (총 51,174행, `INSERT` 18문) | 한국관광공사 국문 관광정보 기반 MySQL 덤프. 전국 17개 시도·234개 구군·8개 유형과 50,915건의 관광지(명칭, `content_id`, 좌표, 주소, 대표 이미지 URL, 개요 등) 원본 데이터 |
| `sql/03_enjoytrip.sql` | SQL | 2,634 B | `contenttypes`(UPDATE), `members`(DDL+INSERT) | 유형명 보정 1건, 테스트 회원 `ssafy` 1건 | `02_dump.sql`에서 `content_type_id=39`가 `'관광지'`로 잘못 기입된 값을 `'음식점'`으로 보정하고, `members` 테이블·관광지 검색 복합 인덱스(`attractions_area_type_idx`)·기본 테스트 계정을 생성 |
| `sql/04_features.sql` | SQL | 6,310 B | `members`(ALTER+INSERT), 기능 테이블 8개(DDL) | 초기 관리자 계정 `admin` 1건 | `members.role` 컬럼과 초기 관리자 계정을 추가하고, 게시판·댓글·공지·여행 계획·핫플레이스·좋아요·뉴스 테이블을 생성 |
| `sql/05_sample_data.sql` | SQL | 12,542 B | `members`, `boards`, `comments`, `notices`, `plans`, `plan_items`, `hotplaces`, `hotplace_likes` | 회원 2, 글 6, 댓글 8, 공지 3, 계획 3(장소 16), 핫플 6, 좋아요 9 | 초기 화면 확인용 샘플 데이터. 계획 장소는 `attractions` 테이블의 실제 명소 번호를 서브쿼리로 연결하며, 핫플 이미지는 `static/sample/hotplaces/hp1.jpg`~`hp6.jpg`를 참조 |
| `sql/06_qna.sql` | SQL | 2,527 B | `qna_questions`, `qna_answers` | 질문 3건(답변 완료 1·대기 1·비밀 1), 관리자 답변 1건 | QnA 게시판(F115) 테이블 생성과 시연용 질문·답변 초기 데이터 |
| `sql/35_community_more.sql` | SQL | 37,085 B | `members`, `boards`, `board_places`, `comments`, `notices`, `qna_questions`, `qna_answers` | 회원 6, 글 30(장소 후기 18), 장소 태그 최대 22, 댓글 106, 공지 6, QnA 12(답변 8) | 시연·화면 확인용 커뮤니티 보강 샘플. 임시 테이블(`tmp_*`)과 `NOT EXISTS`/`INSERT IGNORE`를 사용해 여러 번 실행해도 중복 적재되지 않음 |
| `sample/ev-sample.json` | JSON | 22,636 B | `items.item[]` (한국환경공단 API 응답 호환 구조) | 충전소 23개소(`SAMPLE001`~`SAMPLE023`), 충전기 61기(`totalCount: 61`) | `DATA_GO_KR_KEY` 미설정·`ENJOYTRIP_MOCK=true`·초기 API 8초 초과·통신 실패 시 `EvChargerClient.loadSample()`이 로드하는 오프라인 샘플. 전국 17개 시도 주요 관광지 인근 좌표 포함 |
| `static/sample/hotplaces/hp1.jpg` ~ `hp6.jpg` | JPEG | 총 449,929 B (6개 파일) | 웹 정적 경로 `/sample/hotplaces/hp1.jpg`~`hp6.jpg` | 이미지 6장 | `05_sample_data.sql`의 샘플 핫플레이스 6건이 표시하는 정적 사진. 사용자 업로드 폴더(`uploads/`)와 분리 관리 |

- **참고 — 코드 내장 소규모 정적 기준표**
  - `TransitServiceImpl.AIRPORTS`: TAGO 국내 공항 15곳 좌표(2026-12-01 카카오 키워드 검색 결과 고정, 키 없이도 공항 위치 제공)
  - `TagoClient.TRAIN_CITY`: 우리 시도 코드(`sidos.sido_code`) → TAGO 열차 도시코드 16개 매핑(제주 제외)
  - `SidoZcode`: 시도 코드 → 한국환경공단 충전소 `zcode` 매핑
  - `TasteQuestions`: 여행 취향 밸런스 게임 질문 12문항(6개 축 × 2문항)

---

## 3. 실시간 외부 API 데이터 (저장 여부·캐시 테이블)

모든 외부 API 키는 서버 환경변수로만 읽으며 프론트엔드에 노출하지 않는다(카카오톡 공유 SDK용 공개 키 `KAKAO_JS_KEY` 제외). 키가 없거나 외부 장애가 발생해도 서버 기동과 주요 화면이 멈추지 않도록 폴백을 구현했다.

| 도메인 | 제공기관 / API | 클라이언트·호출 클래스 | 키 환경변수 | DB 영구 저장 / DB 캐시 테이블 | 메모리 캐시 (TTL) | 키 없음·장애 시 동작 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 관광공사 추가 사진 | 한국관광공사 `KorService2/detailImage2` | `TourPhotoClient` (`PhotoServiceImpl`) | `DATA_GO_KR_KEY` | 저장 안 함 | `TtlCache` 1일 (최대 1,000건, `contentId` 키) | 빈 목록 반환 (DB 대표 사진·주변 핫플 사진 유지) |
| 관광공사 영업시간·휴무 | 한국관광공사 `KorService2/detailIntro2` | `TourIntroClient` (`AttractionHoursServiceImpl`) | `DATA_GO_KR_KEY` | **DB 캐시: `attraction_hours`** (`OK` 30일, `EMPTY` 7일) | 없음 (DB 캐시 직접 조회) | 기존 캐시 반환 또는 경고 없이 빈 정보 반환 |
| 날씨 5일 예보 | OpenWeatherMap `2.5/forecast` | `WeatherServiceImpl` | `OPENWEATHER_KEY` | 저장 안 함 | `TtlCache` 30분 (최대 500건, 좌표 소수 2자리 키) | 안내 문구 반환 (`ENJOYTRIP_MOCK=true`이면 5일 예시 날씨) |
| 광역 교통편·시간표 | 국토교통부 TAGO (`TrainInfo`, `ExpBusInfo`, `SuburbsBusInfo`, `DmstcFlightNvgInfo`) | `TagoClient` (`TransitServiceImpl`) | `DATA_GO_KR_KEY` | 조회 결과는 미저장. 사용자가 선택한 편만 **`plan_transits`**에 스냅샷 저장 | 역·터미널 24시간, 시간표 10분(빈 결과 미캐시), 버스 노선 쌍 편수 12시간 | 수단·역 이름만 직접 입력·저장 가능하도록 안내 |
| 카카오 장소 검색·역지오코딩 | 카카오 로컬 `keyword.json`, `coord2address.json`, `coord2regioncode.json` | `KakaoLocalClient` (`PlaceServiceImpl`), `KakaoRouteClient.keyword` (`TransitServiceImpl`) | `KAKAO_REST_KEY` | 조회 결과는 미저장. 사용자가 계획·찜에 담은 장소만 **`plan_items`**, **`room_wishes`**, **`bookmarks`**에 저장 | 검색 10분, 역지오코딩 6시간, 역·터미널 좌표 24시간 | 검색 불가 안내 / 역 좌표 없이 교통편 저장 진행 |
| 카카오 길찾기 (차·대중교통·도보) | 카카오모빌리티 `v1/directions`, 카카오맵 `v2/routing/publictraffic`·`walk` | `KakaoRouteClient` (`RouteServiceImpl`, `DbRouteStore`) | `KAKAO_REST_KEY` | **DB 캐시: `route_cache`** (`cache_key` = `수단:출발위도,경도>도착위도,경도`, 성공한 실경로만 저장) + 사용자 선택 시 `plan_items.leg_choice`·`plan_transits.in/out_choice` | 구간 결과 24시간(최대 5,000건), 경로 후보 24시간(최대 2,000건) | 직선거리 기반 이동시간·경로선 추정값 반환 (`estimated=true`) |
| 주변 주차장·예상 요금 | 카카오 로컬 `category.json`(`PK6`) + 공공데이터 `tn_pubr_prkplce_info_api` + 부산 `BusanPblcPrkngInfoService` | `KakaoLocalClient`, `PublicParkingClient`, `BusanParkingClient` (`ParkingServiceImpl`, `ParkingFeeIndex`) | `KAKAO_REST_KEY`, `DATA_GO_KR_KEY` | 저장 안 함 | 카카오 주차장 목록 30분 / 공공 주차요금 0.01도 격자 메모리 색인 24시간(실패 시 10분 후 재시도) | 카카오 키 없으면 빈 목록 / 공공 키 없거나 미매칭이면 요금만 비워 표시 |
| 관광 뉴스·데일리 브리핑 | Google 뉴스 검색 RSS (`news.google.com/rss/search`) | `NewsCrawler` (`NewsServiceImpl`, `CollectNewsTasklet`) | 없음 | **DB 영구 저장: `news`** (`link_hash` SHA-256 중복 방지, 90일 후 매일 03:30 삭제) / 브리핑 스냅샷 **`daily_briefings`**, **`daily_briefing_articles`**, **`daily_briefing_regions`** (PDF는 외부 보고서 디렉터리) | 없음 (DB 조회) | 실패 피드만 건너뛰고 기존 DB 기사 조회 유지 (기동 시 0건이면 1회 수집, `ENJOYTRIP_NEWS_AUTO_CRAWL`로 제어) |
| 전기차 충전소 | 한국환경공단 `EvCharger/getChargerInfo` | `EvChargerClient` (`EvChargerServiceImpl`) | `DATA_GO_KR_KEY` | 저장 안 함 | 시도(`zcode`)별 메모리 스냅샷 5분(만료 시 기존 값 반환 + 백그라운드 갱신), 샘플 JSON 24시간 | 키 없음·모의 모드·첫 요청 8초 초과·실패 시 `sample/ev-sample.json` 반환 및 안내 문구 표시 |

- **참고 — 일출·일몰(F113)** : 외부 API를 호출하지 않고 `SunTimeCalculator`가 위도·경도·날짜로 NOAA 근사식을 계산해 반환한다.

---

## 4. 합성·시드 데이터

서비스 최초 기동과 시연·기능 검증을 위해 팀이 직접 작성해 스크립트와 리소스에 포함한 합성·시드 데이터는 다음과 같다. **보안 규칙에 따라 모든 계정의 비밀번호 값은 문서에 기재하지 않는다**(스크립트에는 `SHA2(..., 256)` 해시로 저장되며, 실행 환경에서 확인·변경).

### 4.1 테스트·시연용 계정 (`members`)

| 구분 | 생성 스크립트 | 계정 ID | 표시 이름 | 역할(`role`) | 관심 시도 코드 | 비고 |
| :--- | :--- | :--- | :--- | :---: | :---: | :--- |
| 기본 테스트 회원 | `03_enjoytrip.sql` | `ssafy` | 김싸피 | `USER` | 1 (서울) | 기본 로그인·계획·커뮤니티 확인용 |
| 초기 관리자 | `04_features.sql` | `admin` | 관리자 | `ADMIN` | NULL | 관리자 전용 화면(`/admin/login`) 로그인, 공지·QnA 답변·관리 기능 검증용 |
| 초기 샘플 회원 | `05_sample_data.sql` | `traveler1`, `seaview` | 여행자1, 바다좋아 | `USER` | 39 (제주), 6 (부산) | 타인 작성 글·공개 계획·비밀 QnA 접근 제어 확인용 |
| 커뮤니티 보강 회원 | `35_community_more.sql` | `jejudol`, `coffeebay`, `hanok_jj`, `yeosu91`, `seoulwalk`, `gyeongju_k` | 제주돌담, 커피베이, 한옥산책, 여수밤바다, 서울걷기, 경주천년 | `USER` | 39, 32, 37, 38, 1, 35 | 장소 후기·댓글·QnA 다중 작성자 시연용 |

### 4.2 예시 여행 계획·커뮤니티·시연용 모의 데이터

- **예시 여행 계획 (`05_sample_data.sql`)** : 총 3건 (`plans` 3행, `plan_items` 16행). 실제 `attractions` 명소 번호를 서브쿼리로 연결한다.
  - `서울 3일 여행` (`ssafy`, 공개, 7개소: 경복궁·북촌한옥마을·인사동·광장시장·남산서울타워·창덕궁과 후원·인사동 고미술거리)
  - `제주 동쪽 한 바퀴` (`ssafy`, 비공개, 5개소: 성산일출봉·우도 산호해변·만장굴·세화해변 등)
  - `부산 바다 1박 2일` (`traveler1`, 공개, 4개소: 해운대해수욕장·광안리해수욕장·흰여울문화마을 등)
- **샘플 핫플레이스 (`05_sample_data.sql`)** : `hotplaces` 6건(서울 2, 부산 2, 제주 1, 강원 1), `hotplace_likes` 9건. 이미지는 `static/sample/hotplaces/hp1.jpg`~`hp6.jpg`를 사용한다.
- **초기 + 보강 커뮤니티 데이터 (`05_sample_data.sql`, `06_qna.sql`, `35_community_more.sql`)**
  - 자유게시판: 총 36건(초기 6 + 보강 30). 보강 30건 중 18건은 `34_board_places.sql`의 별점(`boards.rating`)과 `board_places` 관광지 태그(최대 22건)를 포함한 장소 후기다.
  - 댓글: 총 114건(초기 8 + 보강 106).
  - 공지사항: 총 9건(초기 3 — 상단 고정 1 포함 + 보강 6). `30_notice_guest_plan.sql`과 `31_rebrand_mohaji.sql`로 문구 보정.
  - QnA: 총 15건(초기 3 + 보강 12, 이 중 비밀 질문 3건), 관리자 답변 9건(초기 1 + 보강 8).
- **오프라인·모의 데이터**
  - `sample/ev-sample.json` : 충전소 23개소 61기 샘플(전 구간 키 없이 충전소 지도 동작 검증용).
  - `WeatherServiceImpl.mockWeather()` : `OPENWEATHER_KEY`가 없고 `ENJOYTRIP_MOCK=true`일 때만 오늘 기준 5일 예시 날씨를 반환(화면에는 "예시 날씨" 표시).
  - 배치 브리핑 샘플 PDF(`spring-project/docs/batch/samples/briefing-sample.pdf`) : 예시 기사 2건으로 렌더러 재현성을 검증한 출력물.

---

## 5. 데이터 적재 순서 (`00`~`38` 스크립트 및 `DB/Schema.sql`과의 관계)

### 5.1 `DB/Schema.sql`과 `DB/scripts/00~38.sql`의 관계

- **`02_구현결과물/DB/Schema.sql`** : `01_schema.sql` ~ `38_plan_cost_extras.sql`을 모두 순서대로 적용한 결과에서 추출한 **최종 전체 스키마(DDL 전용)** 스냅샷이다. 업무 테이블 50개와 Spring Batch 표준 메타 테이블 9개(총 59개 테이블)의 최종 컬럼·제약·인덱스를 한 번에 확인할 수 있다.
- **`02_구현결과물/DB/scripts/00~38.sql`** (원본: `spring-project/src/main/resources/sql/`) : 스키마 생성, 공공데이터 적재, 기능별 증분 마이그레이션, 시드·샘플 데이터, 보정 쿼리를 개발 이력 순으로 담은 실행 스크립트 39개다.
- **권장 적재 방식** : 신규 MySQL 8.x 인스턴스에 서비스 DB를 구축할 때는 **`00`~`38` 스크립트를 번호 순서대로 실행**하는 것이 표준 절차다. (`DB/Schema.sql`을 먼저 실행해 빈 테이블을 만든 경우에는, DDL과 DML이 함께 들어 있는 `03`·`04`·`06`·`36` 등을 그대로 실행하면 테이블·컬럼 중복 오류가 발생하므로 `02_dump.sql`과 필요한 `INSERT`/`UPDATE` 구문만 선별 적용해야 한다.)

### 5.2 스크립트 실행 순서 (`00` ~ `38`)

한글 깨짐을 막기 위해 모든 스크립트는 `--default-character-set=utf8mb4` 옵션으로 실행한다.

| 번호 | 파일명 | 구분 | 재실행 안전 | 주요 내용 |
| :---: | :--- | :---: | :---: | :--- |
| 00 | `00_create_user.sql` | 계정(선택) | O | root 계정으로 실행. DB 사용자 `ssafy` 생성 및 `ssafy_trip` 권한 부여 |
| 01 | `01_schema.sql` | DDL | 1회 권장 | `ssafy_trip` 스키마 및 제공 테이블 4개(`sidos`, `guguns`, `contenttypes`, `attractions`) 생성 |
| 02 | `02_dump.sql` | **공공 데이터** | 1회 | 한국관광공사 기반 51,174행 적재 (`sidos` 17, `guguns` 234, `contenttypes` 8, `attractions` 50,915) |
| 03 | `03_enjoytrip.sql` | DDL + 보정 + 시드 | 1회 | `contenttypes` 39번 이름 보정(`음식점`), `members` 생성, 검색 인덱스, 테스트 회원 `ssafy` |
| 04 | `04_features.sql` | DDL + 시드 | 1회 | `members.role` 추가, 관리자 `admin` 생성, `boards`·`comments`·`notices`·`plans`·`plan_items`·`hotplaces`·`hotplace_likes`·`news` |
| 05 | `05_sample_data.sql` | **시드 데이터** | 1회 | 샘플 회원 2, 글 6, 댓글 8, 공지 3, 예시 계획 3(장소 16), 핫플 6, 좋아요 9 |
| 06 | `06_qna.sql` | DDL + 시드 | 1회 | `qna_questions`, `qna_answers` 생성 + 샘플 질문 3건·답변 1건 |
| 07 | `07_view_count.sql` | DDL | 1회 | 2단계 조회수 `view_logs` 생성 + `hit`·`engaged_hit` 컬럼 추가 |
| 08 | `08_admin.sql` | DDL | O | 관리자 감사 로그 `admin_logs` 생성 |
| 09 | `09_ai_chat.sql` | DDL | O | AI 대화·메시지·일정 초안(`ai_conversations`, `ai_messages`, `ai_itinerary_drafts`) 생성 |
| 10 | `10_plan_regions.sql` | DDL | 1회 | 여행 계획 지역 블록 `plan_regions` 및 `plans`·`plan_items` 이동 수단·고정 컬럼 추가 |
| 11 | `11_plan_transits.sql` | DDL | 1회 | 지역 블록 간 교통편 `plan_transits` 및 출발 시각·체류 시간 컬럼 추가 |
| 12 | `12_leg_choice.sql` | DDL | 1회 | 구간별 선택 경로 JSON 컬럼(`leg_choice`, `in_choice`, `out_choice`) 추가 |
| 13 | `13_trip_room.sql` | DDL | O | 여행방 7개 테이블(`trip_rooms`, `trip_room_members`, `room_messages`, `room_available_dates`, `room_wishes`, `room_wish_likes`, `room_tasks`) 생성 |
| 14 | `14_plan_uid.sql` | DDL + 보정 | 1회 | `plan_regions`·`plan_items`에 안정 ID `uid`(UUID) 추가 및 기존 행 `UUID()` 채움 |
| 15 | `15_room_proposals.sql` | DDL | 1회 | 여행방 계획안·편집 op·투표·가져가기(`room_proposals`, `room_proposal_ops`, `room_votes`, `room_takeaways`) 생성 |
| 16 | `16_day_plan.sql` | DDL | 1회 | Day별 출발 시각 `plans.day_starts` 추가 |
| 17 | `17_custom_places.sql` | DDL | 1회 | 직접 고른 위치용 `plan_items` 위치 컬럼 추가(`attraction_no` NULL 허용) |
| 18 | `18_plan_endpoints.sql` | DDL | 1회 | 출발지·귀가지 컬럼 및 귀가 교통편(`to_region_id` NULL 허용) 반영 |
| 19 | `19_friends.sql` | DDL | O | 친구 관계 `friendships` 생성 |
| 20 | `20_taste.sql` | DDL | O | 여행 취향 `user_tastes` 생성 |
| 21 | `21_return_leg.sql` | DDL | 1회 | 귀가 구간 이동 수단·경로 컬럼(`return_leg_mode`, `return_leg_choice`) 추가 |
| 22 | `22_plan_likes_popular.sql` | DDL + 백필 | O | `plan_likes`, `region_interest_logs` 생성, `plans` 추천 컬럼 추가, 기존 계획·초안 관심 기록 백필 |
| 23 | `23_room_manager.sql` | DDL | O | 공동 방장(`MANAGER`) 역할 확장 및 `room_permission_requests` 생성 |
| 24 | `24_route_cache.sql` | DDL | O | 카카오 길찾기 경로 DB 캐시 `route_cache` 생성 |
| 25 | `25_plan_checklist.sql` | DDL | O | 개인 계획 준비물 `plan_checklists` 생성 |
| 26 | `26_room_expenses.sql` | DDL | O | 여행방 지출·정산(`room_expenses`, `room_expense_shares`) 생성 |
| 27 | `27_wishes_and_bookmarks.sql` | DDL | O | `room_wishes` 카카오 장소 확장 + 개인 찜(`bookmark_folders`, `bookmarks`) 생성 |
| 28 | `28_notifications.sql` | DDL | O | 인앱 알림 `notifications` 생성 |
| 29 | `29_attraction_hours.sql` | DDL | O | 관광지 영업시간·휴무일 DB 캐시 `attraction_hours` 생성 |
| 30 | `30_notice_guest_plan.sql` | 보정 | O | 공지 1번("서비스 이용 안내") 비로그인 여행 계획 문구 조건부 UPDATE |
| 31 | `31_rebrand_mohaji.sql` | 보정 | O | 공지 제목·본문의 `EnjoyTrip` → `뭐하지` 리브랜딩 조건부 UPDATE |
| 32 | `32_expense_receipt.sql` | DDL | O | 지출 영수증 경로 `room_expenses.receipt_path` 추가 |
| 33 | `33_attraction_geo_idx.sql` | DDL | O | 관광지 지도 범위 조회용 `attractions(latitude, longitude)` 인덱스 추가 |
| 34 | `34_board_places.sql` | DDL | O | 장소 후기 별점 `boards.rating` 추가 및 `board_places` 생성 |
| 35 | `35_community_more.sql` | **시드 데이터** | O | 커뮤니티 보강 샘플(회원 6, 글 30, 장소 태그 최대 22, 댓글 106, 공지 6, QnA 12, 답변 8) |
| 36 | `36_batch_briefing.sql` | DDL + 초기 행 | O | Spring Batch 메타 테이블 9개(시퀀스 3개 초기 행 포함) + 브리핑 업무 테이블 3개(`daily_briefings`, `daily_briefing_articles`, `daily_briefing_regions`) |
| 37 | `37_sample_more.sql` | **시드 데이터** | 1회 권장 | 공개 여행 계획, 커뮤니티·찜·취향·인기 지역, 여행방 시연 데이터 |
| 38 | `38_plan_cost_extras.sql` | DDL | 1회 | 계획 경비용 시내 교통비·주차비 컬럼(`plans.move_fare`, `move_fare_public`, `parking_cost`) 추가 |

### 5.3 적재 시 주의 사항

- **MySQL 8.4 외래 키 설정** : `13_trip_room.sql` 실행 시 비표준 키 참조 오류가 발생하면 `--init-command="SET SESSION restrict_fk_on_non_standard_key=OFF"` 옵션을 함께 지정한다.
- **초기화 재구축** : `01`~`07`, `10`~`12`, `14`~`18`, `21`, `38`은 1회성 `ALTER TABLE`·`INSERT`가 포함되어 있으므로 처음부터 다시 적재하려면 `DROP DATABASE ssafy_trip;` 후 `01_schema.sql`부터 순서대로 실행한다.
- **적재 확인 쿼리** : `SELECT COUNT(*) FROM ssafy_trip.attractions;` 결과가 `50915`이면 기본 공공 관광지 데이터 적재가 완료된 것이다.

---

## 6. 라이선스 및 출처 표기

프로젝트 문서와 소스 코드에서 확인되는 데이터 출처·이용 원칙·동봉 리소스 라이선스는 다음과 같다.

| 대상 | 출처 / 제공기관 | 프로젝트 내 출처 표기 및 이용 원칙 |
| :--- | :--- | :--- |
| 공공데이터포털 Open API (국문 관광정보 `15101578`, 전기차 충전소 `15076352`, 국토교통부 TAGO `15098552`·`15098522`·`15098541`·`15098526`, 전국주차장정보표준데이터, 부산 공영주차장 `15004683`) | 한국관광공사 · 한국환경공단 · 국토교통부 · 행정안전부/지자체 · 부산광역시 (공공데이터포털 `data.go.kr`) | - 화면 푸터(`AppFooter.vue`)에 공공데이터포털 한국관광공사 국문 관광정보(`data.go.kr/data/15101578/openapi.do`) 출처 링크 표기<br>- 주차장 위젯(`StopParking.vue`)에 "예상 요금 출처: 공공데이터 전국주차장정보표준데이터 · 부산 공영주차장 (실제와 다를 수 있어요)" 표기<br>- 각 API는 공공데이터포털 활용신청을 통해 발급받은 서버 인증키(`DATA_GO_KR_KEY`)로 호출하며, 공공데이터포털 각 데이터셋의 이용허락 범위 내에서 활용 |
| OpenStreetMap 지도 타일 | OpenStreetMap contributors | - Leaflet 지도 우측 하단(`useLeafletMap.js`)에 `© OpenStreetMap contributors` 및 `https://www.openstreetmap.org/copyright` 저작권 표기 유지 |
| Google 뉴스 검색 RSS | Google 뉴스 및 각 원문 언론사 | - 공개 RSS 피드(`news.google.com/rss/search`)만 조회하며 **기사 전문(본문)은 수집·저장하지 않고** 제목·출처·RSS 발췌·원문 링크만 보관(`NewsCrawler`, `batch/README.md`)<br>- 화면 및 AI 일정 근거(`DraftCard.vue`), 브리핑 PDF에서 출처명과 원문 링크를 함께 제공 |
| OpenWeatherMap · 카카오 API | OpenWeatherMap · 카카오 디벨로퍼스 / 카카오모빌리티 | - 서버 환경변수(`OPENWEATHER_KEY`, `KAKAO_REST_KEY`)로 각 제공처의 개발자 약관 및 호출 한도 내에서 사용(동시성 제한·캐시 적용) |
| PDF 브리핑 동봉 서체 (`spring-project/src/main/resources/fonts/`) | 네이버(NHN) · AOSP | - `NanumGothic-Regular.ttf` : SIL Open Font License 1.1 (`fonts/OFL.txt` 동봉)<br>- `DroidSansFallback.ttf` : Apache License 2.0 (`fonts/DroidSansFallback-NOTICE.txt` 동봉) |
