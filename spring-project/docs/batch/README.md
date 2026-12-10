# 지역 여행 이슈 데일리 브리핑 (F135)

매일 서울 시간 06:00에 지역 여행 뉴스를 수집해 발행일당 한 건의 관리자용 브리핑을 게시한다. Spring Batch는 실행과 Step 이력을, MyBatis는 기사 스냅샷과 요약을 저장한다.

```mermaid
flowchart LR
    A["서울 06:00 또는 관리자 요청"] --> J["regionalTravelBriefingJob"]
    J --> C["F901 collectNews<br/>RSS 수집과 스냅샷 고정"]
    C -->|"브리핑 ID와 관측 수"| P["F902 prepareBriefing<br/>제목 정리, 중복 제거, 순위 저장"]
    P -->|"지역 코드와 기사 수"| S["F903 summarizeRegions<br/>지역별 AI 요약 또는 기사 제목 목록"]
    S -->|"AI·폴백 지역 수"| R["F904 renderBriefingPdf<br/>XHTML에서 PDF 생성과 해시 저장"]
```

F905는 서울 cron과 동일 날짜 중복 실행 제어다. 기사·요약은 DB에 저장하며 Step 간 전달은 Job ExecutionContext의 ID, 지역 코드 CSV, 집계 건수를 사용한다. F906은 [고찰 보고서](REPORT.md)에 있다.

## 설치와 설정

1. 기존 DB 스크립트 35번까지 적용된 `ssafy_trip`에서 [36번 SQL](../../src/main/resources/sql/36_batch_briefing.sql)을 적용한다. 백엔드 루트에서 실행한 MySQL 클라이언트라면 `SOURCE src/main/resources/sql/36_batch_briefing.sql`을 사용한다.
2. 보고서 디렉터리에 쓰기 권한을 부여한다. 서버가 여러 대면 동일한 보고서 볼륨을 마운트한다. 이 경로는 공개 업로드 경로와 분리한다.
3. 백엔드의 기존 Spring AI 설정을 사용한다. 키 없이 실행하면 선정된 지역의 제목 목록이 게시된다.

| 키 | 기본값 |
|---|---|
| `spring.batch.job.enabled` | `false` |
| `spring.batch.jdbc.initialize-schema` | `never` |
| `enjoytrip.batch.briefing.schedule-enabled` | `true` |
| `enjoytrip.batch.briefing.cron` | `0 0 6 * * *` (Asia/Seoul) |
| `enjoytrip.batch.briefing.report-dir` | `${user.home}/.enjoytrip/reports` |
| `enjoytrip.batch.briefing.font-path` | 빈 값. 지정하려면 한글 정적 TTF 경로 |
| `enjoytrip.batch.briefing.ai-interval` | `7s`. 설정된 분당 한도가 더 낮으면 간격을 늘린다. 테스트는 `0s` |
| `enjoytrip.ai.rate-limit-per-minute` | 기존 `10` |

PDF 렌더러는 사용자 지정 서체와 동봉한 나눔고딕을 순서대로 검사한다. 둘 다 문서의 한글을 담을 수 없으면 `PDF_FONT_UNAVAILABLE`로 PDF Step이 실패한다.

