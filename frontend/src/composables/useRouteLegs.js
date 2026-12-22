import { onBeforeUnmount, reactive, ref } from 'vue';
import { routesApi } from '@/api/routes';
import { estimateLeg } from '@/utils/route';

const BATCH = 40; // 서버 한 번 요청 상한
/** 키가 있는데 추정값이 온 구간(카카오 일시 실패)을 다시 물어보는 간격과 횟수 */
export const RETRY_MS = 20000;
export const MAX_RETRY = 3;

/**
 * 구간 이동 시간 · 경로선. 화면은 먼저 추정값을 보여 주고(get), refresh(legs) 가
 * 300ms 디바운스 뒤 아직 모르는 구간만 서버에 묻는다. 새 요청이 오면 이전 요청은 취소해
 * 늦게 도착한 응답이 최신 결과를 덮지 않게 한다. enabled() 가 false(비로그인)면 서버에 묻지 않는다. 결과는 구간 키(수단 + 좌표)로 계속 보관.
 * 서버에 키가 있는데(live) 추정값이 온 구간은 카카오가 잠깐 실패한 것이라 RETRY_MS 뒤 MAX_RETRY 번까지 다시 묻는다.
 */
export function useRouteLegs({ delay = 300, onUpdate, enabled = () => true } = {}) {
  const results = reactive(new Map());
  const live = ref(null); // null = 아직 모름, false = 서버에 키가 없음(추정값)
  const loading = ref(false);
  const tries = new Map(); // 구간 키 → 추정값을 받은 횟수
  let timer = null;
  let retryTimer = null;
  let controller = null;
  let lastLegs = [];

  const get = (leg) => results.get(leg.key) || estimateLeg(leg);

  /** 아직 모르거나, 키가 있는데 추정값이라 다시 물어볼 구간 */
  const needs = (l) => {
    const r = results.get(l.key);
    return !r || (r.estimated && live.value === true && (tries.get(l.key) || 0) < MAX_RETRY);
  };

  function scheduleRetry() {
    clearTimeout(retryTimer);
    if (live.value === true && lastLegs.some((l) => results.get(l.key)?.estimated && needs(l))) {
      retryTimer = setTimeout(() => fetchMissing(lastLegs), RETRY_MS);
    }
  }

  async function fetchMissing(legs) {
    if (!enabled()) { live.value = false; return; } // 비로그인 : 서버(401)에 묻지 않고 직선거리 추정값만
    lastLegs = legs;
    const seen = new Set();
    const missing = legs.filter((l) => needs(l) && !seen.has(l.key) && seen.add(l.key));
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
        part.forEach((l, j) => {
          const r = res.legs[j];
          if (r?.estimated && res.live) tries.set(l.key, (tries.get(l.key) || 0) + 1);
          else tries.delete(l.key);
          results.set(l.key, r);
        });
        onUpdate?.();
      }
    } catch (e) {
      if (!ctl.signal.aborted && e?.code !== 'ERR_CANCELED' && e?.status !== 429) {
        console.warn('구간 계산 실패', e); // 추정값으로 계속 보여 준다
      }
    } finally {
      if (controller === ctl) { loading.value = false; controller = null; }
      if (!ctl.signal.aborted) scheduleRetry();
    }
  }

  /** 디바운스 후 모르는 구간만 서버에 묻는다. now=true 면 바로 */
  function refresh(legs, now = false) {
    clearTimeout(timer);
    if (now) { fetchMissing(legs); return; }
    timer = setTimeout(() => fetchMissing(legs), delay);
  }

  /** 이 구간들의 서버 결과가 다 올 때까지 기다린다 (비로그인·실패·지연이면 maxMs 뒤 추정값인 채로 끝낸다) */
  async function settled(legs, maxMs = 4000) {
    const until = Date.now() + maxMs;
    while (enabled() && live.value !== false && legs.some((l) => !results.has(l.key)) && Date.now() < until) {
      await new Promise((r) => { setTimeout(r, 50); });
    }
  }

  onBeforeUnmount(() => { clearTimeout(timer); clearTimeout(retryTimer); controller?.abort(); });

  return { get, refresh, settled, live, loading, results };
}
