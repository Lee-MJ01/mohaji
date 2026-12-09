/** 멤버 아바타 표시 유틸 : 2글자 이니셜과 고유 색상 배지 (같은 성·접두사 구분) */

const PALETTE = [
  '#ffc93c', // 머스터드
  '#8ecae6', // 스카이
  '#ff9f8f', // 코랄
  '#95d5b2', // 민트
  '#d8b4fe', // 라벤더
  '#fde68a', // 레몬
  '#93c5fd', // 소프트 블루
  '#fda4af', // 로즈
];

const HANGUL_RE = /^[가-힣]+$/;

/** 이름에서 2글자 이니셜을 뽑는다 (예: 김철수→철수, 테스터1→테1, 테스트유저A→테A, John Doe→JD) */
export function avatarLabel(name) {
  const raw = String(name || '').trim();
  if (!raw) return '?';
  const parts = raw.split(/\s+/).filter(Boolean);
  if (parts.length >= 2) {
    return (parts[0][0] + parts[1][0]).toUpperCase();
  }
  if (raw.length <= 2) return raw;
  // 3글자 한글 이름(성+이름 2자)은 이름으로 구분한다
  if (raw.length === 3 && HANGUL_RE.test(raw)) return raw.slice(1, 3);
  // 끝에 숫자·영문이 붙은 아이디/별명(테스터1, 유저A)은 앞 글자 + 끝 글자로 구분한다
  if (/\d$/.test(raw) || /^[가-힣].*[A-Za-z]$/.test(raw)) return (raw[0] + raw[raw.length - 1]).toUpperCase();
  return raw.slice(0, 2);
}

/** userId(없으면 이름) 기준으로 일관된 파스텔 배경색을 돌려준다 */
export function avatarColor(key) {
  const s = String(key || '');
  let h = 0;
  for (let i = 0; i < s.length; i += 1) {
    h = (h * 31 + s.charCodeAt(i)) | 0;
  }
  return PALETTE[Math.abs(h) % PALETTE.length];
}
