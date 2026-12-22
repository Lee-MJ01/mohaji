<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';

const REGIONS = [
  { id: 'jeju', title: 'JEJU', size: 86, stroke: '#1762af', skyId: 'jeju-sky', waterId: 'jeju-sea', sunColor: '#fff7a5', foamOpacity: 1, horizonOpacity: 0.8 },
  { id: 'busan', title: 'BUSAN', size: 72, stroke: '#14559e', skyId: 'busan-sky', waterId: 'busan-sea', sunColor: '#fff79b', foamOpacity: 1, horizonOpacity: 0.8 },
  { id: 'seoul', title: 'SEOUL', size: 74, stroke: '#29499e', skyId: 'seoul-sky', waterId: 'seoul-river', sunColor: '#ffe999', foamOpacity: 0.42, horizonOpacity: 0.8 },
  { id: 'gyeongju', title: 'GYEONGJU', size: 52, stroke: '#b24926', skyId: 'gyeongju-sky', waterId: 'gyeongju-field', sunColor: '#ff8d4d', foamOpacity: 0, horizonOpacity: 0 },
];

const FIRST_HOLD_MS = 6800;
const REGION_HOLD_MS = 6500;
const TRANSITION_MS = 1450;

const props = defineProps({
  driving: { type: Boolean, default: false },
  paused: { type: Boolean, default: false },
});

const readReducedMotion = () => (
  typeof window !== 'undefined'
  && typeof window.matchMedia === 'function'
  && window.matchMedia('(prefers-reduced-motion: reduce)').matches
);

const reducedMotion = ref(readReducedMotion());
const activeIndex = ref(0);
const leavingIndex = ref(-1);
const transitioning = ref(false);
const cycleStep = ref(0);
const jejuInitialVisit = ref(true);

const activeRegion = computed(() => REGIONS[activeIndex.value]);
const leavingRegion = computed(() => (
  transitioning.value && leavingIndex.value >= 0 ? REGIONS[leavingIndex.value] : null
));
const baseRegion = computed(() => leavingRegion.value || activeRegion.value);
const canCycle = computed(() => props.driving && !props.paused && !reducedMotion.value);
const foamHidden = computed(() => !transitioning.value && activeRegion.value.foamOpacity === 0);
const foamStyle = computed(() => (
  transitioning.value && leavingRegion.value
    ? { '--op-from': leavingRegion.value.foamOpacity, '--op-to': activeRegion.value.foamOpacity }
    : { opacity: activeRegion.value.foamOpacity }
));
const horizonStyle = computed(() => (
  transitioning.value && leavingRegion.value
    ? { '--op-from': leavingRegion.value.horizonOpacity, '--op-to': activeRegion.value.horizonOpacity }
    : { opacity: activeRegion.value.horizonOpacity }
));

function regionState(index) {
  if (index === activeIndex.value) return transitioning.value ? 'entering' : 'active';
  if (transitioning.value && index === leavingIndex.value) return 'leaving';
  return null;
}

let holdTimer = null;
let transTimer = null;
let timerStartedAt = 0;
let remainingHoldMs = FIRST_HOLD_MS;
let remainingTransMs = TRANSITION_MS;
let mediaQuery = null;

function clearTimers() {
  if (holdTimer !== null) {
    clearTimeout(holdTimer);
    holdTimer = null;
  }
  if (transTimer !== null) {
    clearTimeout(transTimer);
    transTimer = null;
  }
}

function scheduleHold(ms) {
  clearTimers();
  remainingHoldMs = Math.max(50, ms);
  timerStartedAt = Date.now();
  holdTimer = setTimeout(() => {
    holdTimer = null;
    if (!canCycle.value) return;
    leavingIndex.value = activeIndex.value;
    activeIndex.value = (activeIndex.value + 1) % REGIONS.length;
    cycleStep.value += 1;
    transitioning.value = true;
    scheduleTransition(TRANSITION_MS);
  }, remainingHoldMs);
}

function scheduleTransition(ms) {
  clearTimers();
  remainingTransMs = Math.max(50, ms);
  timerStartedAt = Date.now();
  transTimer = setTimeout(() => {
    transTimer = null;
    if (leavingIndex.value === 0) {
      jejuInitialVisit.value = false;
    }
    leavingIndex.value = -1;
    transitioning.value = false;
    remainingHoldMs = REGION_HOLD_MS;
    if (canCycle.value) {
      scheduleHold(REGION_HOLD_MS);
    }
  }, remainingTransMs);
}

function pauseCycle() {
  const elapsed = timerStartedAt ? Date.now() - timerStartedAt : 0;
  if (holdTimer !== null) {
    remainingHoldMs = Math.max(50, remainingHoldMs - elapsed);
  }
  if (transTimer !== null) {
    remainingTransMs = Math.max(50, remainingTransMs - elapsed);
  }
  clearTimers();
}

function resetToJeju() {
  clearTimers();
  activeIndex.value = 0;
  leavingIndex.value = -1;
  transitioning.value = false;
  jejuInitialVisit.value = true;
  remainingHoldMs = FIRST_HOLD_MS;
  remainingTransMs = TRANSITION_MS;
}

function onReducedMotionChange(event) {
  reducedMotion.value = Boolean(event.matches);
  if (reducedMotion.value) {
    resetToJeju();
  }
}

watch(canCycle, (active) => {
  if (reducedMotion.value) {
    resetToJeju();
    return;
  }
  if (active) {
    if (transitioning.value) {
      scheduleTransition(remainingTransMs);
    } else {
      scheduleHold(remainingHoldMs);
    }
  } else {
    pauseCycle();
  }
}, { immediate: true });

onMounted(() => {
  if (typeof window !== 'undefined' && typeof window.matchMedia === 'function') {
    mediaQuery = window.matchMedia('(prefers-reduced-motion: reduce)');
    reducedMotion.value = mediaQuery.matches;
    mediaQuery.addEventListener?.('change', onReducedMotionChange);
  }
});

onBeforeUnmount(() => {
  clearTimers();
  mediaQuery?.removeEventListener?.('change', onReducedMotionChange);
});
</script>

