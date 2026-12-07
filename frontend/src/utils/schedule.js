/**
 * 하루 일정 계산 : 하루 시작 시각부터 [이동 → 머묾] 을 이어 붙여 장소마다 도착·출발 시각을 잡는다.
 * - 머무는 시간 : 장소에 직접 넣은 값(stayMinutes) → 유형별 기본값
 * - 방문 시각(visitTime) 은 "그 시각에 도착" 고정 : 일찍 도착하면 기다리고, 늦으면 late 로 알린다
 * - 시각이 정해진 교통편(열차·버스·항공) : 출발 시각에서 거꾸로 "숙소·장소에서 떠날 시각"(leaveBy) 을 구하고,
 *   앞 블록에 머물 수 있는 끝 시각(until)·여유(slack) 를 알려 준다. Day 첫 블록이면 그 시각에 하루를 시작한다
 * - Day 별 출발 시각(ctx.dayStarts[d]) 이 있으면 그날은 그 시각에 시작한다 (없으면 ctx.dayStart)
 * 시각은 모두 "그날 0시부터 분" 정수 (자정을 넘기면 1440 이상, 전날이면 음수)
 * - 출발지·귀가지(plan.withEndpoints 의 가짜 블록·장소)도 블록·장소로 계산된다. 출발지 가짜 블록 바로 뒤 편이 시각 있는 편이면
 *   Day 첫 블록처럼 그 편에 맞춰 출발지를 떠난다
 * ctx.dates(Day 별 "YYYY-MM-DD") 가 있으면 교통편 시각을 날짜까지 보고 그 Day 기준으로 바꾼다 —
 * 전날 밤 출발편(밤 버스·밤 열차)은 출발이 음수, 다음 날 도착은 1440 이상. 전날 출발이면 전날 마지막 블록에 until·slack 을 단다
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

const DAY_MS = 86400000;
/**
 * 교통편 시각("2026-12-01T23:30:00") 을 그 Day("2026-12-02") 0시 기준 분으로 — 전날이면 음수, 다음 날이면 1440 이상.
 * 날짜가 없으면(시각만 있거나 Day 날짜를 모르면) 그날 시각으로 본다
 */
export function minOn(t, dayIso) {
  const m = toMin(t);
  if (m == null || !dayIso) return m;
  const s = String(t);
  if (!/^\d{4}-\d{2}-\d{2}T/.test(s)) return m;
  const diff = Math.round((new Date(`${s.slice(0, 10)}T00:00:00`) - new Date(`${dayIso}T00:00:00`)) / DAY_MS);
  return diff * 1440 + m;
}

