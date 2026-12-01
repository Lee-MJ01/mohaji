/** 여행방 화면용 순수 함수 (서버 규칙과 같게 유지) */

/**
 * 날짜별 가능 인원과 색 단계.
 * availability : { userId: ['YYYY-MM-DD', ...] } → { 'YYYY-MM-DD': { count, level } }
 * level : 가능 인원 비율 ~25% → 1, ~50% → 2, ~75% → 3, 그 위 → 4 (아무도 없는 날은 키가 없다 = 0단계)
 */
export function dateHeat(availability, memberCount) {
  const counts = {};
  for (const days of Object.values(availability || {})) {
    for (const day of days || []) counts[day] = (counts[day] || 0) + 1;
  }
  const heat = {};
  for (const [day, count] of Object.entries(counts)) {
    const ratio = memberCount > 0 ? count / memberCount : 1;
    heat[day] = { count, level: Math.min(4, Math.max(1, Math.ceil(ratio * 4 - 1e-9))) };
  }
  return heat;
}

/** 가능 인원이 많은 날부터 (같으면 빠른 날짜 먼저). limit 기본 3 */
export function bestDays(availability, memberCount, limit = 3) {
  return Object.entries(dateHeat(availability, memberCount))
    .map(([day, h]) => ({ day, count: h.count }))
    .sort((a, b) => b.count - a.count || (a.day < b.day ? -1 : 1))
    .slice(0, limit);
}

/** 만 원 단위로 나누어떨어지면 "30만 원", 아니면 "12,500원" (서버 won() 과 같다). 값이 없으면 "미정" */
export function formatWon(n) {
  if (n === null || n === undefined) return '미정';
  if (n > 0 && n % 10000 === 0) return `${(n / 10000).toLocaleString('ko-KR')}만 원`;
  return `${n.toLocaleString('ko-KR')}원`;
}

/** 초대 링크 (복사해서 건네는 주소) */
export const inviteUrl = (token) => `${location.origin}/rooms/join/${token}`;

// ---------- 방 화면용 (대화 스크롤·날짜 달력) ----------

/** 대화창이 거의 맨 아래인가 (새 메시지가 왔을 때 자동으로 따라 내려갈지 판단). 요소가 없으면 true */
export function isNearBottom(el, threshold = 40) {
  if (!el) return true;
  return el.scrollHeight - el.scrollTop - el.clientHeight <= threshold;
}

/** 그날 가능하다고 한 사람 이름 (멤버 순서). 이미 나간 사람은 빠진다 */
export function namesForDay(availability, members, day) {
  if (!availability) return [];
  return (members || []).filter((m) => (availability[m.userId] || []).includes(day)).map((m) => m.userName);
}

// 'YYYY-MM-DD' 날짜 계산은 시간대 영향이 없게 UTC 로만 한다
const toUtc = (s) => { const [y, m, d] = s.split('-').map(Number); return Date.UTC(y, m - 1, d); };
const fromUtc = (t) => new Date(t).toISOString().slice(0, 10);
const DAY = 86400000;

/** 두 날짜 사이의 모든 날 (순서 상관없이 오름차순, 양 끝 포함) */
export function rangeDays(a, b) {
  const [lo, hi] = toUtc(a) <= toUtc(b) ? [toUtc(a), toUtc(b)] : [toUtc(b), toUtc(a)];
  const out = [];
  for (let t = lo; t <= hi; t += DAY) out.push(fromUtc(t));
  return out;
}

/**
 * 여행 날짜 고르기(드래그·두 번 클릭): anchor 에서 current 까지를 후보 기간 안으로, 최대 maxDays 일로 맞춘다.
 * 후보 기간 밖이면 null. anchor 쪽 날짜는 지키고 반대쪽을 줄인다.
 */
