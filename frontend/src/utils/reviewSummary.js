import { attractionsApi } from '@/api/attractions';

// 장소 후기 요약({ count, avg }) 일괄 조회 + 잠깐 캐시 : 지도 팝업·목록 카드·장소 미리보기가 같이 쓴다
const TTL_MS = 60 * 1000;
const cache = new Map(); // no -> { at, value: { count, avg } | null }

/** nos 의 후기 요약을 { [no]: { count, avg } } 로 돌려준다 (후기 없는 곳은 빠짐). 실패하면 있는 것만 조용히 돌려준다 */
export async function loadReviewSummary(nos, now = Date.now()) {
  const wanted = [...new Set((nos || []).map(Number).filter((n) => Number.isFinite(n) && n > 0))].slice(0, 100);
  const missing = wanted.filter((n) => !cache.has(n) || now - cache.get(n).at > TTL_MS);
  if (missing.length) {
    try {
      const res = (await attractionsApi.reviewSummary?.(missing)) || {};
      missing.forEach((n) => cache.set(n, { at: now, value: res[n] || null }));
    } catch {
      /* 후기 요약은 덤이라 실패해도 화면을 막지 않는다 */
    }
  }
  const out = {};
  wanted.forEach((n) => { const v = cache.get(n)?.value; if (v) out[n] = v; });
  return out;
}

/** "★4.3 · 후기 5개" (별점이 없으면 "후기 5개", 후기가 없으면 빈 문자열) */
export function reviewLabel(summary) {
  if (!summary || !summary.count) return '';
  const star = summary.avg != null ? `★${Number(summary.avg).toFixed(1)} · ` : '';
  return `${star}후기 ${summary.count}개`;
}

/** 테스트용 */
export function clearReviewSummaryCache() { cache.clear(); }