/** 분 → "07:05", 자정을 넘기면 "+1 01:10" */
export function fmtClock(min) {
  if (min == null) return '';
  const day = Math.floor(min / 1440);
  const m = ((min % 1440) + 1440) % 1440;
  const s = `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
  return day > 0 ? `+${day} ${s}` : day < 0 ? `전날 ${s}` : s;
}

/** 분 → 체류 시간 "1:30" (시:분, 0 이면 "0:00") */
export function fmtHm(min) {
  if (min == null || !Number.isFinite(Number(min))) return '';
  const m = Math.max(0, Math.round(Number(min)));
  return `${Math.floor(m / 60)}:${String(m % 60).padStart(2, '0')}`;
}
/**
 * 체류 시간 입력 → 분. "1:30"·"01:30"(시:분) · "90"(숫자만 = 분) · "1시간 30분"·"2시간"·"45분".
 * 못 읽거나 24시간을 넘으면 null
 */
export function parseHm(text) {
  const s = String(text ?? '').trim().replace(/\s+/g, '');
  if (!s) return null;
  let m = null;
  let r;
  if ((r = /^(\d{1,2}):([0-5]?\d)$/.exec(s))) m = Number(r[1]) * 60 + Number(r[2]);
  else if ((r = /^(\d{1,4})$/.exec(s))) m = Number(r[1]);
  else if ((r = /^(?:(\d{1,2})시간)?(?:(\d{1,4})분)?$/.exec(s)) && (r[1] || r[2])) m = Number(r[1] || 0) * 60 + Number(r[2] || 0);
  return m != null && m <= 1440 ? m : null;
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
 * @param ctx   { dayStart: "09:00", dayStarts: Day 별 "HH:mm"|null (선택), dates: Day 별 "YYYY-MM-DD"(선택), links: prevBlock() 결과[d][b], transits: { 블록 uid → 교통편 },
 *                legMinutes(itemUid) → 앞 장소에서 오는 구간(분)|null,
 *                access(blockUid) → { in: 앞 장소→출발역(분)|null, out: 도착역→첫 장소(분)|null },
 *                gapMinutes(blockUid) → 교통편을 안 골랐을 때 지역 사이 추정(분) }
 * @returns { items: { uid → { arrive, depart, stay, wait, late, night, fixed } },
 *            blocks: { uid → { start, end, leaveBy, dep, arr, until, slack, miss, transitMinutes, estimated } },
 *            days: [{ start, end }] }
 */
export function buildSchedule(days, ctx) {
  const dayStart = toMin(ctx.dayStart) ?? 9 * 60;
  const items = {};
  const blocks = {};
  const dayOut = [];
  const lastInfo = []; // Day 별 마지막 블록 일정 (전날 밤 출발편이 전날 일정에 until 을 단다)
  const overnight = []; // { d, uid, leaveBy<0 }

  days.forEach((bs, d) => {
    const dayIso = ctx.dates?.[d];
    const ownStart = toMin(ctx.dayStarts?.[d]);
    let cursor = ownStart ?? dayStart;
    let first = null;
    let prevInfo = null; // 같은 Day 앞 블록 (until·slack 을 채운다)
    bs.forEach((blk, b) => {
      const link = ctx.links?.[d]?.[b] || {};
      const info = {};
      if (link.prev && !link.same) {
        const t = ctx.transits?.[blk.uid];
        const acc = ctx.access?.(blk.uid) || {};
        const timed = t && TIMED_MODES.includes(t.mode);
        // 출발·도착 날짜가 이 Day 와 맞지 않는 편(계획 날짜를 바꿨거나 블록을 옮김)은 시각을 믿지 않고 소요 시간만 더한다
        const dateOk = !timed || !t.depTime || !dayIso || !/^\d{4}-\d{2}-\d{2}T/.test(String(t.depTime))
          || String(t.depTime).slice(0, 10) === dayIso || String(t.arrTime || t.depTime).slice(0, 10) === dayIso;
        if (!dateOk) info.dateMismatch = true;
        if (timed && t.depTime && dateOk) {
          const dep = minOn(t.depTime, dayIso);
          let arr = minOn(t.arrTime, dayIso);
          if (arr == null) arr = dep + (t.minutes || 0);
          if (arr < dep) arr += 1440; // 날짜 없이 시각만 있을 때 자정을 넘긴 도착
          const leaveBy = dep - BUFFER[t.mode] - (acc.in ?? 0);
          Object.assign(info, { leaveBy, dep, arr });
          // 출발지(가짜 블록)에서 바로 타는 편 : Day 첫 블록처럼 그 시각에 집을 나선다 (출발지 시각을 당기거나 미룬다)
          const fromOrigin = b === 1 && bs[0].endpoint === 'ORIGIN' && prevInfo;
          if (fromOrigin && ownStart == null) {
            const o = bs[0];
            o.items.forEach((it) => { items[it.uid] = { ...items[it.uid], arrive: leaveBy, depart: leaveBy }; });
            Object.assign(prevInfo, { start: leaveBy, end: leaveBy });
            first = leaveBy;
          } else if (fromOrigin) {
            prevInfo.until = leaveBy;
            prevInfo.slack = leaveBy - cursor;
            if (cursor > leaveBy) info.miss = cursor - leaveBy;
          } else if (b === 0) {
            if (leaveBy < 0) { info.overnight = true; overnight.push({ d, uid: blk.uid, leaveBy }); } // 전날 밤에 떠남
            else if (ownStart != null && ownStart > leaveBy) info.miss = ownStart - leaveBy; // 직접 정한 출발이 이 편에 늦다
          } else if (prevInfo) {
            prevInfo.until = leaveBy;
            prevInfo.slack = leaveBy - cursor;
            if (cursor > leaveBy) info.miss = cursor - leaveBy; // 앞 일정이 길어 놓칠 수 있다
          }
          cursor = arr + (acc.out ?? 0);
        } else if (t) {
          const ride = t.minutes ?? (t.depTime && t.arrTime ? Math.max(0, minOn(t.arrTime, String(t.depTime).slice(0, 10)) - toMin(t.depTime)) : null)
            ?? ctx.gapMinutes?.(blk.uid) ?? 0;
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
    lastInfo[d] = prevInfo;
    dayOut.push({ start: first ?? ownStart ?? dayStart, end: cursor, own: ownStart != null });
  });
  // 전날 밤 출발편 : 앞 Day(비어 있으면 그 앞) 마지막 블록이 그 시각까지 머물 수 있다
  overnight.forEach(({ d, uid, leaveBy }) => {
    for (let p = d - 1; p >= 0; p--) {
      const prev = lastInfo[p];
      if (!prev) continue;
      const until = leaveBy + 1440 * (d - p); // 그 Day 0시 기준
      prev.until = until;
      prev.slack = until - prev.end;
      if (prev.slack < 0) blocks[uid].miss = -prev.slack;
      break;
    }
  });
  return { items, blocks, days: dayOut };
}
