// 저장된 요약은 빈 줄 뒤에 붙고, 모델이 답에 쓴 초안 번호는 본문 어디에나 있을 수 있다.
const DRAFT_TAG = /\[초안\s*[0-9a-f-]{8,36}\]/gi;
const DRAFT_LABEL = /초안\s*(번호|ID)\s*[:：]?\s*[0-9a-f-]{8,36}/gi;
// 화면은 마크다운을 그리지 않으므로 **굵게**·__굵게__·# 제목 기호는 글자만 남긴다.
const MD_BOLD = /\*\*(.+?)\*\*|__(.+?)__/g;
const MD_HEADING = /^#{1,6}\s+/gm;
const LEGACY_SUMMARY = /\n\n(?=\[초안 [0-9a-f-]{8,36}\](?:[ \t]|$))/gi;

// 문자열 id는 저장 요약의 식별자, null은 요약을 붙이지 않는 실시간 답변이다.
export function cleanAnswer(text, draftId) {
  const answer = text ?? '';
  let summaryIndex = -1;
  if (draftId) {
    summaryIndex = answer.lastIndexOf('\n\n[초안 ' + draftId + ']');
  } else if (draftId === undefined) {
    for (const match of answer.matchAll(LEGACY_SUMMARY)) summaryIndex = match.index;
  }
  const body = summaryIndex >= 0 ? answer.slice(0, summaryIndex) : answer;
  return body.replace(DRAFT_TAG, '').replace(DRAFT_LABEL, '')
    .replace(MD_BOLD, (_, a, b) => a ?? b).replace(MD_HEADING, '').trim();
}
