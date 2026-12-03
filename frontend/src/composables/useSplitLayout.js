import { computed, onBeforeUnmount, onMounted, ref } from 'vue';

/**
 * 계획 편집기 좌우 비율 (데스크톱) : 계획 목록 폭을 % 로 기억한다. null = 기본(420px), 0 = 지도 크게(목록 접음).
 * 프리셋(계획 크게·반반·지도 크게) + 경계 끌기. 이 기기에 기억 (localStorage, 실패해도 동작).
 * 목록이 넓어지면(wide) Day 를 가로로 나란히 보여 준다 — 판단은 실제 폭으로 (ResizeObserver).
 */
const KEY = 'enjoytrip.plan.sideW';
export const PRESETS = { plan: 66, half: 50, map: 0 };
const WIDE_PX = 720;   // 이 폭부터 Day 를 가로로 나란히
const COLLAPSE_PX = 200; // 이보다 좁게 끌면 접는다

function read() {
  try {
    const v = localStorage.getItem(KEY);
    if (v == null || v === '') return null;
    const n = Number(v);
    return Number.isFinite(n) && n >= 0 && n <= 90 ? n : null;
  } catch {
    return null;
  }
}
function write(v) {
  try {
    if (v == null) localStorage.removeItem(KEY);
    else localStorage.setItem(KEY, String(v));
  } catch { /* 저장 못 해도 동작 */ }
}

export function useSplitLayout(containerRef, sideRef, { onResize } = {}) {
  const sideW = ref(read());
  const sidePx = ref(0);
  const dragging = ref(false);

  const mode = computed(() => {
    if (sideW.value == null) return 'default';
    return Object.keys(PRESETS).find((k) => PRESETS[k] === sideW.value) || 'custom';
  });
  const collapsed = computed(() => sideW.value === 0);
  const wide = computed(() => !collapsed.value && sidePx.value >= WIDE_PX);
  const style = computed(() => (sideW.value ? { '--side-w': `${sideW.value}%` } : {}));

  /** 프리셋 : 이미 그 모드면 기본으로 */
  function setMode(m) {
    sideW.value = mode.value === m ? null : PRESETS[m];
    write(sideW.value);
  }
  function reset() { sideW.value = null; write(null); }

  let rect = null;
  function onMove(e) {
    if (!rect) return;
    const x = e.clientX - rect.left;
    sideW.value = x < COLLAPSE_PX ? 0 : Math.round((x / rect.width) * 1000) / 10;
  }
  function onUp() {
    window.removeEventListener('pointermove', onMove);
    window.removeEventListener('pointerup', onUp);
    rect = null;
    dragging.value = false;
    write(sideW.value);
  }
  function startDrag(e) {
    if (e.button !== 0 || !containerRef.value) return;
    e.preventDefault();
    rect = containerRef.value.getBoundingClientRect();
    dragging.value = true;
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
  }
  /** 키보드 : ← → 로 5%씩 */
  function onKey(e) {
    if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
    e.preventDefault();
    const W = containerRef.value?.clientWidth || 1;
    const cur = sideW.value ?? Math.round((sidePx.value / W) * 100);
    const next = cur + (e.key === 'ArrowRight' ? 5 : -5);
    sideW.value = next * W / 100 < COLLAPSE_PX ? 0 : Math.min(85, next);
    write(sideW.value);
  }

  let ro = null;
  onMounted(() => {
    if (typeof ResizeObserver === 'undefined') return;
    ro = new ResizeObserver(() => {
      sidePx.value = sideRef.value?.clientWidth || 0;
      onResize?.();
    });
    if (sideRef.value) ro.observe(sideRef.value);
  });
  onBeforeUnmount(() => { ro?.disconnect(); onUp(); });

  return { sideW, mode, collapsed, wide, dragging, style, setMode, reset, startDrag, onKey };
}
