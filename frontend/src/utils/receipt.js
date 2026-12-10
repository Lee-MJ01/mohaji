/* 정산 탭 영수증 올리기 보조 함수 */

export const RECEIPT_MAX_BYTES = 5 * 1024 * 1024;

/** 올릴 수 있는 사진인지 확인 → 안 되면 사용자에게 보일 문구, 되면 '' */
export function receiptFileProblem(file) {
  if (!file) return '영수증 사진을 골라 주세요.';
  if (!String(file.type || '').startsWith('image/')) return '사진 파일(JPG, PNG 등)만 올릴 수 있어요.';
  if (file.size > RECEIPT_MAX_BYTES) return '사진이 너무 커요. 5MB 이하로 올려 주세요.';
  return '';
}

/**
 * 영수증 읽기 결과를 폼 값으로 옮긴다. 채운 칸 이름 목록을 돌려준다(강조 표시용).
 * 못 읽은 칸(null)은 건드리지 않는다.
 */
export function applyReceiptResult(form, result) {
  const filled = [];
  if (!result || !result.aiRead) return filled;
  if (result.title) { form.title = String(result.title).slice(0, 80); filled.push('title'); }
  if (result.amount) { form.amount = String(result.amount); filled.push('amount'); }
  if (result.spentDate) { form.spentDate = String(result.spentDate).slice(0, 10); filled.push('date'); }
  if (result.category) { form.category = result.category; filled.push('category'); }
  return filled;
}

/** 품목 합계와 금액을 견줘 안내 문구를 만든다 (같으면 '') */
export function itemsGapNote(items, amount) {
  if (!items || !items.length || !amount) return '';
  const sum = items.reduce((acc, i) => acc + (Number(i.amount) || 0), 0);
  const diff = amount - sum;
  if (diff === 0) return '';
  return `품목을 더한 금액(${sum.toLocaleString('ko-KR')}원)과 ${Math.abs(diff).toLocaleString('ko-KR')}원 차이 나요. 부가세·봉사료 때문일 수 있어요. 영수증의 합계 금액으로 채웠어요.`;
}
