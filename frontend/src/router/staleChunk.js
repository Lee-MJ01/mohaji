const KEY = 'mohaji-chunk-reload';
const RETRY_MS = 10000;
// 순서대로 Chrome, Firefox, Safari, Vite(CSS)
const CHUNK_ERROR = /Failed to fetch dynamically imported module|error loading dynamically imported module|Importing a module script failed|Unable to preload CSS/i;

/**
 * 새 버전을 배포하면 열려 있던 탭이 옛 화면 파일을 찾지 못해 메뉴가 눌리지 않는다.
 * 가려던 주소로 새로고침해 새 버전을 받는다. 방금 새로고침했는데도 실패하면 안내만 한다(무한 새로고침 방지).
 */
export function installStaleChunkReload(router, { notify, load = (url) => window.location.assign(url), now = Date.now } = {}) {
  router.onError((error, to) => {
    if (!CHUNK_ERROR.test(error?.message || '')) return;
    let last = 0;
    let stored = false;
    try {
      last = Number(sessionStorage.getItem(KEY)) || 0;
      sessionStorage.setItem(KEY, String(now()));
      stored = true;
    } catch { /* 저장소를 못 쓰면 반복을 막을 수 없어 새로고침하지 않는다 */ }
    if (stored && navigator.onLine !== false && now() - last > RETRY_MS) load(router.resolve(to.fullPath).href);
    else notify?.('화면을 불러오지 못했어요. 인터넷 연결을 확인하고 새로고침해 주세요.');
  });
}
