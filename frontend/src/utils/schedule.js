/**
 * 하루 일정 계산 : 하루 시작 시각부터 [이동 → 머묾] 을 이어 붙여 장소마다 도착·출발 시각을 잡는다.
 * - 머무는 시간 : 장소에 직접 넣은 값(stayMinutes) → 유형별 기본값
 * - 방문 시각(visitTime) 은 "그 시각에 도착" 고정 : 일찍 도착하면 기다리고, 늦으면 late 로 알린다
 * - 시각이 정해진 교통편(열차·버스·항공) : 출발 시각에서 거꾸로 "숙소·장소에서 떠날 시각"(leaveBy) 을 구하고,
 *   앞 블록에 머물 수 있는 끝 시각(until)·여유(slack) 를 알려 준다. Day 첫 블록이면 그 시각에 하루를 시작한다
 * 시각은 모두 "그날 0시부터 분" 정수 (자정을 넘기면 1440 이상)
 */

/** 장소 유형(contentTypeId)별 기본 머무는 시간(분) */
export const DEFAULT_STAY = { 12: 90, 14: 90, 15: 120, 25: 60, 28: 120, 32: 30, 38: 60, 39: 60 };
export const DEFAULT_STAY_OTHER = 60;
/** 출발 전 여유 (역·터미널·공항에 미리 도착) */
export const BUFFER = { TRAIN: 15, EXPRESS: 10, INTERCITY: 10, AIR: 60 };
export const TIMED_MODES = ['TRAIN', 'EXPRESS', 'INTERCITY', 'AIR'];

const HOTEL = 32;

/** "09:30" · "09:30:00" · "2026-12-01T07:20:00" → 분 (없으면 null) */
export function toMin(t) {
  if (!t) return null;
  const s = String(t);
  const hm = s.includes('T') ? s.slice(11, 16) : s.slice(0, 5);
  const [h, m] = hm.split(':').map(Number);
  return Number.isFinite(h) && Number.isFinite(m) ? h * 60 + m : null;
}

/** 분 → "07:05", 자정을 넘기면 "+1 01:10" */
export function fmtClock(min) {
  if (min == null) return '';
  const day = Math.floor(min / 1440);
  const m = ((min % 1440) + 1440) % 1440;
  const s = `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
  return day > 0 ? `+${day} ${s}` : day < 0 ? `전날 ${s}` : s;
}

/** 머무는 시간 : 직접 넣은 값 → 유형별 기본값. 숙소가 그날 마지막이면 0 (잠자는 곳) */
export function stayOf(it, lastOfDay = false) {
  if (it.stayMinutes != null && it.stayMinutes !== '') return Number(it.stayMinutes);
  const type = Number(it.contentTypeId);
  if (type === HOTEL && lastOfDay) return 0;
  return DEFAULT_STAY[type] ?? DEFAULT_STAY_OTHER;
}

/**
 * @param days  Day 별 블록 배열
 * @param ctx   { dayStart: "09:00", links: prevBlock() 결과[d][b], transits: { 블록 uid → 교통편 },
 *                legMinutes(itemUid) → 앞 장소에서 오는 구간(분)|null,
 *                access(blockUid) → { in: 앞 장소→출발역(분)|null, out: 도착역→첫 장소(분)|null },
 *                gapMinutes(blockUid) → 교통편을 안 골랐을 때 지역 사이 추정(분) }
 * @returns { items: { uid → { arrive, depart, stay, wait, late, night } },
 *            blocks: { uid → { start, end, leaveBy, dep, arr, until, slack, miss, transitMinutes, estimated } },
 *            days: [{ start, end }] }
 */
export function buildSchedule(days, ctx) {
  const dayStart = toMin(ctx.dayStart) ?? 9 * 60;
  const items = {};
  const blocks = {};
  const dayOut = [];

  days.forEach((bs, d) => {
    let cursor = dayStart;
    let first = null;
    let prevInfo = null; // 같은 Day 앞 블록 (until·slack 을 채운다)
    bs.forEach((blk, b) => {
      const link = ctx.links?.[d]?.[b] || {};
      const info = {};
      if (link.prev && !link.same) {
        const t = ctx.transits?.[blk.uid];
        const acc = ctx.access?.(blk.uid) || {};
        const timed = t && TIMED_MODES.includes(t.mode);
        if (timed && t.depTime) {
          const dep = toMin(t.depTime);
          let arr = toMin(t.arrTime);
          if (arr == null) arr = dep + (t.minutes || 0);
          if (arr < dep) arr += 1440;
          const leaveBy = dep - BUFFER[t.mode] - (acc.in ?? 0);
          Object.assign(info, { leaveBy, dep, arr });
          if (b === 0) {
            cursor = leaveBy; // 전날 숙소 등에서 이 시각에 떠난다
          } else if (prevInfo) {
            prevInfo.until = leaveBy;
            prevInfo.slack = leaveBy - cursor;
            if (cursor > leaveBy) info.miss = cursor - leaveBy; // 앞 일정이 길어 놓칠 수 있다
          }
          cursor = arr + (acc.out ?? 0);
        } else if (t) {
          const ride = t.minutes ?? ctx.gapMinutes?.(blk.uid) ?? 0;
          const extra = timed ? (acc.in ?? 0) + BUFFER[t.mode] + (acc.out ?? 0) : 0;
          info.transitMinutes = ride + extra;
          info.estimated = t.minutes == null;
          cursor += info.transitMinutes;
        } else {
          info.transitMinutes = ctx.gapMinutes?.(blk.uid) ?? 0;
          info.estimated = true;
          cursor += info.transitMinutes;
        }
      }
      info.start = cursor;
      if (first == null) first = cursor;
      blk.items.forEach((it, i) => {
        if (i > 0) cursor += ctx.legMinutes?.(it.uid) ?? 0;
        let arrive = cursor;
        let wait = 0;
        let late = 0;
        const fixed = toMin(it.visitTime);
        if (fixed != null) {
          if (fixed > cursor) { wait = fixed - cursor; arrive = fixed; } else if (fixed < cursor) late = cursor - fixed;
        }
        const lastOfDay = b === bs.length - 1 && i === blk.items.length - 1;
        const stay = stayOf(it, lastOfDay);
        const night = lastOfDay && Number(it.contentTypeId) === HOTEL;
        items[it.uid] = { arrive, depart: arrive + stay, stay, wait, late, night, fixed: fixed != null };
        cursor = arrive + stay;
      });
      info.end = cursor;
      blocks[blk.uid] = info;
      prevInfo = info;
    });
    dayOut.push({ start: first ?? dayStart, end: cursor });
  });
  return { items, blocks, days: dayOut };
}
