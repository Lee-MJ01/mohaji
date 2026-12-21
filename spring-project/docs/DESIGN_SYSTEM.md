# 뭐하지 디자인 시스템

화면 설계 원본 파일: https://www.figma.com/design/mk8SI0fMG5J0dMM7AVihkw
코드 기준일은 2026-12-22다. ‘여행을 담는 캐리어’는 파란 틀, 도트 안감, 두 칸을 잇는 경첩과 노란 잠금쇠로 구성한다. 홈은 포켓 시작 카드, 손잡이와 바퀴가 달린 가방 계획 카드, 순위 도장과 인기도 막대가 있는 지역 짐표를 사용한다. 뭉치는 빈 상태·404·로그인·회원가입·AI 패널·푸터에 배치한다.

1·3~5절의 Figma 구성은 2026-12-02 화면 설계 기록이며, 2절은 2026-12-22 코드 토큰이다.

## 1. 페이지 구성

Figma Starter 요금제는 페이지를 3개까지만 만들 수 있어, 번호 이름은 **섹션**으로 나눴다.

| Figma 페이지 | 안에 든 것 |
|---|---|
| `00 표지` | 표지 프레임(1440x900), `05 Guidelines` 프레임(Makers' Principle) |
| `01·02 Foundations & Components` | 섹션 `01 Foundations`(색·글꼴·반경·그림자·간격 견본), 섹션 `02 Components`(컴포넌트 19종) |
| `03·04 Screens (Desktop 1280 / Mobile 375)` | 섹션 `03 Screens — Desktop 1280`(5화면), 섹션 `04 Screens — Mobile 375`(2화면) + 프레임 `Add to itinerary — Mobile 375` |

## 2. 코드 토큰 표

캐리어 코드에서 사용하는 값이다. Figma 변수 이름은 기존 `EnjoyTrip/Color`와 `EnjoyTrip/Size` 컬렉션의 코드 구문(WEB)에서 확인할 수 있다.

### 색

| CSS 변수 | 용도 | 값 |
|---|---|---|
| `--sky-bg` | 페이지 바탕 | `#D4F1F8` |
| `--lining` | 도트 안감과 카드 바탕 | `#F8FBFF` |
| `--navy` | 제목·본문 | `#102E59` |
| `--navy-2` | 보조문 | `#435A74` |
| `--case` | 캐리어 틀·주 행동 | `#174BC4` |
| `--case-d` | 눌림·진한 테두리 | `#0F3A9E` |
| `--case-s` | 선택 배경·계획 중 배지 | `#DCE7FF` |
| `--go` | 노란 잠금쇠 | `#FFDF57` |
| `--go-d` | 잠금쇠 아래턱 | `#E8B92A` |
| `--risk` | 위험 동작 | `#B52339` |
| `--white` | 흰색 | `#ffffff` |
| `--dot` | 점 패턴 | `#BFE3EE` |
| `--line` | 구분선 | `#C9DAF0` |
| `--mustard-s` | 연한 노랑 | `#FFF6CC` |
| `--forest` | 성공·금액·확정 | `#185938` |
| `--forest-s` | 연한 초록 | `#DDF3E6` |
| `--sky` | 정보 | `#2F7DE1` |
| `--sky-s` | 연한 파랑 | `#E3F3FA` |
| `--plum` | 보라 | `#7A4FD6` |
| `--focus` | 포커스 외곽선 | `#7A4FD6` |
| `--day1` | 여행 계획 1일차 | `#174BC4` |
| `--day2` | 여행 계획 2일차 | `#C2410C` |
| `--day3` | 여행 계획 3일차 | `#1A7A60` |
| `--day4` | 여행 계획 4일차 | `#7A4FD6` |
| `--day5` | 여행 계획 5일차 | `#A15C07` |
| `--t12` | 관광지 | `#ff6f59` |
| `--t14` | 문화시설 | `#9d4edd` |
| `--t15` | 축제·공연 | `#ff9f1c` |
| `--t25` | 여행코스 | `#3a86ff` |
| `--t28` | 레포츠 | `#2d6a4f` |
| `--t32` | 숙박 | `#8d5a3b` |
| `--t38` | 쇼핑 | `#e05297` |
| `--t39` | 음식점 | `#e63946` |

기존 변수도 캐리어 토큰을 참조한다. `--cream`은 `var(--sky-bg)`, `--paper`는 `var(--lining)`, `--ink`·`--text`는 `var(--navy)`, `--muted`는 `var(--navy-2)`다. `--coral`·`--coral-d`·`--coral-s`는 각각 `var(--case)`·`var(--case-d)`·`var(--case-s)`다. `--mustard`는 `var(--go)`, `--danger`는 `var(--risk)`다.

### 크기

| CSS 변수 | 용도 | 값 |
|---|---|---|
| `--r-case` | 캐리어 바깥 반경 | `64px` |
| `--r-hinge` | 경첩 쪽 반경 | `37px` |
| `--r-input` | 입력 반경 | `16px` |
| `--r-btn` | 버튼 반경 | `13px` |
| `--r-sm` | 작은 반경 | `10px` |
| `--r` | 기본 반경 | `16px` |
| `--r-lg` | 큰 반경 | `20px` |
| `--r-xl` | 가장 큰 공통 반경 | `28px` |
| `--bd` | 기본 테두리 | `2px solid var(--line)` |
| `--bd-case` | 캐리어 테두리 | `4px solid var(--case)` |
| `--wrap` | 콘텐츠 너비 | `1180px` |
| `--header-h` | 헤더 높이 | `76px` |

### 글자·그림자 스타일

| CSS 변수 | 용도 | 값 |
|---|---|---|
| `--disp` | 로고·짧은 제목 | `"Black Han Sans", var(--font)` |
| `--font` | 본문 | `"Noto Sans KR", "Pretendard Variable", Pretendard, -apple-system, "Apple SD Gothic Neo", "Malgun Gothic", sans-serif` |
| `--hand` | 기존 제목 스타일 | `var(--disp)` |
| `--sh-case` | 캐리어 본체 그림자 | `0 21px 14px #16499836` |
| `--ledge` | 포켓 턱 | `0 6px 0 #B9CCEA` |
| `--sh-sm` | 작은 그림자 | `0 4px 0 #B9CCEA` |
| `--sh` | 기본 그림자 | `0 6px 0 #B9CCEA, 0 10px 18px #16499822` |
| `--sh-lg` | 큰 그림자 | `var(--sh-case)` |

### 모션

| CSS 변수 | 용도 | 값 |
|---|---|---|
| `--t-fast` | 버튼·포켓 전환 | `.18s` |
| `--t` | 기본 전환 | `.3s` |
| `--t-slow` | 느린 전환 | `.6s` |
| `--lift` | 위로 움직이는 최대 거리 | `-3px` |
| `--ease` | 기본 속도 곡선 | `cubic-bezier(.2, .8, .2, 1)` |
| `--spring` | 탄성 속도 곡선 | `cubic-bezier(.34, 1.56, .64, 1)` |

홈의 주요 입력과 버튼에는 `:focus-visible` 포커스 표시를 적용한다. 히어로 주행과 배경 순환은 화면에서 벗어나거나 탭이 숨겨지면 멈춘다. `prefers-reduced-motion: reduce`에서는 홈에 열린 캐리어와 정지된 제주 장면을 표시하고 홈 카드의 등장 효과와 뭉치의 움직임을 끈다.

## 3. 컴포넌트 (섹션 `02 Components`)

| 컴포넌트 | 용도 | 변형(Property) |
|---|---|---|
| `Button` | 모든 버튼 | Variant=primary/yellow/plain, Size=sm/md |
| `Input` | 입력칸 | State=default/filled/error |
| `Select` | 선택 상자 | - |
| `Tag` | 작은 라벨 | Tone=yellow/coral/forest/sky/plain |
| `DayTab` | 날짜 탭 | Day=1~3, State=on/off, 문구는 `label` 속성(모든 변형 연결) |
| `ChatBubble` | AI·여행방 대화 말풍선 | Role=user/bot |
| `InfoCard` | 여행방 한눈에 정보 카드 | - |
| `MenuItem` | 헤더 메뉴 한 칸 | Active=true/false |
| `Header` | 데스크톱 상단 헤더 | Auth=logged-out/logged-in, Active=plans/rooms/attractions/ai/none |
| `HeaderMobile` | 모바일 헤더(로고 + ☰) | - |
| `RegionCard` | 홈 인기 지역 탑승권 | Color=yellow/blue/pink/green |
| `PlanCard` | 홈 예시 계획 카드 | - |
| `SearchResultItem` | 검색 결과 한 줄(＋ 담기) | - |
| `SearchDock` | 지도 위 장소 검색 도크 | - |
| `DayStop` | 날짜 칸 안 일정 한 줄 | Day=1~3 |
| `PlaceCard` | 여행지 카드(12월 2일 Figma 시안) | - |
| `PlacePeek` | 장소 정보 패널(모바일은 바텀시트) | - |
| `GuideBubble` | 처음 사용 안내 말풍선(1/3, 다음/닫기) | - |
| `DraftCard` | AI 일정 초안 요약 카드 | - |

문구는 텍스트 속성(title, label, meta 등)으로 바꾼다. 각 컴포넌트 설명(description)은 Figma에 한글로 적어 두었다.

## 4. 화면 (모두 컴포넌트 인스턴스로 구성)

- `03 Screens — Desktop 1280`: Home, Plan editor(검색 도크 + 정보 패널 열림 + 날짜 칸 + 지도 자리표시), Attractions(여행지 찾기), AI assistant(대화 + 초안 카드), Room(여행방)
- `04 Screens — Mobile 375`: Home (mobile), Plan editor (mobile, 정보 패널을 바텀시트로, 시트는 지도 아래 끝에 붙고 제약은 아래 고정)
- `Add to itinerary — Mobile 375`: 장소를 어느 날에 담을지 고르는 모바일 화면. 섹션 밖 페이지 최상위 프레임이다.
- 지도는 연한 면 + "지도" 글자(바텀시트 위 보이는 지도 칸 가운데), 사진은 "NO IMAGE"/"사진" 자리표시.
- 모든 화면에서 글자 잘림·겹침 0건(2026-12-02 점검).

## 5. 규칙 (Makers' Principle, Figma `05 Guidelines`와 같음)

1. 인스턴스와 오토레이아웃만 쓴다. 화면은 컴포넌트 인스턴스를 조합하고, 모든 프레임은 오토레이아웃이다. 화면에서 새로 그리는 도형은 지도·사진 자리표시뿐.
2. 색·테두리는 `EnjoyTrip/Color`, 반경·간격·테두리 두께는 `EnjoyTrip/Size` 변수에 묶는다. 글자는 텍스트 스타일, 그림자는 `Shadow/*` 이펙트 스타일만. 헥스 값·임의 px 직접 입력 금지.
3. 같은 UI가 두 번 필요하면 컴포넌트부터 만든다. 변형 이름은 `Property=Value`.
4. 이름: 컴포넌트 PascalCase, 변수는 슬래시 계층(`accent/coral`), 레이어는 역할이 보이게. `Frame 123` 같은 기본 이름을 남기지 않는다.
5. 컴포넌트·변수를 추가하거나 바꾸면 Figma `05 Guidelines`, `02 Components` 설명, 이 문서를 같은 날 함께 고친다.
6. 코드가 원본이다. 토큰을 바꾸면 Figma 변수와 위 표를 같이 맞춘다.
7. 지도는 연한 면 + "지도", 사진은 회색 사각형. 실제 지도·사진을 붙이지 않는다.

## 6. 코드와 맞추는 법

- 색·글꼴·반경·그림자의 원본은 `frontend/src/assets/css/tokens.css`(`:root` CSS 변수)다. 컴포넌트 모양은 `app.css`와 각 `.vue`의 scoped CSS를 따른다.
- 토큰을 바꿀 때는 (1) `tokens.css` 수정 → (2) Figma `EnjoyTrip/Color` 또는 `EnjoyTrip/Size`의 같은 이름 변수 수정 → (3) 이 문서 2번 표 수정, 이 셋을 같이 한다.
- 새 화면·컴포넌트를 코드에 만들면 Figma `02 Components`에 먼저(또는 같이) 추가하고 3번 표에 한 줄 더한다.
- Figma 변수의 코드 구문(WEB)에 `var(--...)`가 들어 있으니 변수를 열면 어떤 CSS 변수와 짝인지 바로 보인다.
