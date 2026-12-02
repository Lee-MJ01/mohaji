<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue';
import { guideSeen, markGuideSeen } from '@/utils/guestPlan';

// 처음 편집 화면에 온 사람에게 3단계 말풍선 안내. 끝내거나 닫으면 다시 안 보여요 (이 기기에 기억)
const STEPS = [
  { title: '여행지를 찾아요', body: '지도 위 검색 패널에서 가고 싶은 곳을 찾아보세요.', target: '.search-dock' },
  { title: '+ 를 눌러 담아요', body: '마음에 드는 곳의 + 를 누르면 일정에 담겨요.', target: '.search-dock' },
  { title: '날짜 칸에 놓고 순서를 바꿔요', body: '담은 곳은 날짜 칸에서 끌어서 순서를 바꿀 수 있어요.', target: '.day-list' },
];

const show = ref(!guideSeen());
const step = ref(0);
const pos = ref(null); // { left, top } 데스크톱에서만, 없으면 CSS 기본(화면 아래)
const bubble = ref(null);

function place() {
  pos.value = null;
  if (!show.value || typeof window === 'undefined' || window.innerWidth <= 760) return; // 좁은 화면은 아래 고정
  const el = document.querySelector(STEPS[step.value].target);
  const r = el?.getBoundingClientRect();
  const w = bubble.value?.offsetWidth || 260;
  // 대상이 없거나 접혀서 안 보이면 화면 위 가운데
  if (!r || r.width < 8 || r.height < 8 || r.bottom < 0 || r.top > window.innerHeight) {
    pos.value = { left: `${Math.max(12, (window.innerWidth - w) / 2)}px`, top: '80px' };
    return;
  }
  const left = Math.min(Math.max(12, r.right + 12), window.innerWidth - w - 12);
  const top = Math.min(Math.max(80, r.top + 24), window.innerHeight - 180);
  pos.value = { left: `${left}px`, top: `${top}px` };
}

function finish() {
  show.value = false;
  markGuideSeen();
}
function next() {
  if (step.value >= STEPS.length - 1) { finish(); return; }
  step.value += 1;
  nextTick(place);
}

onMounted(() => { if (show.value) { nextTick(place); window.addEventListener('resize', place); } });
onBeforeUnmount(() => window.removeEventListener('resize', place));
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
/* 말풍선만 클릭을 받고 나머지 화면은 그대로 쓸 수 있다 */
.plan-guide { position: fixed; z-index: 900; width: 260px; padding: 12px 14px; border: var(--bd, 2px solid #2b2118); border-radius: 14px; background: #fffdf5; box-shadow: 0 6px 20px rgba(0, 0, 0, .18); font-size: 14px; display: grid; gap: 4px; }
.plan-guide p { margin: 0; color: var(--muted, #6b5d4f); font-size: 13px; }
.pg-step { color: var(--muted, #6b5d4f); }
.pg-acts { display: flex; justify-content: flex-end; align-items: center; gap: 10px; margin-top: 4px; }
.pg-close { border: 0; background: none; color: var(--muted, #6b5d4f); text-decoration: underline; cursor: pointer; font: inherit; font-size: 13px; }
@media (max-width: 760px) {
  .plan-guide { left: 12px; right: 12px; top: 64px; bottom: auto; width: auto; }
}
</style>