export function clampTripRange(anchor, current, windowStart, windowEnd, maxDays = 10) {
  const a = toUtc(anchor);
  const c = toUtc(current);
  let lo = Math.min(a, c);
  let hi = Math.max(a, c);
  const ws = toUtc(windowStart);
  const we = toUtc(windowEnd);
  if (hi < ws || lo > we) return null;
  lo = Math.max(lo, ws);
  hi = Math.min(hi, we);
  if ((hi - lo) / DAY + 1 > maxDays) {
    if (a <= c) hi = lo + (maxDays - 1) * DAY;
    else lo = hi - (maxDays - 1) * DAY;
  }
  return { start: fromUtc(lo), end: fromUtc(hi) };
}

/** 시작~끝 날짜가 걸친 달들 [{year, month}] */
export function monthsBetween(start, end) {
  const [sy, sm] = start.split('-').map(Number);
  const [ey, em] = end.split('-').map(Number);
  const out = [];
  for (let y = sy, m = sm; y < ey || (y === ey && m <= em); m === 12 ? (y++, m = 1) : m++) out.push({ year: y, month: m });
  return out;
}

/** 한 달 달력 칸 (일요일 시작). 앞뒤 빈 칸은 null, 나머지는 'YYYY-MM-DD' */
export function monthGrid(year, month) {
  const first = new Date(Date.UTC(year, month - 1, 1));
  const days = new Date(Date.UTC(year, month, 0)).getUTCDate();
  const cells = Array(first.getUTCDay()).fill(null);
  for (let d = 1; d <= days; d++) cells.push(`${year}-${String(month).padStart(2, '0')}-${String(d).padStart(2, '0')}`);
  while (cells.length % 7) cells.push(null);
  return cells;
}

/** '2026-12-20' → '12/20' */
export const shortDay = (s) => (s ? `${Number(s.slice(5, 7))}/${Number(s.slice(8, 10))}` : '');

/**
 * 남이 바꾼 내용을 잠깐 알려 주는 표시. 내가 한 일이거나 알릴 필요가 없으면 null.
 * key 는 화면의 칸(찜 카드 'wish:12', 예산 'budget' …), text 는 "지영님이 추가했어요"
 */
export function flashOf(event, myId) {
  const who = event?.actor;
  if (!who || who.userId === myId) return null;
  const p = event.payload || {};
  const make = (key, verb) => ({ key, text: `${who.name ?? '탈퇴한 회원'}님이 ${verb}` });
  switch (event.type) {
    case 'WISH_ADDED': return p.wish ? make(`wish:${p.wish.wishId}`, '추가했어요') : null;
    case 'WISH_LIKED': return p.liked ? make(`wish:${p.wishId}`, '👍를 눌렀어요') : null;
    case 'WISH_REMOVED': return make('wishes', '찜을 뺐어요');
    case 'TASK_ADDED': return p.task ? make(`task:${p.task.taskId}`, '추가했어요') : null;
    case 'TASK_UPDATED': return p.task ? make(`task:${p.task.taskId}`, p.task.done ? '체크했어요' : '고쳤어요') : null;
    case 'TASK_REMOVED': return make('tasks', '할 일을 지웠어요');
    case 'BUDGET_SET': return make('budget', '예산을 바꿨어요');
    case 'TRIP_DATES_SET': return make('trip', '여행 날짜를 바꿨어요');
    case 'DATE_WINDOW_SET': return make('window', '날짜 범위를 바꿨어요');
    case 'MY_DATES_UPDATED': return make('dates', '가능한 날을 바꿨어요');
    case 'ROOM_UPDATED': return make('title', '방 이름을 바꿨어요');
    default: return null;
  }
}

/** 실시간 연결이 계속 안 붙어 방 정보를 다시 받다가 실패했을 때 : 'login'(로그인 끝남) | 'kicked'(들어갈 수 없음) | 'retry'(계속 재시도) */
export function decideAfterReloadFailure(status) {
  if (status === 401) return 'login';
  if (status === 403) return 'kicked';
  return 'retry';
}
