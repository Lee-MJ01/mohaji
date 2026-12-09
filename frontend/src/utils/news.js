/** 글자·숫자만 남겨 비교용으로 만든다 (공백·기호·대소문자 차이 무시) */
const squash = (s) => String(s || '').toLowerCase().replace(/[^0-9a-z가-힣]/g, '');

/**
 * 뉴스 요약이 "제목 - 언론사" 를 그대로 되풀이한 것이면 빈 문자열을 돌려준다 (카드에 같은 문장이 두 번 나오지 않게).
 * 제목 + 언론사 말고 덧붙은 내용이 거의 없을 때를 되풀이로 본다.
 */
export function newsSummary(n) {
  const summary = String(n?.summary || '').trim();
  if (!summary) return '';
  const title = squash(n.title);
  const rest = squash(summary);
  if (!title) return summary;
  if (rest === title || title.includes(rest)) return '';
  if (rest.includes(title)) {
    const extra = rest.replace(title, '').replace(squash(n.source), '');
    if (extra.length <= 6) return '';
  }
  return summary;
}
