/** 밸런스 게임 답 배열 ↔ 서버 문자열 ('A'·'B'·'-') */
export const toAnswerString = (answers, count) =>
  Array.from({ length: count }, (_, i) => (answers[i] === 'A' || answers[i] === 'B' ? answers[i] : '-')).join('');

export const fromAnswerString = (s = '') => [...s].map((c) => (c === '-' ? '-' : c));

/** 고른 답 수 ('상관없어요'는 빼고) */
export const pickedCount = (answers) => answers.filter((a) => a === 'A' || a === 'B').length;

/**
 * 축 막대 위치 : -100 ~ 100 → 0 ~ 100 (%), 왼쪽 끝이 0.
 * 한쪽으로 얼마나 기울었는지 글 : 0 이면 '반반', 75 미만(한 문제만) '조금', 그 이상 '확실히'
 */
export const barPercent = (score) => Math.round((Math.max(-100, Math.min(100, score)) + 100) / 2);
export function leanText(axis, score) {
  if (!score) return '반반';
  const side = score > 0 ? axis.right : axis.left;
  return `${Math.abs(score) < 75 ? '조금' : '확실히'} ${side}`;
}
