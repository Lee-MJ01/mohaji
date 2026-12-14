<script setup>
import { computed, ref } from 'vue';
import { useSortable } from '@/composables/useSortable';
import { useAuthStore } from '@/stores/auth';
import { dayColor } from '@/utils/constants';
import { dayItems, dayKm, modeOf } from '@/utils/plan';
import { fmtMinutes, routeStepLines, routeSummary } from '@/utils/route';
import { fmtClock } from '@/utils/schedule';
import RegionBlock from './RegionBlock.vue';
import RouteOptionsPanel from './RouteOptionsPanel.vue';

// 에디터의 Day 한 칸 : 지역 블록 목록 (블록 머리를 잡고 블록째 드래그, Day 사이도 가능)
const props = defineProps({
  d: { type: Number, required: true },
  label: { type: String, required: true },
  /** 이 Day 의 날짜 "YYYY-MM-DD" */
  date: { type: String, default: '' },
  blocks: { type: Array, required: true },
  dayLabels: { type: Array, default: () => [] },
  draggingFrom: { type: Number, default: null },
  /** 블록별 prevBlock() 결과 */
  links: { type: Array, required: true },
  defaultMode: { type: String, default: 'TRANSIT' },
  /** 활성 블록 uid (장소를 담을 곳) */
  activeUid: { type: String, default: null },
  /** 블록 uid → { 도착 장소 uid → { leg, res } } */
  legsByBlock: { type: Object, default: () => ({}) },
  optimizingUid: { type: String, default: null },
  /** 이 Day 전체 최적화 중 */
  optimizingDay: { type: Boolean, default: false },
  /** 이 Day 출발 시각 "HH:mm" ('' = 계획의 하루 시작 defaultStart) */
  dayStart: { type: String, default: '' },
  defaultStart: { type: String, default: '09:00' },
  /** 도착 블록 uid → 교통편 */
  transits: { type: Object, default: () => ({}) },
  /** 블록 uid → { in, out } 역까지 가는 길 */
  accessByBlock: { type: Object, default: () => ({}) },
  /** buildSchedule() 결과 */
  schedule: { type: Object, default: () => ({ items: {}, blocks: {} }) },
  /** 이 Day 에서 출발하면 { name, addr, time } (출발지 → 첫 장소 구간은 첫 블록 구간 칩) */
  origin: { type: Object, default: null },
  /** 이 Day 에 돌아오면 { name, addr, time, leg(같은 지역) | block·link(다른 지역 — 연결 카드) } */
  ret: { type: Object, default: null },
  /** 관광지 번호 → 영업시간·휴무일 캐시 (F4·D6) */
  hoursByNo: { type: Object, default: () => ({}) },
});
const emit = defineEmits(['moved', 'block-moved', 'block-drag', 'remove', 'update', 'activate', 'mode', 'leg-mode', 'pin', 'optimize', 'optimize-day', 'day-start', 'transit', 'relocate', 'choose', 'preview', 'return-choose', 'parking-loaded', 'focus-parking']);

const guest = !useAuthStore().isLoggedIn; // 서버 길찾기가 필요하다
/** 마지막 장소 → 귀가지 (같은 지역) 구간 한 줄 */
const retLeg = computed(() => {
  const v = props.ret?.leg;
  if (!v) return '';
  const how = v.res.chosen && !retSteps.value.length ? routeSummary(v.res) : ''; // 단계는 아래 줄에 하나씩
  return `${modeOf(v.res.mode).em}${how ? ` ${how}` : ''} ${v.res.estimated ? '약 ' : ''}${fmtMinutes(v.res.minutes)} · ${(v.res.meters / 1000).toFixed(1)}km`;
});
const retSteps = computed(() => (props.ret?.leg?.res.chosen ? routeStepLines(props.ret.leg.res) : []));
/** 귀가 구간 "이동 방법" 패널 펼침 */
const retOpen = ref(false);
function chooseReturn(choice) {
  emit('return-choose', choice);
  emit('preview', null);
  retOpen.value = false;
}
const listEl = ref(null);
const items = computed(() => dayItems(props.blocks));
/** Day 최적화 버튼 : 장소 3곳 이상이고 2곳 이상 담긴 블록이 있을 때 */
const canOptimize = computed(() => items.value.length >= 3 && props.blocks.some((b) => b.items.length >= 2));
// 블록마다 Day 안 번호를 이어서 매긴다
const starts = computed(() => {
  let n = 1;
  return props.blocks.map((b) => { const s = n; n += b.items.length; return s; });
});

useSortable(listEl, {
  group: 'blocks', handle: '.block-head', draggable: '.region-block', filter: 'input,button,select',
  forceFallback: window.matchMedia?.('(pointer: fine)').matches ?? false,
  fallbackTolerance: 4,
  onDragging: (dragging) => emit('block-drag', dragging ? props.d : null),
  onMoved: ({ fromEl, toEl, oldIndex, newIndex }) => emit('block-moved', {
    fromDay: Number(fromEl.dataset.d), toDay: Number(toEl.dataset.d), oldIndex, newIndex,
  }),
});
</script>

