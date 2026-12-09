// 관광지 영업시간·휴무일·브레이크타임 경고 계산 유틸 (F4·D6)

export const WEEK_CODES = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'];

/** "YYYY-MM-DD" → 'SUN'..'SAT' (타임존 오차 없이 로컬 날짜로 계산) */
export function weekdayCode(dateStr) {
  if (!dateStr || typeof dateStr !== 'string') return null;
  const m = dateStr.slice(0, 10).match(/^(\d{4})-(\d{2})-(\d{2})$/);
  if (!m) return null;
  const dt = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  if (Number.isNaN(dt.getTime())) return null;
  return WEEK_CODES[dt.getDay()];
}

/** "15:00~17:00" → { start: 900, end: 1020 } */
export function parseBreakRange(breakTime) {
  if (!breakTime || typeof breakTime !== 'string') return null;
  const m = breakTime.match(/(\d{1,2}):(\d{2})\s*[~\-–—]\s*(\d{1,2}):(\d{2})/);
  if (!m) return null;
  const start = Number(m[1]) * 60 + Number(m[2]);
  const end = Number(m[3]) * 60 + Number(m[4]);
  if (Number.isNaN(start) || Number.isNaN(end) || start >= end) return null;
  return { start, end };
}

const EMPTY_WARNING = Object.freeze({
  closedWarning: '',
  breakWarning: '',
  hasWarning: false,
  openHours: '',
  restDate: '',
  breakTime: '',
});

/**
 * 한 장소의 영업시간 정보와 일정 날짜·예상 방문 시각을 비교해 경고를 만든다.
 * 영업시간 정보가 없거나 비어 있으면 경고 없이 조용히 빈 결과를 돌려준다.
 */
export function checkHoursWarning(hours, dateStr, schedItem) {
  if (!hours || hours.available === false) return EMPTY_WARNING;

  const dayCode = weekdayCode(dateStr);
  const closedDays = Array.isArray(hours.closedDays) ? hours.closedDays : [];
  const closedWarning = dayCode && closedDays.includes(dayCode) ? '이 날 쉬는 날일 수 있어요' : '';

  let breakWarning = '';
  const br = parseBreakRange(hours.breakTime);
  if (br && schedItem && schedItem.arrive != null && !schedItem.night) {
    const arrive = Number(schedItem.arrive);
    const stay = Math.max(1, Number(schedItem.stay ?? 60));
    if (arrive >= 0 && arrive < 1440) {
      const depart = arrive + stay;
      if (arrive < br.end && depart > br.start) {
        breakWarning = `브레이크타임(${hours.breakTime})과 겹칠 수 있어요`;
      }
    }
  }

  return {
    closedWarning,
    breakWarning,
    hasWarning: Boolean(closedWarning || breakWarning),
    openHours: hours.openHours || '',
    restDate: hours.restDate || '',
    breakTime: hours.breakTime || '',
  };
}