<template>
  <svg
    class="carrier-island jeju-scene"
    :class="[`region-${activeRegion.id}`, { 'is-driving': driving, 'is-paused': paused }]"
    :data-region="activeRegion.id"
    xmlns="http://www.w3.org/2000/svg"
    viewBox="0 0 580 460"
    preserveAspectRatio="xMidYMid slice"
    role="img"
    aria-label="한라산과 등대가 보이는 제주 해안도로, 귤을 실은 주황 자동차에서 강아지가 바람을 맞는다"
  >
    <defs>
      <!-- 지역별 하늘 그라데이션 -->
      <linearGradient id="jeju-sky" x2="0" y2="1">
        <stop stop-color="#38bbfa" />
        <stop offset="1" stop-color="#b7f5f6" />
      </linearGradient>
      <linearGradient id="busan-sky" x2="0" y2="1">
        <stop stop-color="#53c2ff" />
        <stop offset="1" stop-color="#d5f4ff" />
      </linearGradient>
      <linearGradient id="seoul-sky" x2="0" y2="1">
        <stop stop-color="#69a5ff" />
        <stop offset="1" stop-color="#e9ddff" />
      </linearGradient>
      <linearGradient id="gyeongju-sky" x2="0" y2="1">
        <stop stop-color="#ffb873" />
        <stop offset="1" stop-color="#fff0c4" />
      </linearGradient>

      <!-- 지역별 바다·강·들판 바탕 그라데이션 -->
      <linearGradient id="jeju-sea" x2="0" y2="1">
        <stop stop-color="#087acb" />
        <stop offset=".52" stop-color="#00c4d1" />
        <stop offset="1" stop-color="#8ff3d0" />
      </linearGradient>
      <linearGradient id="busan-sea" x2="0" y2="1">
        <stop stop-color="#138cc6" />
        <stop offset=".55" stop-color="#2bb8cf" />
        <stop offset="1" stop-color="#7ce4db" />
      </linearGradient>
      <linearGradient id="seoul-river" x2="0" y2="1">
        <stop stop-color="#2e7fc7" />
        <stop offset=".58" stop-color="#5db4e3" />
        <stop offset="1" stop-color="#a8ddf5" />
      </linearGradient>
      <linearGradient id="gyeongju-field" x2="0" y2="1">
        <stop stop-color="#8ec450" />
        <stop offset=".55" stop-color="#b4d55c" />
        <stop offset="1" stop-color="#d9e57b" />
      </linearGradient>

      <linearGradient id="jeju-car" x2=".25" y2="1">
        <stop stop-color="#ff9742" />
        <stop offset=".52" stop-color="#ff6527" />
        <stop offset="1" stop-color="#e7441e" />
      </linearGradient>
      <radialGradient id="jeju-beacon" cx="50%" cy="50%" r="50%">
        <stop offset="0%" stop-color="#fff8b0" stop-opacity=".95" />
        <stop offset="55%" stop-color="#ffdd5f" stop-opacity=".42" />
        <stop offset="100%" stop-color="#ffdd5f" stop-opacity="0" />
      </radialGradient>
      <g id="jeju-foam" fill="#f7ffff">
        <path d="M0 0q30-6 68-1L36 2zM74 1l15-2-5 3zM19 6l30-1-8 3z" />
      </g>
      <g id="jeju-citrus">
        <circle r="19" fill="#f26a0e" />
        <circle cx="-2" cy="-3" r="17" fill="#ffae12" />
        <ellipse cx="-8" cy="-10" rx="5" ry="3" transform="rotate(-20 -8 -10)" fill="#ffe891" />
        <path fill="#076247" d="M0-16q13-17 29-9Q16-12 0-16" />
        <path stroke="#763e25" stroke-width="3" d="m0-14-4-10" />
      </g>
      <g id="jeju-bush">
        <path d="M-48 26q-4-24 16-29-4-32 28-22Q13-54 31-24q23-10 23 14 30 1 14 37z" fill="#08634d" />
        <path d="M-47 13q6-20 20-11-8-29 18-18 9-24 28-7 23-6 20 14L8-1-4 9l-16-2-2 8z" fill="#19a658" />
        <path d="M-30-5q10-2 14 8-10 3-14-8M2-18q8 0 8 9-11-1-8-9" fill="#afe23d" />
      </g>
      <g id="jeju-flower">
        <path d="M0-4C-13-15-19 2-7 3-21 10-4 20 0 8 6 22 20 8 8 4 23-1 10-14 4-6 7-20-10-19 0-4" fill="#fff8d7" />
        <circle r="4" fill="#ffb300" />
      </g>
      <!-- 반복 타일용 그룹 -->
      <g id="jeju-clouds-tile" fill="#fffef4">
        <path d="M-12 143q-14-14-6-32-10-18 6-34 28-14 41 3 20-12 26 13 22-4 26 16l10 8-55 3 29 11z" />
        <path d="M341 134q6-19 34-18 18-29 49-6 20-5 33 12 26-9 46 9l41 4-180 4-46-2z" />
        <path d="M460 88q38-8 48-23 17-23 47-8 9-24 42-24 20 0 23 22 14 6 9 23l-17 14z" />
      </g>
      <g id="jeju-foam-tile">
        <use href="#jeju-foam" x="321" y="239" />
        <use href="#jeju-foam" x="26" y="229" />
        <use href="#jeju-foam" x="225" y="255" />
        <use href="#jeju-foam" x="145" y="278" />
        <use href="#jeju-foam" x="356" y="276" />
        <use href="#jeju-foam" transform="translate(223 211) scale(.58)" />
        <use href="#jeju-foam" transform="translate(299 225) scale(.42)" />
        <use href="#jeju-foam" transform="translate(88 257) scale(.64)" />
      </g>
      <path id="jeju-dash-unit" d="M-10 449l175-28.6" stroke="#fffbe1" stroke-width="7" fill="none" />
      <g id="jeju-roadside-tile">
        <path d="M34 318v27M114 309v28M245 295v26M375 278v26M505 261v25M550 254v26" stroke="#fcf4d5" stroke-width="9" />
        <use href="#jeju-bush" transform="translate(547 239) scale(1.15)" />
        <use href="#jeju-citrus" transform="translate(526 236) scale(.86)" />
        <use href="#jeju-citrus" transform="translate(556 252) scale(.82)" />
        <use href="#jeju-flower" transform="translate(504 252) scale(.86)" />
        <use href="#jeju-bush" x="31" y="311" />
        <use href="#jeju-bush" transform="translate(8 279) scale(.75)" />
        <use href="#jeju-citrus" transform="translate(24 304) scale(.86)" />
        <use href="#jeju-citrus" transform="translate(52 318) scale(.78)" />
        <use href="#jeju-flower" transform="translate(68 328) scale(.84)" />
      </g>
      <!-- 차 바퀴 아래쪽(y >= 438.4)에만 놓이는 낮은 전경 풀·꽃 -->
      <g id="jeju-fg-tile">
        <path d="M-10 468q12-26 36-20 18-16 42-4 20-12 40 8 16-8 26 16z" fill="#08634d" />
        <path d="M-4 468q14-18 32-12 18-12 38-2 16-8 34 14z" fill="#19a658" />
        <path d="M388 468q14-22 36-18 22-18 50-4 22-16 46 2 20-10 38 20z" fill="#08634d" />
        <path d="M398 468q16-14 34-10 20-14 44-2 18-12 40 2 14-6 28 10z" fill="#19a658" />
        <path d="M22 456q10-4 16 4-10 2-16-4M452 454q10-4 16 4-10 2-16-4" fill="#afe23d" />
        <use href="#jeju-flower" transform="translate(54 452) scale(.68)" />
        <use href="#jeju-flower" transform="translate(102 454) scale(.62)" />
        <use href="#jeju-flower" transform="translate(424 452) scale(.68)" />
        <use href="#jeju-flower" transform="translate(494 450) scale(.68)" />
        <use href="#jeju-flower" transform="translate(542 453) scale(.64)" />
      </g>
    </defs>

    <!-- 하늘 전환 (이전 레이어 불투명 유지 + 다음 레이어 키프레임 페이드인, paused 동기화) -->
    <g class="scene-sky-stack">
      <rect width="580" height="245" :fill="`url(#${baseRegion.skyId})`" />
      <rect
        v-if="transitioning"
        :key="`sky-${cycleStep}`"
        class="scene-layer-enter"
        width="580"
        height="245"
        :fill="`url(#${activeRegion.skyId})`"
      />
    </g>

    <!-- 태양 (이전 색 유지 + 다음 색 키프레임 페이드인) -->
    <circle cx="450" cy="97" r="58" :fill="baseRegion.sunColor" />
    <circle
      v-if="transitioning"
      :key="`sun-${cycleStep}`"
      class="scene-layer-enter"
      cx="450"
      cy="97"
      r="58"
      :fill="activeRegion.sunColor"
    />
    <g transform="translate(450 97)">
      <circle class="jeju-sun-ring" cx="0" cy="0" r="66" stroke="#fffcd0" fill="none" opacity=".6" stroke-width="2" stroke-dasharray="2 9" />
    </g>

    <!-- 구름 (공통 느린 패럴랙스 순환) -->
    <g class="jeju-clouds-idle">
      <g class="jeju-clouds-loop">
        <use href="#jeju-clouds-tile" x="0" y="0" />
        <use class="jeju-tile-clone" href="#jeju-clouds-tile" x="660" y="0" />
      </g>
    </g>

    <!-- 수면·들판 바탕 전환 (이전 레이어 불투명 유지 + 다음 레이어 키프레임 페이드인) -->
    <g class="scene-water-stack">
      <rect x="-20" y="195" width="620" height="181" :fill="`url(#${baseRegion.waterId})`" />
      <rect
        v-if="transitioning"
        :key="`water-${cycleStep}`"
        class="scene-layer-enter"
        x="-20"
        y="195"
        width="620"
        height="181"
        :fill="`url(#${activeRegion.waterId})`"
      />
      <path
        class="scene-horizon"
        :class="{ 'is-ramping': transitioning }"
        :style="horizonStyle"
        d="M-20 195h620"
        stroke="#e3ffff"
        stroke-width="3"
      />
    </g>

    <!-- === 지역별 랜드마크 (오른쪽에서 들어오고 왼쪽으로 빠지는 슬라이드 전환, 활성 지역만 렌더) === -->

    <!-- 1. 제주: 한라산·등대·해안 마을·돌담·곶·돛단배·새 -->
    <g
      v-if="regionState(0)"
      class="region-backdrop region-jeju"
      :class="[`is-${regionState(0)}`, { 'is-initial-jeju': jejuInitialVisit }]"
    >
      <g class="jeju-far-parallax">
        <path d="M-24 195q59-8 90-21l37-9 53-29 32-6 30-18 33 1 11 8 32 5 49 28 31 5 57 31 190-12v12z" fill="#428cc0" />
        <path d="m128 155 39-18 21-7 30-18 33 1 20 13-29-4-30 21 7-15-42 18 18-12z" fill="#a1dcd9" />
        <path d="M-12 207v-28l68-26 38 8 22-4 65 27q61 1 109-22 35-15 78 6 37 13 55 7 64-47 157-31l64 6v68z" fill="#129a8e" />
        <path d="M-25 198q37-37 85-31l59 10 13 8 51 4 52 12z" fill="#87ce5a" />
      </g>

      <g class="jeju-mid-parallax">
        <path d="M-24 178q77-6 107 10l42 3 31 16 54 12-24 4H-24z" fill="#175567" />
        <path d="m-24 180 96 5 81 23-36-1-34-10-25 3-82-4z" fill="#47b44c" />
        <!-- 해안 마을·돌담 -->
        <g fill="#fffce2">
          <path d="M87 178h21v14H87zM118 185h17v12h-17zM52 172h23v15H52z" />
          <path d="m82 180 16-10 15 10zm32 7 13-9 13 9zm-67-12 17-12 16 12z" fill="#ff633e" />
        </g>
        <path d="M16 196h126" stroke="#364a5d" stroke-width="4.5" stroke-dasharray="9 3" stroke-linecap="round" opacity=".85" />

        <!-- 등대 + 은은한 등대 빛 -->
        <g transform="translate(459 108)">
          <g class="jeju-lighthouse-beam" aria-hidden="true">
            <path d="M-2 17 L-64 3 L-64 31 Z" fill="url(#jeju-beacon)" opacity=".45" />
            <path d="M-2 17 L58 4 L58 30 Z" fill="url(#jeju-beacon)" opacity=".35" />
            <circle cx="-2" cy="17" r="22" fill="url(#jeju-beacon)" />
          </g>
          <path fill="#fffadd" d="M-15 86-9 24H9l15 62z" />
          <path fill="#e3c38c" d="M5 24h6l12 62H9z" />
          <path fill="#e7352c" d="M-10 27h22l3 17h-27zM-15 63h34l4 21h-39zM-15 11 0 0l16 11z" />
          <path fill="#193d58" d="M-9 11h19v14H-9zM-18 22h36v5h-36zM-5 49h5v8h-5z" />
          <path fill="#ffdd5f" d="M-6 13h8v8h-8z" />
          <path d="M0 2V-8" stroke="#143d5c" stroke-width="3" />
        </g>

        <!-- 오른쪽 곶 -->
        <path fill="#134960" d="m354 235 22-18 28-4 19-21 37-8 48-9 25-15 47-4 64-4v96l-144 10-54-20z" />
        <path fill="#85cc39" d="m375 220 41-24 36-14 51-8 77-29 64-8v46l-161 21-42-2z" />
        <path fill="#237178" d="m383 229 12-7 34-6-19 12 37-6 14-14 34-2-10 12 34-13-15 25 76-17 64-8v28l-170-1-31 5z" />
      </g>

      <!-- 돛단배 -->
      <g class="jeju-boat-loop">
        <g transform="translate(65 2)">
          <g class="jeju-boat">
            <path d="m319 206-24 35h24zm4 9v26h16z" fill="#fffcdf" />
            <path d="M292 244h52l-8 6h-36z" fill="#ff5729" />
            <path d="M321 205v38" stroke="#244066" stroke-width="2" />
          </g>
        </g>
        <g class="jeju-tile-clone" transform="translate(745 2)">
          <g class="jeju-boat">
            <path d="m319 206-24 35h24zm4 9v26h16z" fill="#fffcdf" />
            <path d="M292 244h52l-8 6h-36z" fill="#ff5729" />
            <path d="M321 205v38" stroke="#244066" stroke-width="2" />
          </g>
        </g>
      </g>

      <!-- 새 3마리 -->
      <g transform="translate(349 58)" fill="none" stroke="#153f72" stroke-width="3.6" stroke-linecap="round">
        <g class="jeju-bird jeju-bird-1">
          <g transform="translate(19 9)">
            <path class="jeju-wing-l" d="M-19 -7q11-4 19 7" />
            <path class="jeju-wing-r" d="M0 0q3-12 16-14" />
          </g>
        </g>
      </g>
      <g transform="translate(388 77) scale(.57)" fill="none" stroke="#153f72" stroke-width="3.6" stroke-linecap="round">
        <g class="jeju-bird jeju-bird-2">
          <g transform="translate(19 9)">
            <path class="jeju-wing-l" d="M-19 -7q11-4 19 7" />
            <path class="jeju-wing-r" d="M0 0q3-12 16-14" />
          </g>
        </g>
      </g>
      <g transform="translate(325 90) scale(.61)" fill="none" stroke="#153f72" stroke-width="3.6" stroke-linecap="round">
        <g class="jeju-bird jeju-bird-3">
          <g transform="translate(19 9)">
            <path class="jeju-wing-l" d="M-19 -7q11-4 19 7" />
            <path class="jeju-wing-r" d="M0 0q3-12 16-14" />
          </g>
        </g>
      </g>
    </g>

    <!-- 2. 부산: 해운대 빌딩·광안대교·갈매기·요트 -->
    <g
      v-if="regionState(1)"
      class="region-backdrop region-busan"
      :class="`is-${regionState(1)}`"
    >
      <!-- 먼 산 실루엣 -->
      <path fill="#83b8d7" d="M0 197v-44l56-24 62 34 38-6 58 20 34-16 102 20 74-26 76 18 80-36v60z" />
      <!-- 해운대 마린시티 빌딩 실루엣 -->
      <path fill="#4186b3" d="M0 197v-36h26v-42h24v64h10v-74h22v88h24v-54h20v44h318v-66h24v68h8v-82h26v86h16v-50h24v54h38v-36z" />
      <path fill="#9cd7f2" opacity=".55" d="M32 130h12v4h-12zm0 12h12v4h-12zm34-20h10v4h-10zm0 14h10v4h-10zm386-4h10v4h-10zm34-14h12v4h-12zm0 14h12v4h-12z" />
      <!-- 광안대교 (현수교 주탑·케이블·상판) -->
      <g fill="none" stroke="#fffdf0">
        <path stroke-width="4" d="M0 184Q150 170 172 114q120 112 232 0 28 52 176 68" />
        <path stroke-width="5.5" d="M0 192h580" />
        <path stroke-width="11" d="M172 110v116M404 110v116" />
        <path stroke-width="3" stroke="#d5eefc" d="M167 132h10M167 156h10M399 132h10M399 156h10" />
      </g>
      <!-- 부산 갈매기 3마리 -->
      <g transform="translate(310 74)" fill="none" stroke="#153f72" stroke-width="3.2" stroke-linecap="round">
        <g class="jeju-bird jeju-bird-1">
          <g transform="translate(19 9)">
            <path class="jeju-wing-l" d="M-19 -7q11-4 19 7" />
            <path class="jeju-wing-r" d="M0 0q3-12 16-14" />
          </g>
        </g>
      </g>
      <g transform="translate(362 96) scale(.62)" fill="none" stroke="#153f72" stroke-width="3.2" stroke-linecap="round">
        <g class="jeju-bird jeju-bird-2">
          <g transform="translate(19 9)">
            <path class="jeju-wing-l" d="M-19 -7q11-4 19 7" />
            <path class="jeju-wing-r" d="M0 0q3-12 16-14" />
          </g>
        </g>
      </g>
      <!-- 요트 -->
      <g class="jeju-boat-loop">
        <g transform="translate(38 14)">
          <g class="jeju-boat">
            <path d="m319 206-24 35h24zm4 9v26h16z" fill="#fffbe5" />
            <path d="M292 244h52l-8 6h-36z" fill="#fa5134" />
            <path d="M321 205v38" stroke="#244066" stroke-width="2" />
          </g>
        </g>
        <g class="jeju-tile-clone" transform="translate(718 14)">
          <g class="jeju-boat">
            <path d="m319 206-24 35h24zm4 9v26h16z" fill="#fffbe5" />
            <path d="M292 244h52l-8 6h-36z" fill="#fa5134" />
            <path d="M321 205v38" stroke="#244066" stroke-width="2" />
          </g>
        </g>
      </g>
    </g>

    <!-- 3. 서울: 남산 N서울타워·경복궁 지붕·한강 다리 -->
    <g
      v-if="regionState(2)"
      class="region-backdrop region-seoul"
      :class="`is-${regionState(2)}`"
    >
      <!-- 먼 북한산·남산 언덕 -->
      <path fill="#6793c6" d="M0 198v-36l76-30 82 26 94-34 88 28 96-34 144 34v46z" />
      <path fill="#2d947b" d="M276 200q82-56 172-46 76 8 132 46z" />
      <!-- 도심 스카이라인 실루엣 -->
      <path fill="#4a74a8" d="M206 198v-38h22v38zm28 0v-52h20v52zm28 0v-32h24v32zm220 0v-46h22v46zm28 0v-58h24v58z" />
      <!-- N서울타워 -->
      <g transform="translate(432 54)">
        <circle class="seoul-tower-glow" cx="0" cy="4" r="14" fill="url(#jeju-beacon)" aria-hidden="true" />
        <path d="M0 4v32" stroke="#193d58" stroke-width="3.2" stroke-linecap="round" />
        <circle cx="0" cy="4" r="3.4" fill="#ff633e" />
        <rect x="-15" y="34" width="30" height="15" rx="5" fill="#f8fbff" stroke="#193d58" stroke-width="2.2" />
        <rect x="-15" y="39" width="30" height="5" fill="#174bc4" />
        <path fill="#eef4fb" d="M-5 49h10l3 64h-16z" />
        <path fill="#d2e0f0" d="M1 49h4l3 64h-6z" />
      </g>
      <!-- 경복궁 기와 지붕·돌담 -->
      <g transform="translate(26 144)">
        <rect x="14" y="42" width="136" height="16" fill="#efe6d1" />
        <rect x="30" y="28" width="104" height="16" fill="#d34f3d" />
        <path fill="#274366" d="M0 32q32-8 44-16h76q12 8 44 16l-8 7H8z" />
        <path fill="#1e3554" d="M26 16q24-6 34-14h44q10 8 34 14l-6 6H32z" />
        <path d="M44 28v16m26-16v16m26-16v16m24-16v16" stroke="#f7edd6" stroke-width="3" />
      </g>
      <!-- 한강 아치 다리 -->
      <g fill="none" stroke="#f7fbff">
        <path stroke-width="5" d="M0 226h580" />
        <path stroke-width="3.5" d="M18 226q52-26 104 0m18 0q52-26 104 0m18 0q52-26 104 0m18 0q52-26 104 0" />
        <path stroke-width="6" stroke="#c7e2f7" d="M70 226v24m122-24v24m122-24v24m122-24v24" />
      </g>
    </g>

    <!-- 4. 경주: 대릉원 능·첨성대·기와 지붕·벚꽃 -->
    <g
      v-if="regionState(3)"
      class="region-backdrop region-gyeongju"
      :class="`is-${regionState(3)}`"
    >
      <!-- 먼 산·대릉원 고분 능 -->
      <path fill="#84a895" d="M0 198v-42l78-34 62 18 68-34 104 54 58-18 86 18 124-56v94z" />
      <path fill="#7eb84c" d="M0 222Q106 72 258 198q96-84 202 0 58-34 120-20v74H0z" />
      <path fill="#a3ce56" d="M0 250q144-68 298-30t282-18v60H0z" />
      <!-- 첨성대 -->
      <g transform="translate(392 108)">
        <path fill="#c28c56" d="M-20 112q22-52 14-104h38q-6 52 18 104z" />
        <path d="M-12 6h46m-48 8h50m-46 14h42m-42 16h40m-43 16h44m-47 16h54m-58 18h64m-70 16h78" fill="none" stroke="#f6d59b" stroke-width="5.5" />
        <rect x="6" y="42" width="14" height="19" fill="#4e422e" />
      </g>
      <!-- 경주 기와 지붕·벚꽃 나무 -->
      <g transform="translate(36 154)">
        <rect x="20" y="34" width="84" height="22" fill="#f3e6cc" />
        <path d="M36 34v22m26-22v22m26-22v22" stroke="#8f5634" stroke-width="4" />
        <path fill="#334354" d="M0 36q24-10 38-22h48q14 12 38 22l-6 6H6z" />
      </g>
      <g fill="#ffb4cb">
        <circle cx="192" cy="186" r="24" />
        <circle cx="216" cy="192" r="20" fill="#ffd2e0" />
        <circle cx="516" cy="176" r="26" />
        <circle cx="540" cy="186" r="21" fill="#ffd2e0" />
      </g>
      <!-- 흩날리는 벚꽃잎 3개 (경주일 때만 재생) -->
      <g class="gyeongju-petals" aria-hidden="true">
        <ellipse class="gyeongju-petal petal-1" cx="235" cy="158" rx="4.5" ry="2.6" fill="#ffd6e5" />
        <ellipse class="gyeongju-petal petal-2" cx="350" cy="142" rx="4" ry="2.4" fill="#ffb8cf" />
        <ellipse class="gyeongju-petal petal-3" cx="496" cy="148" rx="4.5" ry="2.6" fill="#ffe1ec" />
      </g>
    </g>

    <!-- 수면 물결 (키프레임 농도 전환, 경주에서 투명 상태일 때 반복 정지) -->
    <g
      class="scene-water-foam"
      :class="{ 'is-ramping': transitioning, 'is-foam-hidden': foamHidden }"
      :style="foamStyle"
    >
      <g class="jeju-foam-surge">
        <g class="jeju-foam-loop">
          <use href="#jeju-foam-tile" x="0" y="0" />
          <use class="jeju-tile-clone" href="#jeju-foam-tile" x="600" y="0" />
          <use class="jeju-tile-clone" href="#jeju-foam-tile" x="1200" y="0" />
        </g>
      </g>
    </g>

    <!-- 지역명 스티커 레터링 (이전 글자 퇴장 + 새 글자 등장 연결, paused 동기화) -->
    <g transform="translate(92 55) rotate(-10)">
      <g
        v-if="leavingRegion"
        :key="`sticker-out-${cycleStep}`"
        class="scene-sticker is-sticker-out"
      >
        <text
          x="0"
          y="67"
          font-family="Arial Black,Arial,sans-serif"
          font-weight="1000"
          :font-size="leavingRegion.size"
          letter-spacing="-4"
          :stroke="leavingRegion.stroke"
          stroke-linejoin="round"
          stroke-width="11"
          :fill="leavingRegion.stroke"
        >{{ leavingRegion.title }}</text>
        <text
          x="0"
          y="61"
          font-family="Arial Black,Arial,sans-serif"
          font-weight="1000"
          :font-size="leavingRegion.size"
          letter-spacing="-4"
          stroke="#fffef1"
          stroke-width="4"
          fill="#fffef1"
        >{{ leavingRegion.title }}</text>
      </g>
      <g
        :key="transitioning ? `sticker-in-${cycleStep}` : `sticker-${activeRegion.id}`"
        class="scene-sticker"
        :class="{ 'is-sticker-in': transitioning }"
      >
        <text
          x="0"
          y="67"
          font-family="Arial Black,Arial,sans-serif"
          font-weight="1000"
          :font-size="activeRegion.size"
          letter-spacing="-4"
          :stroke="activeRegion.stroke"
          stroke-linejoin="round"
          stroke-width="11"
          :fill="activeRegion.stroke"
        >{{ activeRegion.title }}</text>
        <text
          x="0"
          y="61"
          font-family="Arial Black,Arial,sans-serif"
          font-weight="1000"
          :font-size="activeRegion.size"
          letter-spacing="-4"
          stroke="#fffef1"
          stroke-width="4"
          fill="#fffef1"
        >{{ activeRegion.title }}</text>
      </g>
    </g>

    <!-- 해안도로 바탕·경계선·가드레일 가로대 -->
    <path d="M-10 329q157-30 297-26l293-53v210H0" fill="#ffdf93" />
    <path d="m0 355 580-77v182H0" fill="#53769a" />
    <path d="m0 367 580-80" stroke="#fffbe1" stroke-width="7" />

    <!-- 도로 중앙 점선 (원형 + translate(408, -66.64) 정수 배수 배치, 이동량과 일치) -->
    <g class="jeju-dash-surge">
      <g class="jeju-dash-loop">
        <use href="#jeju-dash-unit" />
        <use href="#jeju-dash-unit" transform="translate(408 -66.64)" />
        <use class="jeju-tile-clone" href="#jeju-dash-unit" transform="translate(816 -133.28)" />
        <use class="jeju-tile-clone" href="#jeju-dash-unit" transform="translate(1224 -199.92)" />
        <use class="jeju-tile-clone" href="#jeju-dash-unit" transform="translate(1632 -266.56)" />
      </g>
    </g>

    <!-- 가드레일 상단 레일 -->
    <path d="M-10 325q97-15 228-23l376-52" fill="none" stroke="#fffbe2" stroke-width="10" />

    <!-- 가드레일 기둥·도로변 풀숲 (차 뒤쪽, 기울기 일치 순환, 주기 640px) -->
    <g class="jeju-roadside-surge">
      <g class="jeju-roadside-loop">
        <use href="#jeju-roadside-tile" x="0" y="0" />
        <use class="jeju-tile-clone" href="#jeju-roadside-tile" transform="translate(640 -83)" />
        <use class="jeju-tile-clone" href="#jeju-roadside-tile" transform="translate(1280 -166)" />
      </g>
    </g>

    <!-- 2단계 급출발 속도선 (1.30s 이내 모두 종료) -->
    <g class="jeju-speed-lines" transform="rotate(-7 290 340)" stroke="#ffffff" stroke-linecap="round" aria-hidden="true">
      <line class="jeju-speed-line jeju-speed-1" x1="360" y1="268" x2="490" y2="268" stroke-width="3" />
      <line class="jeju-speed-line jeju-speed-2" x1="250" y1="304" x2="395" y2="304" stroke-width="2.5" />
      <line class="jeju-speed-line jeju-speed-3" x1="390" y1="342" x2="540" y2="342" stroke-width="3.5" />
      <line class="jeju-speed-line jeju-speed-4" x1="180" y1="378" x2="310" y2="378" stroke-width="2.5" />
      <line class="jeju-speed-line jeju-speed-5" x1="310" y1="414" x2="450" y2="414" stroke-width="3" />
    </g>

    <!-- 주황 자동차 + 강아지 + 바퀴 + 배기 구름 (도로 각도 -7° 축 따라 이동) -->
    <g transform="translate(129 299) rotate(-7)">
      <g class="jeju-car-travel">
        <ellipse class="jeju-car-shadow" cx="156" cy="128" rx="193" ry="23" fill="#102b57" opacity=".45" />

        <!-- 차 뒤 배기 구름 -->
        <g class="jeju-exhaust" transform="translate(-26 101)" aria-hidden="true">
          <g class="jeju-puff jeju-puff-1">
            <circle cx="0" cy="0" r="7.5" fill="#f7fdff" />
            <circle cx="5" cy="-3" r="5" fill="#ffffff" />
          </g>
          <g class="jeju-puff jeju-puff-2">
            <circle cx="0" cy="2" r="9" fill="#eef9ff" />
            <circle cx="-5" cy="-2" r="5.5" fill="#ffffff" />
          </g>
          <g class="jeju-puff jeju-puff-3">
            <circle cx="0" cy="-1" r="6.5" fill="#f7fdff" />
            <circle cx="4" cy="2" r="4.5" fill="#e6f5ff" />
          </g>
        </g>

        <!-- 뒷바퀴 -->
        <g transform="translate(56 111)">
          <circle r="34" fill="#132848" />
          <circle cx="4" r="28" fill="#233c5c" />
          <circle cx="6" r="19" fill="#fbf3ce" />
          <g transform="translate(6 0)">
            <g class="jeju-wheel-boost">
              <g class="jeju-wheel-spin">
                <circle cx="0" cy="-14.5" r="2.2" fill="#6f8b99" />
                <circle cx="14.5" cy="0" r="2.2" fill="#6f8b99" />
                <circle cx="0" cy="14.5" r="2.2" fill="#6f8b99" />
                <circle cx="-14.5" cy="0" r="2.2" fill="#6f8b99" />
                <path d="M-22 0a22 22 0 0 1 6-15M22 0a22 22 0 0 1-6 15" fill="none" stroke="#36557a" stroke-width="2.4" stroke-linecap="round" />
              </g>
            </g>
          </g>
          <circle cx="6" r="11" fill="#9ab5bd" />
          <circle cx="7" cy="-1" r="6" fill="#f9faf3" />
        </g>

        <!-- 앞바퀴 -->
        <g transform="translate(281 111)">
          <circle r="34" fill="#132848" />
          <circle cx="4" r="28" fill="#233c5c" />
          <circle cx="6" r="19" fill="#fbf3ce" />
          <g transform="translate(6 0)">
            <g class="jeju-wheel-boost">
              <g class="jeju-wheel-spin">
                <circle cx="0" cy="-14.5" r="2.2" fill="#6f8b99" />
                <circle cx="14.5" cy="0" r="2.2" fill="#6f8b99" />
                <circle cx="0" cy="14.5" r="2.2" fill="#6f8b99" />
                <circle cx="-14.5" cy="0" r="2.2" fill="#6f8b99" />
                <path d="M-22 0a22 22 0 0 1 6-15M22 0a22 22 0 0 1-6 15" fill="none" stroke="#36557a" stroke-width="2.4" stroke-linecap="round" />
              </g>
            </g>
          </g>
          <circle cx="6" r="11" fill="#9ab5bd" />
          <circle cx="7" cy="-1" r="6" fill="#f9faf3" />
        </g>

        <!-- 차체: 부드러운 덜컹 -->
        <g class="jeju-car-idle">
          <g class="jeju-car-rev">
            <g class="jeju-car-body">
              <path d="M-8 75 5 18 15 3h116l4 32 118 2 57 9q27 3 31 28l2 33-21 4q-6-46-43-44-37 0-41 46l-142 3Q92 68 54 68q-34 0-40 40l-30-3z" fill="url(#jeju-car)" />
              <path d="m7 19 16-53q2-8 13-8h84q12 0 14 12l7 49z" fill="#fff1bc" />
              <path d="M25 8 36-29h33V8zm55-37h39l8 37H80z" fill="#164870" />
              <path d="m48-29-16 36h7l18-36zm50 0L82 7h10l17-36z" fill="#66a7bc" />
              <path d="M18-40h121" stroke="#193356" stroke-width="8" stroke-linecap="round" />
              <g class="jeju-luggage">
                <rect x="37" y="-69" rx="7" width="81" height="25" fill="#ffda47" />
                <path d="M55-69v26m40-26v26" stroke="#ab541b" stroke-width="7" />
                <rect x="48" y="-87" rx="6" width="58" height="18" fill="#2aa595" />
                <path d="M62-87v19m30-19v19" stroke="#134560" stroke-width="5" />
              </g>
              <path d="M138 28h108l-18-52 10-2 27 63H136" fill="#173855" />
              <path d="m217-16 11-8 18 51-41-3z" fill="#97ebf7" />

              <!-- 뭉치 얼굴과 스카프 -->
              <path d="M132 40Q126 19 148 6L177 5Q190 18 202 40Z" fill="#fff" stroke="#182849" stroke-width="2.7" />
              <g class="jeju-dog" transform="translate(43 -87) scale(1.32 1.13)" stroke-linecap="round" stroke-linejoin="round">
                <g transform="translate(56 93)">
                  <g class="jeju-dog-scarf">
                    <path d="M4-2Q-18-10-43 1L-31 5L-36 12Q-10 9 5 4Z" fill="#c93449" stroke="#182849" stroke-width="2.25" />
                  </g>
                </g>
                <path d="M49 85Q72 95 104 85L104 94Q91 100 72 100L64 105L60 98Q53 96 49 93Z" fill="#e54b56" stroke="#182849" stroke-width="2.25" />
                <path d="M48 36Q48 27 57 25Q57 20 66 20Q69 15 76 17L80 11Q83 13 83 19Q88 14 92 17L91 21Q100 19 104 25Q114 26 115 37L116 59Q121 71 112 80Q108 88 100 88Q93 96 80 93Q70 96 62 90Q50 90 46 81Q36 74 43 60Z" fill="#fff" stroke="#182849" stroke-width="2.25" />
                <path d="M46 56Q47 68 53 73Q59 85 77 86Q96 88 108 77L115 66Q118 75 109 82Q105 87 99 87Q91 94 80 92Q70 94 62 89Q52 89 47 80Q39 74 43 65Z" fill="#e8eef8" />
                <g transform="translate(49 36)">
                  <g class="jeju-dog-ear">
                    <g transform="translate(-49 -36)">
                      <path d="M54 32Q45 26 36 33Q27 37 28 48L25 53L29 53Q23 62 29 67Q28 72 34 74Q37 80 44 77Q51 74 49 64Q49 56 53 47Q56 38 54 32Z" fill="#fff" stroke="#182849" stroke-width="2.25" />
                      <path d="M29 61Q32 69 38 67Q42 66 43 59Q45 49 51 43Q45 55 48 65Q49 74 42 76Q35 76 34 72Q28 71 30 66Z" fill="#e8eef8" />
                      <path d="M34 57Q38 50 41 41" fill="none" stroke="#c5d2e7" stroke-width="1.45" />
                    </g>
                  </g>
                </g>
                <g transform="translate(110 37)">
                  <g class="jeju-dog-ear">
                    <g transform="translate(-110 -37)">
                      <path d="M107 32Q116 26 124 34Q134 40 132 48L136 55L132 55Q137 63 131 68Q132 74 125 76Q122 81 115 77Q108 74 110 64Q110 55 107 48Q103 38 107 32Z" fill="#fff" stroke="#182849" stroke-width="2.25" />
                      <path d="M109 44Q116 49 117 61Q120 72 130 65L130 69Q130 73 124 75Q120 79 116 76Q111 73 111 65Q112 56 109 44Z" fill="#e8eef8" />
                      <path d="M125 58Q123 49 119 43" fill="none" stroke="#c5d2e7" stroke-width="1.45" />
                    </g>
                  </g>
                </g>
                <path d="M65 34Q67 29 72 27M75 35Q78 30 80 22M85 33Q88 28 93 28" fill="none" stroke="#c5d2e7" stroke-width="1.45" />
                <g v-for="x in [62, 98]" :key="x" class="jeju-dog-eye" :transform="`translate(${x} 55)`">
                  <ellipse rx="7.1" ry="7.9" fill="#141927" />
                  <circle cx="-2.1" cy="-2.7" r="2.1" fill="#fff" />
                  <circle cx="2.6" cy="2.2" r=".9" fill="#b3c9e1" />
                </g>
                <path d="M80 64Q75 61 70 62Q58 61 53 68Q46 71 48 78Q52 87 65 88Q73 91 80 87Q87 92 95 88Q108 87 112 78Q113 71 107 68Q102 61 91 62Q85 61 80 64Z" fill="#e8eef8" />
                <path d="M80 65Q74 59 69 61Q59 60 55 67Q48 70 50 77Q56 84 66 83Q75 86 80 80Q86 86 94 83Q105 84 110 77Q112 71 106 67Q101 60 92 61Q86 59 80 65Z" fill="#fff" />
                <path d="M80 74V79Q76 84 72 80M80 79Q84 84 88 80" fill="none" stroke="#39435a" stroke-width="1.7" />
                <path d="M70 69Q69 63 80 62Q91 62 90 69Q89 74 82 77Q80 78 78 77Q71 74 70 69Z" fill="#141927" />
                <path d="M73 67Q77 63 84 65Q85 67 80 67Q76 67 74 69Q72 69 73 67Z" fill="#4f576b" />
              </g>

              <path d="M128 37q59 1 128 0l60 11-9 17H142z" fill="#ff8233" />
              <path d="M134 38v52q0 12 11 12h75q9 0 9-10V41" fill="none" stroke="#bf491d" stroke-width="2" />
              <path d="M-3 48h252m-135 9h102" stroke="#ffce71" stroke-width="5" />
              <rect x="149" y="54" width="20" height="5" rx="2" fill="#163450" />
              <path d="M152 26q0 17 20 20 19 4 17-6-3-9-20-13m24-2 21 8q8 11-12 10l-18-6" fill="#fff" />
              <rect x="313" y="62" width="26" height="27" rx="10" fill="#fffbd7" stroke="#cd431a" stroke-width="4" />
              <path d="M-12 82h18V62h-16" fill="#b22f21" />
              <path d="M-12 62H4" stroke="#fff4cd" stroke-width="9" />
              <path d="M-18 103h29m308 2h28" stroke="#d8e9f1" stroke-width="12" stroke-linecap="round" />
            </g>
          </g>
        </g>
      </g>
    </g>

    <!-- 전경 낮은 풀·꽃 (차 바퀴 아래쪽 y >= 438.4 만 지나며 가림 없음) -->
    <g class="jeju-fg-surge">
      <g class="jeju-fg-loop">
        <use href="#jeju-fg-tile" x="0" y="0" />
        <use class="jeju-tile-clone" href="#jeju-fg-tile" x="680" y="0" />
        <use class="jeju-tile-clone" href="#jeju-fg-tile" x="1360" y="0" />
      </g>
    </g>
  </svg>
