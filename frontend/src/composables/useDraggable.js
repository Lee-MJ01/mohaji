import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { clampToViewport } from '@/utils/clampToViewport';

/**
 * 머리(핸들)를 잡고 떠 있는 패널을 끌어 옮긴다. 화면 밖으로는 못 나가고, 창 크기가 바뀌면 다시 맞춘다.
 * panelRef : 패널 요소의 템플릿 ref · storageKey : 위치를 기억할 localStorage 키 · top : 위쪽 여백(헤더 높이)
 * 사용 : const { style, dragging, onPointerDown } = useDraggable(panel, { storageKey: 'x.pos' })
 *        <aside ref="panel" :style="style"> <header @pointerdown="onPointerDown"> ...
 * 핸들 안의 버튼·링크·입력은 끌기로 치지 않는다.
 */
export function useDraggable(panelRef, { storageKey = '', top = 12, margin = 8 } = {}) {
  const pos = ref(load());
  const dragging = ref(false);
  let start = null;
  let ro = null;

  function load() {
    if (!storageKey || typeof localStorage === 'undefined') return null;
    try {
      const v = JSON.parse(localStorage.getItem(storageKey) || 'null');
      return v && Number.isFinite(v.x) && Number.isFinite(v.y) ? { x: v.x, y: v.y } : null;
    } catch { return null; }
  }
  function save() {
    if (!storageKey || !pos.value || typeof localStorage === 'undefined') return;
    try { localStorage.setItem(storageKey, JSON.stringify(pos.value)); } catch { /* 저장 공간이 없으면 건너뜀 */ }
  }
  const clamp = (x, y) => {
    const el = panelRef.value;
    const w = el?.offsetWidth || 360;
    const h = el?.offsetHeight || 200;
    return clampToViewport({ x, y, w, h }, { margin, top });
  };
  /** 지금 화면 크기에 맞춰 다시 맞춘다 (창 크기·패널 높이가 바뀔 때) */
  function reclamp() {
    if (!pos.value) return;
    const c = clamp(pos.value.x, pos.value.y);
    if (c.x !== pos.value.x || c.y !== pos.value.y) { pos.value = c; save(); }
  }

  function onPointerDown(e) {
    if (e.button != null && e.button !== 0) return;
    if (e.target?.closest?.('button, a, input, select, textarea, [data-no-drag]')) return;
    const el = panelRef.value;
    if (!el) return;
    const r = el.getBoundingClientRect();
    start = { px: e.clientX, py: e.clientY, x: r.left, y: r.top, id: e.pointerId, handle: e.currentTarget };
    dragging.value = true;
    try { start.handle?.setPointerCapture?.(e.pointerId); } catch { /* 지원하지 않으면 window 로 받는다 */ }
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
    window.addEventListener('pointercancel', onUp);
    if (typeof document !== 'undefined') document.body.style.userSelect = 'none';
    e.preventDefault?.();
  }
  function onMove(e) {
    if (!start) return;
    pos.value = clamp(start.x + (e.clientX - start.px), start.y + (e.clientY - start.py));
  }
  function onUp() {
    if (!start) return;
    try { start.handle?.releasePointerCapture?.(start.id); } catch { /* 이미 풀림 */ }
    start = null;
    dragging.value = false;
    window.removeEventListener('pointermove', onMove);
    window.removeEventListener('pointerup', onUp);
    window.removeEventListener('pointercancel', onUp);
    if (typeof document !== 'undefined') document.body.style.userSelect = '';
    save();
  }

  onMounted(() => {
    window.addEventListener('resize', reclamp);
    reclamp();
  });
  watch(panelRef, (el) => {
    ro?.disconnect();
    ro = null;
    if (el && typeof ResizeObserver !== 'undefined') {
      ro = new ResizeObserver(reclamp);
      ro.observe(el);
    }
    if (el) reclamp();
  }, { flush: 'post' });
  onBeforeUnmount(() => {
    window.removeEventListener('resize', reclamp);
    ro?.disconnect();
    onUp();
  });

  /** 끌어서 옮긴 적이 있으면 left/top 으로 고정 (없으면 CSS 기본 자리) */
  const style = computed(() => (pos.value
    ? { left: `${pos.value.x}px`, top: `${pos.value.y}px`, right: 'auto', bottom: 'auto' }
    : {}));
  function reset() {
    pos.value = null;
    try { localStorage.removeItem(storageKey); } catch { /* 무시 */ }
  }

  return { pos, style, dragging, onPointerDown, reclamp, reset };
}
