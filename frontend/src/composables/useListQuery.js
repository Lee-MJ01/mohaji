import { computed, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

/**
 * 목록 화면의 검색 조건을 라우트 쿼리(?page=&key=&word=...)와 동기화한다.
 * 조건을 바꾸면 router.push 라서 뒤로가기 시 이전 검색 상태가 그대로 돌아온다.
 * defaults 의 값이 숫자면 숫자로, 아니면 문자열로 읽는다. 기본값과 같은 항목은 주소에 싣지 않는다.
 */
const STORAGE_PREFIX = 'mohaji.list:';

/** 목록에서 마지막으로 본 주소(검색어·필터 포함). 없으면 basePath */
export function lastListUrl(basePath) {
  try {
    const saved = sessionStorage.getItem(STORAGE_PREFIX + basePath);
    if (saved && (saved === basePath || saved.startsWith(basePath + '?'))) return saved;
  } catch { /* 무시 */ }
  return basePath;
}

export function useListQuery(defaults) {
  const route = useRoute();
  const router = useRouter();

  // 상세의 '목록으로'가 직전 검색 조건으로 돌아가도록 이 목록의 마지막 주소를 기억한다
  const listPath = route.path;
  watch(() => route.fullPath, (full) => {
    if (route.path !== listPath) return;
    try { sessionStorage.setItem(STORAGE_PREFIX + listPath, full); } catch { /* 저장소를 못 쓰면 기본 목록으로 */ }
  }, { immediate: true });

  const query = computed(() => {
    const out = {};
    for (const key of Object.keys(defaults)) {
      const raw = route.query[key];
      if (raw === undefined || Array.isArray(raw)) out[key] = defaults[key];
      else out[key] = typeof defaults[key] === 'number' ? (Number(raw) || defaults[key]) : String(raw);
    }
    return out;
  });

  function apply(patch, { replace = false } = {}) {
    const next = { ...query.value, ...patch };
    const q = {};
    for (const key of Object.keys(defaults)) {
      if (next[key] !== defaults[key] && next[key] !== '') q[key] = String(next[key]);
    }
    return router[replace ? 'replace' : 'push']({ query: q });
  }

  return { query, apply };
}