</template>

<style scoped>
.jeju-scene {
  width: 100%;
  height: 100%;
  position: absolute;
  inset: 0;
  display: block;
  overflow: hidden;
}

/* 하늘·수면·태양·물거품 키프레임 전환 (이전 불투명 유지 + 다음 페이드인, paused 동기화) */
.scene-layer-enter {
  animation: scene-fade-in 1.45s ease-in-out forwards;
}
.scene-horizon.is-ramping,
.scene-water-foam.is-ramping {
  animation: scene-opacity-ramp 1.45s ease-in-out forwards;
}
/* 경주에서 투명한 물거품의 반복 애니메이션 정지 */
.scene-water-foam.is-foam-hidden * {
  animation-play-state: paused !important;
}

/* 지역 랜드마크 슬라이드 전환 (오른쪽에서 들어오고 왼쪽으로 빠짐) */
.region-backdrop.is-entering {
  animation: scene-region-in 1.45s cubic-bezier(0.32, 0.04, 0.22, 1) forwards;
}
.region-backdrop.is-leaving {
  animation: scene-region-out 1.45s cubic-bezier(0.32, 0.04, 0.22, 1) forwards;
}
/* 퇴장 장식은 슬라이드 중 현재 자세로 정지 */
.region-backdrop.is-leaving * {
  animation-play-state: paused !important;
}

