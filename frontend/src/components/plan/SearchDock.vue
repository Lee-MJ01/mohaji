<script setup>
import { onBeforeUnmount, ref } from 'vue';

// 지도 위 검색 패널을 왼쪽으로 밀어 넣고 당겨 빼는 서랍. 오른쪽 가장자리의 책갈피를 누르거나 좌우로 끈다
// v-model = 열림 여부
const open = defineModel({ type: Boolean, default: true });

const dock = ref(null);
const dragX = ref(null); // 끄는 중이면 현재 이동량(px, 0 = 다 열림 ~ -width = 다 닫힘), 아니면 null
let start = null; // { x, base, width, moved }

const width = () => (dock.value ? dock.value.offsetWidth + 14 : 360); // 왼쪽 여백 14px 까지 숨긴다 (CSS .closed 와 같은 값)

function onDown(e) {
  if (e.button !== undefined && e.button !== 0) return;
  start = { x: e.clientX, base: open.value ? 0 : -width(), width: width(), moved: false };
  e.currentTarget.setPointerCapture?.(e.pointerId);
}
function onMove(e) {
  if (!start) return;
  const dx = e.clientX - start.x;
  if (Math.abs(dx) > 4) start.moved = true;
  if (start.moved) dragX.value = Math.min(0, Math.max(-start.width, start.base + dx));
}
function onUp() {
  if (!start) return;
  if (start.moved) open.value = dragX.value > -start.width / 2; // 반 넘게 당겼으면 열고, 아니면 닫는다
  else open.value = !open.value; // 끌지 않고 누르기만 했으면 토글
  start = null;
  dragX.value = null;
}
function onKey(e) {
  if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); open.value = !open.value; }
  if (e.key === 'ArrowLeft') open.value = false;
  if (e.key === 'ArrowRight') open.value = true;
}
onBeforeUnmount(() => { start = null; });

const style = () => (dragX.value != null ? { transform: `translateX(${dragX.value}px)`, transition: 'none' } : null);
</script>

<template>
  <div ref="dock" class="search-dock" :class="{ closed: !open }" :style="style()">
    <div class="search-dock-body" :inert="!open || undefined">
      <slot />
    </div>
    <button type="button" class="search-tab" :aria-expanded="open" aria-label="장소 검색 패널 열고 닫기 (좌우로 끌어도 돼요)"
            :title="open ? '밀어 넣기 (지도를 넓게)' : '당겨서 장소 검색'"
            @pointerdown="onDown" @pointermove="onMove" @pointerup="onUp" @pointercancel="onUp" @keydown="onKey">
      <span class="search-tab-arrow" aria-hidden="true">{{ open ? '◀' : '▶' }}</span>
      <span class="search-tab-label">검색</span>
    </button>
  </div>
</template>