- [NanumGothic-Regular.ttf 원본](https://github.com/google/fonts/blob/16680f8688ffcd467d2eb2146a9ce0343404581d/ofl/nanumgothic/NanumGothic-Regular.ttf), SHA-256 `76f45ef4a6bcff344c837c95a7dcc26e017e38b5846d5ae0cdcb5b86be2e2d31`.
- [SIL Open Font License](../../src/main/resources/fonts/OFL.txt), SHA-256 `eeacf16032901d0ed0456876ec77b8f0fda6b3fecec7d972f8543eb602e6c30f`.
- 주 서체에 없는 한자와 단위 기호는 Droid Sans Fallback으로 표시한다. 원본 SHA-256은 `05d71b179ef97b82cf1bb91cef290c600a510f77f39b4964359e3ef88378c79d`다. [AOSP 원본](https://android.googlesource.com/platform/frameworks/base/+/android-4.4.4_r2/data/fonts/DroidSansFallback.ttf) · [라이선스](../../src/main/resources/fonts/DroidSansFallback-NOTICE.txt)

## 실행과 재개

관리자 세션으로 `POST /api/admin/briefings/run`을 호출한다. 기본 발행일은 서울 기준 오늘이다. 응답의 `executionId`를 `GET /api/admin/briefings` 목록에서 찾고 `COMPLETED`와 `pdfAvailable`을 확인한 다음 `GET /api/admin/briefings/{briefingId}/pdf`로 내려받는다. 응답 상태와 감사는 [API 명세](../API.md#지역-여행-이슈-데일리-브리핑-f135)에 있다.

- 같은 날짜가 실패했으면 `POST /api/admin/briefings/run?reportDate=YYYY-MM-DD`로 재개한다. 완료된 Step과 커밋된 지역 요약을 재사용한다.
- 완료된 날짜는 기존 실행 ID를 반환한다. 강제 종료로 실행 중 상태가 남으면 워커 종료, DB 커밋, PDF 상태를 확인한 뒤 Batch 6 복구 절차를 검토한다.
- 기존 지금 수집은 뉴스 목록의 새 기사 수를 반환한다. 빈 뉴스 DB의 기동 수집과 매일 03:30의 90일 뉴스 정리도 유지된다.

## 기사와 요약 읽기

고정한 서울 기준 시각 직전 24시간의 기사 중 발행 시각이 확인된 항목을 지역별 최대 8개 고른다. 정리된 전체 제목은 지역 안에서 비교한다. 같은 링크가 전국과 시도 검색에 모두 나오면 시도 결과를 우선하며 복수 시도의 관측은 각 지역의 검색 결과로 남긴다.

AI 요약 끝의 `[1, 3]`은 자료 목록의 근거 번호다. `NO_KEY`, `RATE_LIMIT`(제공자 또는 기존 제한기 429), `MODEL_ERROR`, `INVALID_OUTPUT`에는 해당 지역의 제목과 번호가 표시된다. 모든 피드 실패와 시도 목록 누락은 수집 Step 실패다. 일부 피드 실패 또는 선정 0건은 PDF에 표시한다.

한 서버에서 여러 발행일의 작업이 겹쳐도 지역 요약 요청을 한 번에 하나씩 보내고 시작 간격을 공유한다. 외부 제공자가 429를 반환하면 해당 지역은 제목 목록을 게시한다.

## 샘플과 검증

[샘플 PDF](samples/briefing-sample.pdf)는 발행일 2026-12-10, 예시 기사 2건, AI 응답 대역 1지역, `NO_KEY` 1지역으로 실제 렌더러를 실행한 결과다. 백엔드 폴더에서 JDK 21로 재현한다.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
.\mvnw.cmd "-Dtest=BriefingPdfRendererTest#rendersReproducibleSampleWithAiAndFallback" "-Dbriefing.sample.output=docs/batch/samples/briefing-sample.pdf" test
```

새 JDBC 통합 테스트는 36번까지 적용한 격리 MySQL을 대상으로 한다. 격리 DB를 가리키는 `SPRING_DATASOURCE_URL`과 기존 DB 접속 변수는 실행 환경에 설정한다.

```powershell
.\mvnw.cmd "-Dtest=BriefingJobIntegrationTest" "-Dbriefing.mysql.integration=true" test
```

총괄은 36번을 격리 DB에서 두 번 실행해 테이블 수와 시퀀스 행·ID 보존을 확인한다. 로컬 DB 적용 후 관리자 API로 한 번 발행하고 내려받은 PDF의 SHA-256과 DB 값을 비교한다. 같은 발행일을 재요청해 기존 실행 ID가 반환되는지 확인한다.

## 데이터셋 내보내기

발행일 한 건의 스냅샷을 UTF-8 TSV로 내보낸다. `region_code=0`은 전국, 양수는 시도 검색이다. `raw_title`은 수집 제목, `clean_title`과 `rank_no`는 최종 선정 결과다. `rank_no`가 NULL이면 미선정 후보다. `excerpt`는 RSS 발췌이며 기사 본문은 수집 대상에서 제외한다.

```sql
SELECT b.report_date,a.region_code,a.region_name,a.raw_title,a.clean_title,a.rank_no,
       a.source,a.link,a.excerpt,a.published_at
FROM daily_briefings b JOIN daily_briefing_articles a ON a.briefing_id=b.briefing_id
WHERE b.report_date='2026-12-10'
ORDER BY a.region_code,a.rank_no IS NULL,a.rank_no,a.link_hash;
```

```powershell
$exportSql = "SELECT b.report_date,a.region_code,a.region_name,a.raw_title,a.clean_title,a.rank_no,a.source,a.link,a.excerpt,a.published_at FROM daily_briefings b JOIN daily_briefing_articles a USING(briefing_id) WHERE b.report_date='2026-12-10' ORDER BY a.region_code,a.rank_no IS NULL,a.rank_no,a.link_hash"
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
& $mysql --user=ssafy -p --batch --default-character-set=utf8mb4 ssafy_trip -e $exportSql |
    Set-Content -Encoding UTF8 (Join-Path $env:TEMP 'briefing-dataset.tsv')
```

`$mysql`은 MySQL 클라이언트 실행 파일 경로다. 발행일을 바꿔 조회하고 기본 batch 이스케이프를 유지하면 탭과 개행이 필드 안에 있어도 TSV 행 경계가 보존된다.
