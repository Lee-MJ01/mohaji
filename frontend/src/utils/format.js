/** 날짜·금액 표시 (기존 common.js 에서 옮김) */
export const fmtDate = (s) => (s ? String(s).slice(0, 10).replaceAll('-', '.') : '');   // 2026.11.24
export const fmtShort = (s) => (s ? String(s).slice(5, 10).replace('-', '.') : '');     // 11.24

export function fmtRelative(s, now = Date.now()) {
  const d = (now - new Date(s)) / 60000;
  if (d < 60) return `${Math.max(1, Math.floor(d))}분 전`;
  if (d < 1440) return `${Math.floor(d / 60)}시간 전`;
  if (d < 2880) return '어제';
  return fmtDate(s);
}

export const won = (n) => '₩' + Number(n || 0).toLocaleString();

export function areaText(a) {
  return [a.sidoName, a.gugunName].filter(Boolean).join(' ');
}