/* 지역명 스티커 전환 (이전 글자 퇴장 → 새 글자 등장 이어짐) */
.scene-sticker {
  transform-origin: 110px 38px;
}
.scene-sticker.is-sticker-out {
  animation: scene-sticker-out 0.52s cubic-bezier(0.4, 0, 0.7, 0.2) forwards;
}
.scene-sticker.is-sticker-in {
  animation: scene-sticker-in 0.62s cubic-bezier(0.22, 1.08, 0.34, 1) 0.42s both;
}

/* 기본(열림 전) 상태 */
.jeju-puff,
.jeju-speed-line,
.jeju-lighthouse-beam,
.seoul-tower-glow {
  opacity: 0;
}
.jeju-clouds-idle {
  animation: jeju-clouds-gentle 16s ease-in-out infinite alternate;
}
.jeju-car-idle {
  animation: jeju-car-breathe 2.8s ease-in-out infinite;
}

/* === 신호 후 연출 (부드러운 시동 → 급출발 → 카메라 추격 → 매끄러운 주행·지역 순환) === */
.is-driving .jeju-clouds-idle,
.is-driving .jeju-car-idle {
  animation-play-state: paused;
}
.is-driving .jeju-sun-ring {
  animation: jeju-sun-spin 48s linear infinite;
}

