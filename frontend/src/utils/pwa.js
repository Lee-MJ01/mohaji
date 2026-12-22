/**
 * PWA 서비스 워커 등록 및 오프라인 내 계획 캐시 관리 (F9 · D5).
 */

export const PLAN_API_CACHE = 'enjoytrip-plan-api-v2';

/** 서비스 워커 지원 브라우저에서만 /sw.js 등록 (테스트 환경에서는 생략) */
export function registerServiceWorker() {
  if (typeof window === 'undefined' || typeof navigator === 'undefined') return;
  if (!('serviceWorker' in navigator)) return;
  if (import.meta.env?.MODE === 'test') return;
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {
      // 개발 환경·HTTP 제약 등으로 등록 실패해도 앱 동작에는 영향 없음
    });
  }, { once: true });
}

/** 로그아웃 시 기기에 남은 내 계획 오프라인 캐시를 비운다 */
export async function clearOfflinePlanCache() {
  try {
    if (typeof navigator !== 'undefined' && navigator.serviceWorker?.controller) {
      navigator.serviceWorker.controller.postMessage({ type: 'CLEAR_PLAN_CACHE' });
    }
  } catch { /* 무시 */ }
  try {
    if (typeof caches !== 'undefined') {
      await caches.delete(PLAN_API_CACHE);
      if (typeof caches.keys === 'function') {
        const keys = await caches.keys();
        await Promise.all(
          keys
            .filter((k) => k !== PLAN_API_CACHE && k.startsWith('enjoytrip-plan-api-'))
            .map((k) => caches.delete(k)),
        );
      }
    }
  } catch { /* 무시 */ }
}

/** 해당 내 계획이 오프라인 열람용으로 캐시되어 있는지 확인 */
export async function isPlanCachedOffline(planId) {
  if (!planId || typeof caches === 'undefined') return false;
  try {
    const cache = await caches.open(PLAN_API_CACHE);
    const match = await cache.match(`/api/plans/${planId}`);
    return !!match;
  } catch {
    return false;
  }
}
