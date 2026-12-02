# EnjoyTrip 디자인 시스템 (Figma)

화면 설계 원본 파일: https://www.figma.com/design/mk8SI0fMG5J0dMM7AVihkw
기준일: 2026-12-02 (9단계 UX 반영). 코드 원본은 `frontend/src/assets/css/tokens.css`, `app.css`.

## 1. 페이지 구성

Figma Starter 요금제는 페이지를 3개까지만 만들 수 있어, 번호 이름은 **섹션**으로 나눴다.

| Figma 페이지 | 안에 든 것 |
|---|---|
| `00 표지` | 표지 프레임(1440x900), `05 Guidelines` 프레임(Makers' Principle) |
| `01·02 Foundations & Components` | 섹션 `01 Foundations`(색·글꼴·반경·그림자·간격 견본), 섹션 `02 Components`(컴포넌트 19종) |
| `03·04 Screens (Desktop 1280 / Mobile 375)` | 섹션 `03 Screens — Desktop 1280`(5화면), 섹션 `04 Screens — Mobile 375`(2화면) + 프레임 `Add to itinerary — Mobile 375` |

## 2. 토큰 표 (CSS 변수 → Figma 변수 → 값)

Figma 컬렉션: `EnjoyTrip/Color`(모드 Light), `EnjoyTrip/Size`(모드 Base). 변수 코드 구문(WEB)에 CSS 변수 이름을 넣어 두었다.

### 색

| CSS 변수 | Figma 변수 | 값 |
|---|---|---|
| `--cream` | `bg/cream` | #FFF8EE |
| `--paper` | `bg/paper` | #FFFDF8 |
| `--white` | `bg/white` | #FFFFFF |
| `--dot` | `bg/dot` | #EAD9C2 |
| `--ink` | `text/ink` | #2B2118 |
| `--text` | `text/body` | #4D4238 |
| `--muted` | `text/muted` | #9A8C7E |
| `--white` (글자) | `text/on-accent` | #FFFFFF |
| `--ink` (테두리) | `border/ink` | #2B2118 |
| `--line` | `border/line` | #EFE3D2 |
| `--coral` | `accent/coral` | #FF6F59 |
| `--coral-d` | `accent/coral-dark` | #E8543E |
| `--coral-s` | `accent/coral-soft` | #FFE3DC |
| `--mustard` | `accent/yellow` | #FFC93C |
| `--mustard-s` | `accent/yellow-soft` | #FFF6C7 |
| `--forest` | `accent/forest` | #2D6A4F |
| `--forest-s` | `accent/forest-soft` | #DFF3E8 |
| `--sky` | `accent/sky` | #3A86FF |
| `--sky-s` | `accent/sky-soft` | #E3F3FA |
| `--plum` | `accent/plum` | #9D4EDD |
| `--danger` | `status/danger` | #D6452F |
| `--day1` ~ `--day5` | `day/1` ~ `day/5` | #FF6F59 · #3A86FF · #2D6A4F · #9D4EDD · #FF9F1C |
| (home.css 인기 지역 띠) | `pass/blue` · `pass/pink` · `pass/green` | #8ECAE6 · #FF9F8F · #95D5B2 |

콘텐츠 유형 색(`--t12` ~ `--t39`)은 지도 핀·배지용이라 아직 Figma 변수로 옮기지 않았다.

### 크기

| CSS 변수 | Figma 변수 | 값 |
|---|---|---|
| `--r-sm` | `radius/sm` | 10 |
| (버튼·입력 12px) | `radius/btn` | 12 |
| `--r` | `radius/md` | 14 |
| `--r-lg` | `radius/lg` | 18 |
| `--r-xl` | `radius/xl` | 24 |
| (999px) | `radius/pill` | 999 |
| `--bd` (2px) | `border/width` | 2 |
| (CSS에서 쓰는 간격) | `space/2xs` `xs` `sm` `md` `lg` `xl` | 4 · 8 · 12 · 16 · 24 · 32 |

### 글자·그림자 스타일

| CSS | Figma 스타일 | 값 |
|---|---|---|
| `--disp` (Black Han Sans) 큰 제목 | `Display/XL` · `Display` · `H1` · `H2` · `Title/Card` | 72 · 44 · 32 · 24 · 20 |
| `--font` 본문 | `Body` · `Body/Bold` · `Label` · `Caption` | Noto Sans KR 15 · 15 Bold · 14 Bold · 12 Medium |
| `--hand` (Gaegu) 손글씨 | `Hand` · `Hand/Small` | Gaegu Bold 24 · 17 |
| `--sh-sm` / `--sh` / `--sh-lg` | `Shadow/sm` · `Shadow/md` · `Shadow/lg` | 오프셋 3 · 5 · 8px, 번짐 0, 색 #2B2118 |

참고: 앱 본문 글꼴은 Pretendard인데 Figma 환경에 없어서 한글이 되는 Noto Sans KR로 대신했다. 이펙트 스타일은 색을 변수에 묶을 수 없어 #2B2118을 직접 쓴다.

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
| `PlaceCard` | 여행지 엽서 카드 | - |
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