/* 지역별 장식 애니메이션 (해당 지역이 렌더될 때만 활성) */
.is-driving .jeju-lighthouse-beam {
  animation: jeju-beacon-pulse 3.8s ease-in-out 0.6s infinite;
}
.is-driving .seoul-tower-glow {
  animation: jeju-beacon-pulse 3.2s ease-in-out infinite;
}
.is-driving .gyeongju-petal {
  animation: scene-petal-drift 5.2s ease-in-out infinite;
}
.is-driving .petal-2 {
  animation-duration: 6s;
  animation-delay: 1.4s;
}
.is-driving .petal-3 {
  animation-duration: 5.6s;
  animation-delay: 2.8s;
}
.is-driving .jeju-boat {
  transform-origin: 318px 244px;
  animation: jeju-boat-bob 4.6s ease-in-out 1.3s infinite alternate;
}
.is-driving .jeju-boat-loop {
  animation: jeju-boat-scroll 16s linear 1.3s infinite;
}
.is-driving .jeju-bird-1 {
  animation: jeju-bird-glide 6.8s ease-in-out 0.4s infinite alternate;
}
.is-driving .jeju-bird-2 {
  animation: jeju-bird-glide 7.6s ease-in-out 0.9s infinite alternate-reverse;
}
.is-driving .jeju-bird-3 {
  animation: jeju-bird-glide 7s ease-in-out 0.6s infinite alternate;
}
.is-driving .jeju-wing-l {
  animation: jeju-wing-flap-l 0.95s ease-in-out infinite alternate;
}
.is-driving .jeju-wing-r {
  animation: jeju-wing-flap-r 0.95s ease-in-out infinite alternate;
}
.is-driving .jeju-bird-2 .jeju-wing-l,
.is-driving .jeju-bird-2 .jeju-wing-r {
  animation-duration: 0.84s;
  animation-delay: 0.2s;
}
.is-driving .jeju-bird-3 .jeju-wing-l,
.is-driving .jeju-bird-3 .jeju-wing-r {
  animation-duration: 0.88s;
  animation-delay: 0.4s;
}

