import http from './http';

let cachedPromise = null;

/** 브라우저에서 쓸 공개 설정을 한 번만 불러온다 (키가 없으면 { kakaoJsKey: null }) */
export const configApi = {
  publicConfig(force = false) {
    if (!force && cachedPromise) return cachedPromise;
    cachedPromise = http.get('/config/public')
      .then((r) => r.data || { kakaoJsKey: null })
      .catch(() => ({ kakaoJsKey: null }));
    return cachedPromise;
  },
  resetCache() {
    cachedPromise = null;
  },
};
