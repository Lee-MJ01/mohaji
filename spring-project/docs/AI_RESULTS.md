# Spring AI 기능 구현 결과 (12회차 특화 모듈)

> 실행일 2026-11-26 · 브랜치 `feat/spring-ai` · 계획서 [`SPRING_AI_DEV_PLAN.md`](SPRING_AI_DEV_PLAN.md)
>
> **실행 환경 메모** : 이 결과를 만든 환경에는 SSAFY GMS 키(`GMS_API_KEY`)가 없었다. 그래서 **LLM 을 실제로 부르는 부분(single·agent 모드, planner 의 LLM 의도 분석·LLM 답변)은 실행하지 못했고**, 아래 표에 `미실행`으로 적었다. 키 없이 도는 부분(planner 규칙 모드, Tool, 테스트, 화면)만 실제 값이다. 키를 넣은 뒤 [5. 키가 있을 때 확인할 것](#5-키가-있을-때-확인할-것)을 채워 넣는다.

## 1. 요약

| 번호 | 요구사항 | 구현 | 검증 |
|---|---|---|---|
| F1201 | 구조 설계 | 역할별 패키지 `ai/{client,tool,resource,prompt,planner,config,dto}` + 기존 `model.service`·`model.mapper` 재사용 | 아래 2절, `AiRestControllerTest` |
| F1202 | Spring AI 연동 | Spring AI 2.0.2 + `ChatClient` 인터페이스만 사용, 벤더 클래스 import 0건, 키 없이 기동 | `grep` 0건, `SpringProjectApplicationTests` 통과 |
| F1203 | 단일 Tool | 5클래스·7메서드가 기존 Service 에만 위임 | `ToolTests` 11개, `ToolDefinitionTest` 4개 |
| F1204 | 다중 Tool | planner(서버 주도) 연쇄 + agent(LLM 주도) | `PlanExecutorTest` 6개 + 화면 실행(아래 3절). agent 는 미실행 |
| F1205 | AI 응답 | Tool 결과(JSON)만 근거로 답변, 근거 없으면 "알 수 없어요" | `AiRestControllerTest` S7. LLM 답변은 미실행 |
| F1206 | Planner | 순서·의존성·건너뜀·최대 호출 수 | `ToolPlannerTest` 8개, `PlanExecutorTest` |
| F1207~F1209 | 고찰 | [`AI_REPORT.md`](AI_REPORT.md) | 설계 문서 (실측 표는 키 필요 항목을 비워 둠) |

## 2. F1201 구조 · F1202 연동

역할 매핑

| 명세 역할 | 구현 |
|---|---|
| Client | `controller/api/AiRestController`(수신) + `ai/client/TravelAssistant`(모드별 흐름 제어) |
| Tool | `ai/tool/{Member,Attraction,Weather,EvCharger,News}Tool` |
| Service / DAO | 기존 `model/service/*`, `model/mapper/*` (신규 없음) |
| Resource | `ai/resource/*` (`ToolResource`, `ToolResources`, `ToolTrace`, Tool 반환 DTO) |
| Prompt | `resources/prompts/*.st` + `ai/prompt/Prompts` |
| Config | `ai/config/{AiConfig,AiProperties}`, `application.properties` 의 `spring.ai.*` |
| Planner | `ai/planner/*` |

F1202 증거

```text
$ grep -rn "springframework.ai.openai" src/main/java | wc -l
0
```

- `ChatClient` 빈은 `AiConfig` 에서 하나만 만든다. 모델 옵션(`base-url`, `model`, `reasoning-effort`, `timeout`)은 전부 프로퍼티다.
- 키가 비어 있어도(`spring.ai.openai.api-key=${GMS_API_KEY:}`) 서버가 기동한다 : `SpringProjectApplicationTests` 통과.
- 벤더 교체 : starter 의존성과 `spring.ai.*` 프로퍼티만 바꾸면 되고 Java 코드는 바뀌지 않는다 (보고서 F1208).

## 3. F1203 · F1204 · F1206 — 실제 실행 결과 (키 없음, planner 규칙 모드)

로컬 MySQL(`ssafy_trip`)로 서버를 띄워 `/ai` 화면에서 **"부산 해운대 근처 관광지랑 이번 주 날씨, 전기차 충전소 알려줘"** 를 `플래너(서버 주도)` 모드로 실행했다.

| 항목 | 값 |
|---|---|
| 총 소요 | 696ms (Tool 4회, LLM 호출 0회) |
| 계획한 단계 | 1. 관광지 검색 → 2. 주변 장소 조회 → 3. 날씨 조회 → 4. 충전소 조회 |

| 순서 | Tool | 입력 | 요약 |
|---|---|---|---|
| 1 | `searchAttractions` | `{"region":"부산","keyword":"해운대","contentType":null}` | 5곳 : 한화리조트 해운대, 해운대 관광특구, 해운대 그린레일웨이 … |
| 2 | `getNearbyPlaces` | `{"attractionNo":58920}` | 관광지 5곳, 핫플 2곳 |
| 3 | `getWeatherForecast` | `{"latitude":35.1544884734,"longitude":129.1451010152}` | 날씨 키 미설정 안내 (`available=false`) |
| 4 | `findEvChargers` | `{"latitude":35.1544884734,"longitude":129.1451010152}` | 1곳 (사용 가능 0곳) |

**앞 결과가 다음 입력이 된 증거** : 2번의 `attractionNo`(58920)와 3·4번의 좌표는 사용자가 말하지 않았고, 1번 검색의 **첫 결과**에서 서버(`ExecutionContext.anchor`)가 꺼내 넘긴 값이다. 단위 테스트(`PlanExecutorTest.검색_결과의_좌표가_날씨와_충전소_호출_인자로_전달된다`)가 `ArgumentCaptor` 로 같은 사실을 검증한다.

답변(템플릿, LLM 없음)

```text
- 관광지 5곳 : 한화리조트 해운대, 해운대 관광특구, 해운대 그린레일웨이 (미포~송정 구간), 해운대 달맞이길, 해운대 동백섬
- 주변 장소 : 관광지 클라우드32, 아티성블렁제리 빵빵빵, 이레옥, 캥거루포인트, 사마정 / 핫플 해운대 아침 바다, 광안대교 야경 포인트
- 날씨 : 날씨는 API 키 설정 후 볼 수 있어요.
- 전기차 충전소 1곳(사용 가능 0곳) : 해운대 해수욕장 주차장
```

날씨 키가 없으면 `available=false` 와 안내 문구가 그대로 전달된다 (지어낸 날씨가 없다).

화면 : 375px 폭에서 가로 스크롤 없음(`scrollWidth == clientWidth == 375`) 확인.

## 4. F1205 · F1206 — 근거 없음·불필요 호출 방지 (자동 테스트)

`AiRestControllerTest`(실제 DB, 키 없음)가 아래를 검증한다.

| 시나리오 | 질문 | 결과 |
|---|---|---|
| S7 근거 없음 | "EnjoyTrip 대표 전화번호는?" | Tool 0회, 답변에 "제공된 자료로는 알 수 없어요" |
| S6 불필요 호출 방지 | (비로그인) "내 관심 지역 날씨" | Tool 0회, 건너뜀 2개(로그인 필요 / 어느 장소인지 모름), 답변에 로그인 안내 |
| 입력 검증 | 빈 메시지 / 501자 / 잘못된 mode / SINGLE 인데 tool 없음 | 모두 400 + 메시지 |
| 키 없음 | AGENT 모드 | 200 + `aiAvailable=false` + `GMS_API_KEY` 안내 |
| 남용 방지 | 같은 세션 분당 4번째 요청 | 429 "잠시 후 다시 시도해 주세요." |
| 도구 목록 | `GET /api/ai/tools` | 7개, `searchAttractions` 의 key 는 `attraction` |

`ToolPlannerTest` : S3 순서 `[SEARCH, NEARBY, WEATHER, EV]`, 비로그인 건너뜀, 장소 없는 날씨 건너뜀, 최대 호출 수 초과분 건너뜀, S7 단계 0.
`PlanExecutorTest` : 검색 0건이면 날씨·충전소·주변을 **호출하지 않음**(`never()`), 프로필의 시도 이름이 검색 인자가 됨, 관심 지역이 없으면 검색 건너뜀.

## 5. 키가 있을 때 확인할 것

`GMS_API_KEY` 를 넣고 `./mvnw spring-boot:run` 후 `/ai` 에서 실행해 값을 채운다. (이 환경에서는 **미실행**)

| 시나리오 | 모드 | 확인할 것 | 결과 |
|---|---|---|---|
| S2 "경복궁 알려줘" | SINGLE(attraction) | LLM 이 `searchAttractions` 를 부르는지, 답변이 결과와 일치하는지 | 미실행 |
| S3 | AGENT | LLM 이 검색 → 좌표 → 날씨 순으로 연쇄 호출하는지, 호출 수·시간 | 미실행 |
| S3 | PLANNER | LLM 의도 분석 + LLM 답변(2회 고정), 답변이 Tool 결과만 쓰는지 | 미실행 |
| S7 | PLANNER | LLM 이 모른다고 답하는지 | 미실행 |

`reasoning-effort=none` 을 모델이 거부하면(400) `AI_REASONING_EFFORT=low` 로 바꾼다.

## 6. 테스트 결과

`./mvnw test` (키 없음, 로컬 MySQL) : **Tests run: 104, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS**

| AI 테스트 | 수 |
|---|---|
| `AiToolSupportTest` | 5 |
| `ToolTests` (Tool 5종) | 11 |
| `ToolDefinitionTest` | 4 |
| `RuleBasedIntentAnalyzerTest` | 6 |
| `ToolPlannerTest` | 8 |
| `PlanExecutorTest` | 6 |
| `FallbackAnswerFormatterTest` (답변 템플릿 + 자료 JSON) | 5 |
| `AiRestControllerTest` | 9 |
| 합계 | 54 |

기존 테스트 50개는 그대로 통과했다.
