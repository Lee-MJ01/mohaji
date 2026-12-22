<script setup>
/*
 * 머리말 빈 칸을 왔다 갔다 걷는 뭉치. .page-head 안, 제목과 오른쪽 버튼 사이에 넣는다.
 * 남는 너비만 쓰는 flex 칸이라 제목·버튼과 겹치지 않고, 140px 미만이면 숨는다.
 */
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import MascotDog from '@/components/common/MascotDog.vue';
import { useMascotMotion } from '@/composables/useMascotMotion';

const props = defineProps({
  page: { type: String, default: 'page' }, // 화면마다 속도·시작 위치를 다르게 하는 이름
  lines: { type: Array, default: () => ['멍! 어디 갈까?', '같이 산책하자!', '오늘도 좋은 날이야'] },
});

const DOG = 64;
const MIN_WIDTH = 140;
const JUMP_MS = 1600;

// 페이지 이름에서 뽑은 고정값 (Math.random 없이)
const seed = [...props.page].reduce((h, c) => (h * 31 + c.charCodeAt(0)) % 9973, 7);
const speed = 26 + (seed % 17); // px/초
const startAt = (seed % 61) / 100;
const pauseMs = 1600 + (seed % 9) * 140;

const { still } = useMascotMotion();
const rootEl = ref(null);
const width = ref(0);
const onScreen = ref(true);
const docHidden = ref(false);
const x = ref(0);
const duration = ref(0); // ms : 지금 걷는 구간의 transform 시간
const dir = ref(1);
const walking = ref(false);
const restPose = ref('sit');
const jumping = ref(false);
const line = ref('');
const bubbleEl = ref(null);
const bubbleLeft = ref(0); // 뭉치 왼쪽 기준 px

const visible = computed(() => width.value >= MIN_WIDTH);
const maxX = computed(() => Math.max(0, width.value - DOG));
const shown = computed(() => visible.value && onScreen.value && !docHidden.value);
const active = computed(() => shown.value && !still.value);
const pose = computed(() => {
  if (still.value) return 'sleep';
  if (jumping.value) return 'jump';
  return walking.value ? 'walk' : restPose.value;
});
const flipped = computed(() => dir.value < 0 && pose.value === 'walk');

let timer = null;
let jumpTimer = null;
let leg = null; // { from, to, start, ms }
let pauses = 0;
let lineNo = 0;
let placed = false;

function clearStep() {
  clearTimeout(timer);
  timer = null;
}

/** 걷던 중이면 지금 자리에서 멈춘다 */
function freeze() {
  clearStep();
  if (leg) {
    const t = Math.min(1, (Date.now() - leg.start) / leg.ms);
    x.value = leg.from + (leg.to - leg.from) * t;
    leg = null;
  }
  duration.value = 0;
  walking.value = false;
}

function walk() {
  clearStep();
  if (!active.value || jumping.value) return;
  let to = dir.value > 0 ? maxX.value : 0;
  if (Math.abs(to - x.value) < 1) {
    dir.value *= -1;
    to = dir.value > 0 ? maxX.value : 0;
  }
  const ms = Math.round((Math.abs(to - x.value) / speed) * 1000);
  leg = { from: x.value, to, start: Date.now(), ms };
  walking.value = true;
  duration.value = ms;
  x.value = to;
  timer = setTimeout(pause, ms);
}

function pause() {
  leg = null;
  duration.value = 0;
  walking.value = false;
  restPose.value = pauses % 2 ? 'think' : 'sit';
  pauses += 1;
  timer = setTimeout(() => {
    dir.value *= -1;
    walk();
  }, pauseMs);
}

// 걷기 전에 한 번 그려야 transform 전환이 걸린다
function resume() {
  clearStep();
  if (!active.value || jumping.value) return;
  timer = setTimeout(walk, 400);
}

/** 점프·말풍선 정리 */
function endPet() {
  clearTimeout(jumpTimer);
  jumping.value = false;
  line.value = '';
}

/** 말풍선 실제 너비를 재서 산책 칸 안으로 넣는다 */
async function placeBubble() {
  await nextTick();
  if (!bubbleEl.value) return;
  const w = bubbleEl.value.offsetWidth;
  const left = Math.max(0, Math.min(x.value, width.value - w));
  bubbleLeft.value = left - x.value;
}

