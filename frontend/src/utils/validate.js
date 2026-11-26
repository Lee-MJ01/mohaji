/** 회원 입력 검사 규칙 (기존 member.js 와 같은 규칙) */
export const ID_RULE = /^[a-z0-9]{4,20}$/;
const EMAIL_ID_RULE = /^[A-Za-z0-9._%+-]+$/;
const DOMAIN_RULE = /^[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;

export const validEmail = (emailId, domain) => EMAIL_ID_RULE.test(emailId) && DOMAIN_RULE.test(domain);

/**
 * 비밀번호 + 확인 검사. required=false 면 둘 다 비었을 때 통과(메시지 없음)
 * @returns {{ ok: boolean, message: string }}
 */
export function validPassword(pw, pw2, required) {
  if (!required && !pw && !pw2) return { ok: true, message: '' };
  if (pw.length < 8) return { ok: false, message: '비밀번호는 8자 이상이어야 해요.' };
  if (pw !== pw2) return { ok: false, message: '비밀번호가 서로 달라요.' };
  return { ok: true, message: '비밀번호가 일치해요.' };
}