<template>
  <div class="day-block" :data-day-block="d" :style="{ '--c': dayColor(d) }">
    <h4>
      <i></i>Day {{ d + 1 }} · {{ label }}
      <small title="장소 사이 직선거리 합계예요 (구간 칩은 도로 기준 거리)">{{ items.length }}곳{{ items.length > 1 ? ` · 직선 ${dayKm(items).toFixed(1)}km` : '' }}</small>
      <button v-if="canOptimize" class="btn btn-sm opt-btn day-opt" type="button" :disabled="optimizingDay || guest"
              :title="guest ? '로그인하면 볼 수 있어요' : '블록마다 도착역·앞 블록·전날 숙소에서 이어지게, 다음 출발역 쪽으로 끝나게 순서를 바꿔요 (지역 순서·📌·방문 시각은 그대로)'"
              @click="emit('optimize-day', d)">
        {{ optimizingDay ? '계산 중…' : '✨ Day 최적화' }}
      </button>
    </h4>
    <label class="day-start" :class="{ own: !!dayStart }" title="이 날 숙소 등에서 떠나는 시각 · 비우면 계획의 하루 시작">
      🏨 출발
      <input :name="'day-start-' + d" type="time" :value="dayStart || defaultStart" aria-label="이 날 출발 시각" @change="emit('day-start', d, $event.target.value)">
      <button v-if="dayStart" type="button" class="linkish" title="계획의 하루 시작으로" @click="emit('day-start', d, '')">기본({{ defaultStart }})으로</button>
      <small v-else class="muted">기본</small>
    </label>
    <p v-if="origin" class="endpoint-stop" :title="origin.addr || ''">
      <span class="ep-ic" aria-hidden="true">🏠</span>
      <b>{{ origin.name }}</b> 출발<small v-if="origin.time != null"> · {{ fmtClock(origin.time) }}</small>
    </p>
    <div ref="listEl" class="blocks" :class="{ 'drop-ready': draggingFrom !== null && draggingFrom !== d }" :data-d="d">
      <RegionBlock v-for="(blk, b) in blocks" :key="blk.uid" :d="d" :b="b" :block="blk" :link="links[b]"
                   :default-mode="defaultMode" :active="blk.uid === activeUid" :start="starts[b]"
                   :legs="legsByBlock[blk.uid] || {}" :optimizing="optimizingUid === blk.uid" :transit="transits[blk.uid] || null" :date="date"
                   :access="accessByBlock[blk.uid] || {}" :times="schedule.items" :sched="schedule.blocks[blk.uid] || {}"
                   :hours-by-no="hoursByNo" :day-labels="dayLabels"
                   @move-day="(toDay) => emit('block-moved', { fromDay: d, toDay, oldIndex: b })"
                   @moved="(e) => emit('moved', e)" @remove="(...a) => emit('remove', ...a)" @update="(...a) => emit('update', ...a)"
                   @activate="(...a) => emit('activate', ...a)" @mode="(...a) => emit('mode', ...a)"
                   @leg-mode="(...a) => emit('leg-mode', ...a)" @pin="(...a) => emit('pin', ...a)" @optimize="(...a) => emit('optimize', ...a)"
                   @transit="(...a) => emit('transit', ...a)" @relocate="(...a) => emit('relocate', ...a)"
                   @choose="(...a) => emit('choose', ...a)" @preview="(p) => emit('preview', p)"
                   @parking-loaded="(e) => emit('parking-loaded', e)" @focus-parking="(e) => emit('focus-parking', e)" />
    </div>
    <template v-if="ret">
      <!-- 다른 지역이면 연결 카드(교통편 고르기)까지 — 귀가 가짜 블록은 b = -1 -->
      <RegionBlock v-if="ret.block" endpoint :d="d" :b="-1" :block="ret.block" :link="ret.link" :default-mode="defaultMode"
                   :transit="transits[ret.block.uid] || null" :date="date" :access="accessByBlock[ret.block.uid] || {}"
                   :times="schedule.items" :sched="schedule.blocks[ret.block.uid] || {}"
                   @transit="(...a) => emit('transit', ...a)" @relocate="(...a) => emit('relocate', ...a)"
                   @choose="(...a) => emit('choose', ...a)" @preview="(p) => emit('preview', p)"
                   @parking-loaded="(e) => emit('parking-loaded', e)" @focus-parking="(e) => emit('focus-parking', e)" />
      <template v-else>
        <button v-if="retLeg" type="button" class="leg endpoint-leg" :class="{ est: ret.leg.res.estimated, chosen: ret.leg.res.chosen, open: retOpen }"
                :style="{ '--c': dayColor(d) }" :aria-expanded="retOpen"
                :title="(ret.leg.res.chosen ? '직접 고른 경로예요' : '자동 : 가장 빠른 경로예요') + ' · 눌러서 돌아가는 방법을 보고 고를 수 있어요'"
                @click="retOpen = !retOpen">
          <span class="leg-text">
            <span>{{ retLeg }}</span>
            <span v-for="(line, k) in retSteps" :key="k" class="leg-step">{{ line }}</span>
          </span>
          <small>{{ retOpen ? '▴' : '이동 방법 ▾' }}</small>
        </button>
        <RouteOptionsPanel v-if="retLeg && retOpen" :leg="ret.leg.leg" :from-name="ret.leg.leg.from.title" :to-name="ret.name"
                           @choose="chooseReturn" @auto="chooseReturn(null)" @preview="(p) => emit('preview', p)" @close="retOpen = false" />
        <p class="endpoint-stop" :title="ret.addr || ''">
          <span class="ep-ic" aria-hidden="true">🏁</span>
          <b>{{ ret.name }}</b> 도착<small v-if="ret.time != null"> · {{ fmtClock(ret.time) }}</small>
        </p>
      </template>
    </template>
  </div>
</template>

<style scoped>
.blocks.drop-ready {
  outline: 2px dashed var(--forest);
  outline-offset: -2px;
  border-radius: 12px;
  background: var(--forest-s);
}
</style>