function pet() {
  freeze();
  clearTimeout(jumpTimer);
  jumping.value = !still.value; // 쉬는 중에는 말만 한다
  line.value = props.lines.length ? props.lines[lineNo % props.lines.length] : '';
  lineNo += 1;
  placeBubble();
  jumpTimer = setTimeout(() => {
    endPet();
    resume();
  }, JUMP_MS);
}

function setWidth(value) {
  if (value === width.value) return;
  freeze();
  width.value = value;
  if (!placed && visible.value) {
    x.value = Math.round(maxX.value * startAt);
    placed = true;
  }
  x.value = Math.min(x.value, maxX.value);
  if (line.value) placeBubble();
  resume();
}

// 안 보이게 되면 점프·말풍선은 버리고, 다시 보이면 산책만 이어간다
watch(shown, (on) => { if (!on) endPet(); });
watch(still, () => endPet()); // 말풍선이 뜬 채로 걷지 않게 함께 닫는다
watch(active, (on) => {
  if (on) resume();
  else freeze();
});

let resizer = null;
let observer = null;
const measure = () => setWidth(rootEl.value?.clientWidth || 0);
const onVisibility = () => { docHidden.value = document.hidden; };

onMounted(() => {
  onVisibility();
  document.addEventListener('visibilitychange', onVisibility);
  if (typeof ResizeObserver === 'function') {
    resizer = new ResizeObserver(measure);
    resizer.observe(rootEl.value);
  } else {
    window.addEventListener('resize', measure);
  }
  if (typeof IntersectionObserver === 'function') {
    observer = new IntersectionObserver((entries) => {
      onScreen.value = entries[entries.length - 1].isIntersecting;
    });
    observer.observe(rootEl.value);
  }
  measure();
});

onBeforeUnmount(() => {
  clearStep();
  clearTimeout(jumpTimer);
  resizer?.disconnect();
  observer?.disconnect();
  window.removeEventListener('resize', measure);
  document.removeEventListener('visibilitychange', onVisibility);
});
</script>

<template>
  <div ref="rootEl" class="mascot-stroll" :class="{ shown: visible }">
    <div v-if="visible" class="walker" :style="{ transform: `translateX(${x}px)`, transitionDuration: `${duration}ms` }">
      <span v-if="line" ref="bubbleEl" class="bubble" :style="{ left: `${bubbleLeft}px`, maxWidth: `${width}px` }" aria-hidden="true">{{ line }}</span>
      <button type="button" class="pet" aria-label="뭉치 쓰다듬기" @click="pet">
        <span class="face" :style="{ transform: flipped ? 'scaleX(-1)' : 'none' }">
          <MascotDog :pose="pose" :size="64" />
        </span>
      </button>
    </div>
  </div>
</template>

<style scoped>
/* margin-right 로 flex gap 한 칸을 상쇄해 버튼 줄바꿈에 영향이 없게 한다 */
.mascot-stroll { flex: 1 1 0; min-width: 0; height: 0; margin-right: -16px; position: relative; align-self: flex-end; pointer-events: none; }
.mascot-stroll.shown { height: 56px; }
.walker { position: absolute; left: 0; bottom: 0; width: 64px; height: 64px; transition-property: transform; transition-timing-function: linear; }
.pet { display: block; width: 64px; height: 64px; padding: 0; border: 0; background: none; border-radius: 12px; cursor: pointer; pointer-events: auto; }
.face { display: flex; align-items: flex-end; justify-content: center; width: 100%; height: 100%; }
.bubble { position: absolute; left: 0; bottom: 100%; padding: 4px 10px; border: var(--bd); border-radius: 12px; background: var(--white); color: var(--navy); font-size: 12.5px; font-weight: 700; line-height: 1.4; box-sizing: border-box; width: max-content; word-break: keep-all; overflow-wrap: anywhere; }
@media (prefers-reduced-motion: reduce) {
  .walker { transition: none; }
}
@media print {
  .mascot-stroll { display: none; }
}
</style>