/* 1~3단계: 매끄러운 시동 → 급출발 → 카메라 추격 복귀 */
.is-driving .jeju-car-travel {
  transform-origin: 156px 96px;
  animation: jeju-car-chase 3.5s linear 0s 1;
}
.is-driving .jeju-car-rev {
  transform-origin: 156px 96px;
  animation: jeju-ignition-rev 0.46s cubic-bezier(0.32, 0.84, 0.36, 1) 1;
}
/* 4단계: 차 덜컹 진폭 축소·주기 연장(더 부드럽게) */
.is-driving .jeju-car-body {
  transform-origin: 156px 96px;
  animation: jeju-car-chug 0.52s ease-in-out 0.46s infinite;
}
.is-driving .jeju-luggage {
  animation: jeju-luggage-jiggle 0.52s ease-in-out 0.54s infinite;
}
.is-driving .jeju-car-shadow {
  transform-origin: 156px 128px;
  animation: jeju-shadow-pulse 0.52s ease-in-out 0.46s infinite;
}
/* 바퀴: 일정하고 부드러운 회전 */
.is-driving .jeju-wheel-boost {
  animation: jeju-wheel-burst 0.92s cubic-bezier(0.45, 0.08, 0.65, 0.45) 0.44s 1;
}
.is-driving .jeju-wheel-spin {
  animation: jeju-wheel-turn 0.48s linear 0.44s infinite;
}
/* 강아지 귀·스카프 부드러운 바람 펄럭임 */
.is-driving .jeju-dog-ear {
  animation: jeju-ear-flutter 0.46s ease-in-out 0.46s infinite alternate;
}
.is-driving .jeju-dog-scarf {
  animation: jeju-scarf-flutter 0.4s ease-in-out 0.46s infinite alternate;
}
/* 배기 구름 */
.is-driving .jeju-puff-1 {
  animation: jeju-exhaust-pop 0.96s ease-out 0.04s infinite;
}
.is-driving .jeju-puff-2 {
  animation: jeju-exhaust-pop 0.96s ease-out 0.36s infinite;
}
.is-driving .jeju-puff-3 {
  animation: jeju-exhaust-pop 0.96s ease-out 0.68s infinite;
}

