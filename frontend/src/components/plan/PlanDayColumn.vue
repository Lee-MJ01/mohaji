<script setup>
import { computed, ref } from 'vue';
import { useSortable } from '@/composables/useSortable';
import { dayColor } from '@/utils/constants';
import { dayItems, dayKm } from '@/utils/plan';
import RegionBlock from './RegionBlock.vue';

// 에디터의 Day 한 칸 : 지역 블록 목록 (블록 머리를 잡고 블록째 드래그, Day 사이도 가능)
const props = defineProps({
  d: { type: Number, required: true },
  label: { type: String, required: true },
  /** 이 Day 의 날짜 "YYYY-MM-DD" */
  date: { type: String, default: '' },
  blocks: { type: Array, required: true },
  /** 블록별 prevBlock() 결과 */
  links: { type: Array, required: true },
  defaultMode: { type: String, default: 'TRANSIT' },
  /** 활성 블록 uid (장소를 담을 곳) */
  activeUid: { type: String, default: null },
  /** 블록 uid → { 도착 장소 uid → { leg, res } } */
  legsByBlock: { type: Object, default: () => ({}) },
  optimizingUid: { type: String, default: null },
  /** 도착 블록 uid → 교통편 */
  transits: { type: Object, default: () => ({}) },
  /** 블록 uid → { in, out } 역까지 가는 길 */
  accessByBlock: { type: Object, default: () => ({}) },
  /** buildSchedule() 결과 */
  schedule: { type: Object, default: () => ({ items: {}, blocks: {} }) },
});
const emit = defineEmits(['moved', 'block-moved', 'remove', 'update', 'activate', 'mode', 'leg-mode', 'pin', 'optimize', 'transit', 'relocate', 'choose', 'preview']);

const listEl = ref(null);
const items = computed(() => dayItems(props.blocks));
// 블록마다 Day 안 번호를 이어서 매긴다
const starts = computed(() => {
  let n = 1;
  return props.blocks.map((b) => { const s = n; n += b.items.length; return s; });
});

useSortable(listEl, {
  group: 'blocks', handle: '.block-head', draggable: '.region-block', filter: 'input,button,select',
  onMoved: ({ fromEl, toEl, oldIndex, newIndex }) => emit('block-moved', {
    fromDay: Number(fromEl.dataset.d), toDay: Number(toEl.dataset.d), oldIndex, newIndex,
  }),
});
</script>

<template>
  <div class="day-block" :data-day-block="d" :style="{ '--c': dayColor(d) }">
    <h4>
      <i></i>Day {{ d + 1 }} · {{ label }}
      <small>{{ items.length }}곳{{ items.length > 1 ? ` · ${dayKm(items).toFixed(1)}km` : '' }}</small>
    </h4>
    <div ref="listEl" class="blocks" :data-d="d">
      <RegionBlock v-for="(blk, b) in blocks" :key="blk.uid" :d="d" :b="b" :block="blk" :link="links[b]"
                   :default-mode="defaultMode" :active="blk.uid === activeUid" :start="starts[b]"
                   :legs="legsByBlock[blk.uid] || {}" :optimizing="optimizingUid === blk.uid" :transit="transits[blk.uid] || null" :date="date"
                   :access="accessByBlock[blk.uid] || {}" :times="schedule.items" :sched="schedule.blocks[blk.uid] || {}"
                   @moved="(e) => emit('moved', e)" @remove="(...a) => emit('remove', ...a)" @update="(...a) => emit('update', ...a)"
                   @activate="(...a) => emit('activate', ...a)" @mode="(...a) => emit('mode', ...a)"
                   @leg-mode="(...a) => emit('leg-mode', ...a)" @pin="(...a) => emit('pin', ...a)" @optimize="(...a) => emit('optimize', ...a)"
                   @transit="(...a) => emit('transit', ...a)" @relocate="(...a) => emit('relocate', ...a)"
                   @choose="(...a) => emit('choose', ...a)" @preview="(p) => emit('preview', p)" />
    </div>
  </div>
</template>
