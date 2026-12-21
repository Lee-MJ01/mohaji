<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue';
import { guideSeen, markGuideSeen } from '@/utils/guestPlan';
import { clampToViewport, placeNear } from '@/utils/clampToViewport';

// 처음 편집 화면에 온 사람에게 3단계 말풍선 안내. 끝내거나 닫으면 다시 안 보여요 (이 기기에 기억)
const STEPS = [
  { title: '여행지를 찾아요', body: '지도 위 검색창에서 가고 싶은 곳을 찾아보세요. 지금 보이는 지도 범위에서 먼저 찾아 드려요.', target: '.search-pill' },
  { title: '+ 를 눌러 담아요', body: '마음에 드는 곳의 + 를 누르면 일정에 담겨요.', target: '.search-pill' },
  { title: '날짜 칸에 놓고 순서를 바꿔요', body: '담은 곳은 날짜 칸에서 끌어서 순서를 바꿀 수 있어요.', target: '.day-list, .planner-side' },
];

const show = ref(!guideSeen());
const step = ref(0);
const pos = ref(null); // { left, top } (좁은 화면은 { top } 만 — 좌우는 CSS), 없으면 CSS 기본
const bubble = ref(null);

const MARGIN = 12;
const TOP = 84; // 머리 줄(헤더) 아래
const BOTTOM = 20; // 작업 표시줄에 가리지 않게 여유

/** 화면에 보이는 첫 대상 (쉼표로 여러 개면 앞에서부터 — 좁은 화면에서 목록이 아래로 밀려 있으면 시트를 가리킨다) */
function targetEl(selectors) {
  for (const sel of selectors.split(',')) {
    const el = document.querySelector(sel.trim());
    const r = el?.getBoundingClientRect();
    if (r && r.width >= 8 && r.height >= 8 && r.bottom > 0 && r.top < window.innerHeight) return el;
  }
  return null;
}
function targetRect(selectors) {
  return targetEl(selectors)?.getBoundingClientRect() || null;
}

function place() {
  if (!show.value || typeof window === 'undefined') return;
  const r = targetRect(STEPS[step.value].target);
  const w = bubble.value?.offsetWidth || 260;
  const h = bubble.value?.offsetHeight || 140;
  const vh = window.innerHeight;
  if (window.innerWidth <= 760) {
    // 좁은 화면 : 가리키는 것을 덮지 않게 그 아래, 자리가 없으면 위 (머리 줄 64px 아래로)
    pos.value = null;
    if (!r) return;
    if (vh - r.bottom - 12 >= h + 10) pos.value = { top: `${r.bottom + 10}px` };
    else if (r.top - 64 >= h + 10) pos.value = { top: `${r.top - h - 10}px` };
    return;
  }
  const opts = { margin: MARGIN, top: TOP, bottom: BOTTOM };
  // 대상이 없거나 접혀서 안 보이면 화면 가운데
  if (!r) {
    pos.value = toPos(clampToViewport({ x: (window.innerWidth - w) / 2, y: (vh - h) / 3, w, h }, opts));
    return;
  }
  let { x, y } = placeNear(r, { w, h }, opts);
  // 지도 오른쪽 위 도구(경로·충전소·찍기)와 겹치면 그 아래로
  const tools = document.querySelector('.map-tools')?.getBoundingClientRect();
  if (tools && tools.width && x + w > tools.left && x < tools.right && y < tools.bottom) y = tools.bottom + 10;
  pos.value = toPos(clampToViewport({ x, y, w, h }, opts));
}
const toPos = (c) => ({ left: `${c.x}px`, top: `${c.y}px` });

let ro = null;
function watchTarget() {
  ro?.disconnect();
  ro = null;
  if (typeof ResizeObserver === 'undefined') return;
  ro = new ResizeObserver(() => place());
  const el = targetEl(STEPS[step.value].target);
  if (el) ro.observe(el);
  if (bubble.value) ro.observe(bubble.value);
}

function finish() {
  show.value = false;
  markGuideSeen();
}
function next() {
  if (step.value >= STEPS.length - 1) { finish(); return; }
  step.value += 1;
  nextTick(() => { place(); watchTarget(); });
}

onMounted(() => {
  if (!show.value) return;
  nextTick(() => { place(); watchTarget(); });
  setTimeout(() => { place(); watchTarget(); }, 600);
  window.addEventListener('resize', place);
  window.addEventListener('scroll', place, true); // 어느 칸이 스크롤돼도 대상 위치를 따라간다
});
onBeforeUnmount(() => {
  window.removeEventListener('resize', place);
  window.removeEventListener('scroll', place, true);
  ro?.disconnect();
});
</script>

<template>
  <div v-if="show" ref="bubble" class="plan-guide" role="dialog" aria-label="처음 오셨나요? 사용 안내" :style="pos || undefined">
    <small class="pg-step">{{ step + 1 }} / {{ STEPS.length }}</small>
    <b>{{ STEPS[step].title }}</b>
    <p>{{ STEPS[step].body }}</p>
    <div class="pg-acts">
      <button type="button" class="pg-close" @click="finish">닫기</button>
      <button type="button" class="btn btn-sm btn-yellow pg-next" @click="next">{{ step >= STEPS.length - 1 ? '끝' : '다음' }}</button>
    </div>
  </div>
</template>

<style scoped>
/* 말풍선만 클릭을 받고 나머지 화면은 그대로 쓸 수 있다. 지도 확대 버튼(1000) 위, 머리 줄·창(2000~) 아래 */
.plan-guide { position: fixed; z-index: 1100; width: 260px; padding: 14px 16px; border: 2px solid var(--case); border-radius: 18px; background: var(--white); color: var(--navy); box-shadow: 0 5px 0 #c3d7f1, 0 12px 24px rgb(22 73 152 / 18%); font-size: 14px; display: grid; gap: 4px; }
.plan-guide p { margin: 0; color: var(--navy-2); font-size: 13px; }
.pg-step { color: var(--case); font-weight: 800; }
.pg-acts { display: flex; justify-content: flex-end; align-items: center; gap: 10px; margin-top: 6px; }
.pg-close { border: 0; background: none; color: var(--navy-2); text-decoration: underline; cursor: pointer; font: inherit; font-size: 13px; }
@media (max-width: 760px) {
  .plan-guide { left: 12px; right: 12px; top: 64px; bottom: auto; width: auto; }
}
</style>