/* 2단계 급출발 속도선 (1.30s 이내 종료 유지) */
.is-driving .jeju-speed-1 { animation: jeju-speed-flash 0.34s ease-out 0.56s 2; }
.is-driving .jeju-speed-2 { animation: jeju-speed-flash 0.32s ease-out 0.64s 2; }
.is-driving .jeju-speed-3 { animation: jeju-speed-flash 0.35s ease-out 0.58s 2; }
.is-driving .jeju-speed-4 { animation: jeju-speed-flash 0.3s ease-out 0.7s 2; }
.is-driving .jeju-speed-5 { animation: jeju-speed-flash 0.32s ease-out 0.66s 2; }

/* 3~4단계 일정 속도 패럴랙스 배경 (첫 제주 방문은 퇴장까지 위치 보존) */
.is-driving .region-jeju.is-initial-jeju .jeju-far-parallax {
  animation: jeju-far-pan 1.7s cubic-bezier(0.25, 0.72, 0.35, 1) 1.3s forwards;
}
.is-driving .region-jeju.is-initial-jeju .jeju-mid-parallax {
  animation: jeju-mid-pan 1.7s cubic-bezier(0.25, 0.72, 0.35, 1) 1.3s forwards;
}
.is-driving .jeju-clouds-loop {
  animation: jeju-clouds-scroll 24s linear 1.3s infinite;
}
.is-driving .jeju-foam-surge {
  animation: jeju-foam-scroll 2.2s cubic-bezier(0.25, 0.72, 0.35, 1) 1.3s 1;
}
.is-driving .jeju-foam-loop {
  animation: jeju-foam-scroll 5.2s linear 1.3s infinite;
}
.is-driving .jeju-dash-surge {
  animation: jeju-dash-scroll 1.45s cubic-bezier(0.25, 0.72, 0.35, 1) 1.3s 1;
}
.is-driving .jeju-dash-loop {
  animation: jeju-dash-scroll 0.86s linear 1.3s infinite;
}
.is-driving .jeju-roadside-surge {
  animation: jeju-roadside-scroll 1.45s cubic-bezier(0.25, 0.72, 0.35, 1) 1.3s 1;
}
.is-driving .jeju-roadside-loop {
  animation: jeju-roadside-scroll 1.32s linear 1.3s infinite;
}
.is-driving .jeju-fg-surge {
  animation: jeju-fg-scroll 1.45s cubic-bezier(0.25, 0.72, 0.35, 1) 1.3s 1;
}
.is-driving .jeju-fg-loop {
  animation: jeju-fg-scroll 1.08s linear 1.3s infinite;
}

