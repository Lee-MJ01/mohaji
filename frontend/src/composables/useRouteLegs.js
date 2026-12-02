import { onBeforeUnmount, reactive, ref } from 'vue';
import { routesApi } from '@/api/routes';
import { estimateLeg } from '@/utils/route';

const BATCH = 40; // 서버 한 번 요청 상한

/**
 * 구간 이동 시간 · 경로선. 화면은 먼저 추정값을 보여 주고(get), refresh(legs) 가
 * 300ms 디바운스 뒤 아직 모르는 구간만 서버에 묻는다. 새 요청이 오면 이전 요청은 취소해
 * 늦게 도착한 응답이 최신 결과를 덮지 않게 한다. enabled() 가 false(비로그인)면 서버에 묻지 않는다. 결과는 구간 키(수단 + 좌표)로 계속 보관.
 */
export function useRouteLegs({ delay = 300, onUpdate, enabled = () => true } = {}) {
  const results = reactive(new Map());
  const live = ref(null); // null = 아직 모름, false = 서버에 키가 없음(추정값)
  const loading = ref(false);
  let timer = null;
  let controller = null;

  const get = (leg) => results.get(leg.key) || estimateLeg(leg);

  async function fetchMissing(legs) {
    if (!enabled()) { live.value = false; return; } // 비로그인 : 서버(401)에 묻지 않고 직선거리 추정값만
    const seen = new Set();
    const missing = legs.filter((l) => !results.has(l.key) && !seen.has(l.key) && seen.add(l.key));
    if (!missing.length) return;
    controller?.abort();
    const ctl = new AbortController();
    controller = ctl;
    loading.value = true;
    try {
      for (let i = 0; i < missing.length; i += BATCH) {
        const part = missing.slice(i, i + BATCH);
        const res = await routesApi.legs(part, { signal: ctl.signal });
        if (ctl.signal.aborted) return;
        live.value = res.live;
        part.forEach((l, j) => results.set(l.key, res.legs[j]));
        onUpdate?.();
      }
    } catch (e) {
      if (!ctl.signal.aborted && e?.code !== 'ERR_CANCELED') console.warn('구간 계산 실패', e); // 추정값으로 계속 보여 준다
    } finally {
      if (controller === ctl) { loading.value = false; controller = null; }
    }
  }

  /** 디바운스 후 모르는 구간만 서버에 묻는다. now=true 면 바로 */
  function refresh(legs, now = false) {
    clearTimeout(timer);
    if (now) { fetchMissing(legs); return; }
    timer = setTimeout(() => fetchMissing(legs), delay);
  }

  onBeforeUnmount(() => { clearTimeout(timer); controller?.abort(); });

  return { get, refresh, live, loading, results };
}
