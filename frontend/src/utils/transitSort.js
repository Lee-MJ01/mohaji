import { addDays } from './plan';
import { minOn, toMin } from './schedule';

const HHMM_RE = /^([01]\d|2[0-3]):([0-5]\d)$/;

/**
 * 시간표 편 목록을 원하는 출발 시각(wantHHmm)에 가까운 순으로 정렬한다.
 * - 원하는 시각 이후(같은 시각 포함) 편을 가까운 순으로 먼저 배치한다.
 * - 원하는 시각 이전 편은 그 뒤에 가까운 순으로 배치한다.
 * - ISO 날짜가 섞여 자정을 넘기는 편(다음 날 새벽)은 기준일 대비 분으로 계산해 이후 편으로 다룬다.
 */
export function sortByWant(options, wantHHmm) {
  if (!Array.isArray(options) || options.length === 0) return [];
  const want = toMin(wantHHmm);
  if (want == null) return options.slice();

  // ISO 날짜가 있는 편 중 가장 이른 날짜를 기준일로 삼아 자정 넘김(+1일)을 반영한다
  const dates = options
    .map((o) => (typeof o?.depTime === 'string' && /^\d{4}-\d{2}-\d{2}T/.test(o.depTime) ? o.depTime.slice(0, 10) : null))
    .filter(Boolean)
    .sort();
  const baseDate = dates[0] || null;

  const decorated = options.map((opt, index) => {
    const dep = baseDate ? minOn(opt?.depTime, baseDate) : toMin(opt?.depTime);
    if (dep == null) {
      return { opt, index, group: 2, dist: Infinity };
    }
    const diff = dep - want;
    if (diff >= 0) {
      return { opt, index, group: 0, dist: diff };
    }
    return { opt, index, group: 1, dist: -diff };
  });

  decorated.sort((a, b) => a.group - b.group || a.dist - b.dist || a.index - b.index);
  return decorated.map((x) => x.opt);
}

/**
 * 직접 입력한 교통편 값을 기존 transit 스냅샷(choose 결과)과 같은 모양으로 만든다.
 * 도착 시각이 출발 시각보다 이르면 자정을 넘긴 다음 날 도착(+24시간)으로 계산한다.
 */
export function buildManualTransit({
  mode,
  fromKey,
  toKey,
  date,
  fromId = null,
  toId = null,
  fromName = '',
  toName = '',
  depTime = '',
  arrTime = '',
  fare = null,
  carrier = '',
} = {}) {
  const clean = (v, max = 50) => {
    const s = String(v ?? '').trim();
    return s ? s.slice(0, max) : null;
  };
  const depHm = typeof depTime === 'string' && HHMM_RE.test(depTime.trim()) ? depTime.trim() : null;
  const arrHm = typeof arrTime === 'string' && HHMM_RE.test(arrTime.trim()) ? arrTime.trim() : null;
  const isoDate = typeof date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(date.trim()) ? date.trim() : null;

  let depIso = null;
  let arrIso = null;
  let minutes = null;

  if (depHm) {
    depIso = isoDate ? `${isoDate}T${depHm}:00` : null;
  }
  if (arrHm) {
    let arrDate = isoDate;
    if (depHm) {
      const depMin = toMin(depHm);
      const arrMin = toMin(arrHm);
      if (arrMin < depMin) {
        minutes = arrMin + 1440 - depMin;
        if (isoDate) arrDate = addDays(isoDate, 1);
      } else {
        minutes = arrMin - depMin;
      }
    }
    arrIso = arrDate ? `${arrDate}T${arrHm}:00` : null;
  }

  let parsedFare = null;
  if (fare !== '' && fare != null) {
    const n = Number(fare);
    if (Number.isFinite(n) && n >= 0) {
      parsedFare = Math.round(n);
    }
  }

  return {
    mode,
    fromKey,
    toKey,
    fromId: fromId || null,
    toId: toId || null,
    fromName: clean(fromName, 50),
    toName: clean(toName, 50),
    carrier: clean(carrier, 50),
    vehicleNo: null,
    depTime: depIso,
    arrTime: arrIso,
    minutes,
    fare: parsedFare,
  };
}