/* 화면 밖·숨긴 탭 정지 */
.is-paused,
.is-paused * {
  animation-play-state: paused !important;
}

/* === 키프레임 === */
@keyframes scene-fade-in {
  from { opacity: 0; }
  to { opacity: 1; }
}
@keyframes scene-opacity-ramp {
  from { opacity: var(--op-from); }
  to { opacity: var(--op-to); }
}
@keyframes scene-region-in {
  from { transform: translateX(580px); }
  to { transform: translateX(0); }
}
@keyframes scene-region-out {
  from { transform: translateX(0); }
  to { transform: translateX(-580px); }
}
@keyframes scene-sticker-out {
  0% {
    opacity: 1;
    transform: translateY(0) scaleY(1) rotate(0deg);
  }
  100% {
    opacity: 0;
    transform: translateY(6px) scaleY(0.25) rotate(3deg);
  }
}
@keyframes scene-sticker-in {
  0% {
    opacity: 0;
    transform: translateY(-8px) scaleY(0.25) rotate(-3deg);
  }
  65% {
    opacity: 1;
    transform: translateY(1px) scaleY(1.05) rotate(0.8deg);
  }
  100% {
    opacity: 1;
    transform: translateY(0) scaleY(1) rotate(0deg);
  }
}
@keyframes scene-petal-drift {
  0% {
    opacity: 0;
    transform: translate(24px, -16px) rotate(0deg);
  }
  18% {
    opacity: 0.9;
  }
  82% {
    opacity: 0.85;
  }
  100% {
    opacity: 0;
    transform: translate(-110px, 68px) rotate(-140deg);
  }
}
@keyframes jeju-clouds-gentle {
  from { transform: translateX(-5px); }
  to { transform: translateX(7px); }
}
@keyframes jeju-car-breathe {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-0.7px); }
}
@keyframes jeju-sun-spin {
  to { transform: rotate(360deg); }
}
@keyframes jeju-beacon-pulse {
  0%, 100% { opacity: 0.14; }
  48%, 55% { opacity: 0.82; }
}
@keyframes jeju-boat-bob {
  from { transform: translateY(0) rotate(-1deg); }
  to { transform: translateY(-1.6px) rotate(1.1deg); }
}
@keyframes jeju-bird-glide {
  from { transform: translate(-8px, 2px); }
  to { transform: translate(10px, -3px); }
}
@keyframes jeju-wing-flap-l {
  from { transform: rotate(-10deg); }
  to { transform: rotate(13deg); }
}
@keyframes jeju-wing-flap-r {
  from { transform: rotate(10deg); }
  to { transform: rotate(-13deg); }
}
@keyframes jeju-ignition-rev {
  0% { transform: translate(0, 0) rotate(0deg); }
  20% { transform: translate(-2.4px, -2.2px) rotate(-0.95deg); }
  42% { transform: translate(2.1px, 1.5px) rotate(0.75deg); }
  64% { transform: translate(-1.6px, -1.6px) rotate(-0.55deg); }
  84% { transform: translate(1px, 0.8px) rotate(0.3deg); }
  100% { transform: translate(0, 0) rotate(0deg); }
}
@keyframes jeju-car-chase {
  0% {
    transform: translateX(0) rotate(0deg);
    opacity: 1;
  }
  13% {
    transform: translateX(0) rotate(0deg);
    opacity: 1;
    animation-timing-function: cubic-bezier(0.35, 0, 0.25, 1);
  }
  16.5% {
    transform: translateX(-11px) rotate(-1.4deg);
    opacity: 1;
    animation-timing-function: cubic-bezier(0.52, 0.05, 0.82, 0.28);
  }
  38% {
    transform: translateX(580px) rotate(0.8deg);
    opacity: 1;
  }
  39.5% {
    transform: translateX(600px) rotate(0deg);
    opacity: 0;
  }
  41% {
    transform: translateX(-560px) rotate(0deg);
    opacity: 0;
  }
  48% {
    transform: translateX(-560px) rotate(0deg);
    opacity: 1;
    animation-timing-function: cubic-bezier(0.22, 0.86, 0.32, 1);
  }
  91% {
    transform: translateX(6px) rotate(-0.2deg);
    opacity: 1;
    animation-timing-function: ease-in-out;
  }
  100% {
    transform: translateX(0) rotate(0deg);
    opacity: 1;
  }
}
@keyframes jeju-car-chug {
  0%, 100% { transform: translateY(0.25px) rotate(0.08deg); }
  50% { transform: translateY(-0.95px) rotate(-0.16deg); }
}
@keyframes jeju-luggage-jiggle {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-0.55px); }
}
@keyframes jeju-shadow-pulse {
  0%, 100% { transform: scaleX(1); }
  50% { transform: scaleX(0.992); }
}
@keyframes jeju-wheel-burst {
  from { transform: rotate(0deg); }
  to { transform: rotate(540deg); }
}
@keyframes jeju-wheel-turn {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}
@keyframes jeju-ear-flutter {
  from { transform: rotate(-4.5deg); }
  to { transform: rotate(7.5deg); }
}
@keyframes jeju-scarf-flutter {
  from { transform: rotate(-5.5deg) scaleX(0.98); }
  to { transform: rotate(7deg) scaleX(1.03); }
}
@keyframes jeju-exhaust-pop {
  0% {
    opacity: 0;
    transform: translate(0, 0) scale(0.35);
  }
  22% {
    opacity: 0.78;
    transform: translate(-12px, -4px) scale(0.86);
  }
  100% {
    opacity: 0;
    transform: translate(-52px, -20px) scale(1.42);
  }
}
@keyframes jeju-speed-flash {
  0% {
    opacity: 0;
    transform: translateX(130px);
  }
  28% {
    opacity: 0.66;
  }
  100% {
    opacity: 0;
    transform: translateX(-240px);
  }
}
@keyframes jeju-far-pan {
  from { transform: translateX(0); }
  to { transform: translateX(-12px); }
}
@keyframes jeju-mid-pan {
  from { transform: translateX(0); }
  to { transform: translateX(-22px); }
}
@keyframes jeju-clouds-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(-660px); }
}
@keyframes jeju-foam-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(-600px); }
}
@keyframes jeju-boat-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(-680px); }
}
@keyframes jeju-dash-scroll {
  from { transform: translate(0, 0); }
  to { transform: translate(-408px, 66.64px); }
}
@keyframes jeju-roadside-scroll {
  from { transform: translate(0, 0); }
  to { transform: translate(-640px, 83px); }
}
@keyframes jeju-fg-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(-680px); }
}

/* 모션 줄이기: 제주 정지 그림 그대로, 모든 움직임·전환 끔 */
@media (prefers-reduced-motion: reduce) {
  .jeju-scene,
  .jeju-scene * {
    animation: none !important;
    transition: none !important;
  }
  .jeju-puff,
  .jeju-speed-line,
  .jeju-lighthouse-beam,
  .seoul-tower-glow,
  .gyeongju-petals,
  .jeju-tile-clone {
    opacity: 0 !important;
    display: none;
  }
}
</style>
