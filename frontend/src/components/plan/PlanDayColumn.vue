<script setup>
import { ref } from 'vue';
import { useSortable } from '@/composables/useSortable';
import { dayColor } from '@/utils/constants';
import { dayKm } from '@/utils/plan';
import { won } from '@/utils/format';

// 에디터의 Day 한 칸 : 장소 목록(드래그 가능) + 펼침 상세(시각·비용·메모) + 빼기
defineProps({
  d: { type: Number, required: true },
  label: { type: String, required: true },
  items: { type: Array, required: true },
});
const emit = defineEmits(['moved', 'remove', 'change']);

const listEl = ref(null);
const openUid = ref(null);

// Day 사이 이동은 같은 group('plan') 이름으로 가능. 열 번호는 data-d 로 알아낸다
useSortable(listEl, {
  onMoved: ({ fromEl, toEl, oldIndex, newIndex }) => emit('moved', {
    fromDay: Number(fromEl.dataset.d), toDay: Number(toEl.dataset.d), oldIndex, newIndex,
  }),
});

const toggle = (uid) => { openUid.value = openUid.value === uid ? null : uid; };
const onCost = (it, v) => { it.cost = v === '' ? null : Math.max(0, Number(v)); emit('change'); };
const onField = (it, f, v) => { it[f] = v || null; emit('change'); };
</script>

<template>
  <div class="day-block" :data-day-block="d" :style="{ '--c': dayColor(d) }">
    <h4>
      <i></i>Day {{ d + 1 }} · {{ label }}
      <small>{{ items.length }}곳{{ items.length > 1 ? ` · ${dayKm(items).toFixed(1)}km` : '' }}</small>
    </h4>
    <div ref="listEl" class="stops" :data-d="d">
      <div v-for="(it, i) in items" :key="it.uid" class="stop" :style="{ '--c': dayColor(d) }">
        <span class="n">{{ i + 1 }}</span>
        <img v-if="it.firstImage1" :src="it.firstImage1" alt="" @error="$event.target.style.visibility = 'hidden'">
        <img v-else alt="" style="visibility:hidden">
        <div>
          <b style="cursor:pointer" @click="toggle(it.uid)">{{ it.title }}</b>
          <small>{{ it.visitTime || '시간 미정' }}{{ it.cost ? ' · ' + won(it.cost) : '' }}</small>
        </div>
        <button class="x" type="button" title="빼기" aria-label="빼기" @click="emit('remove', d, i)">✕</button>
        <div class="stop-detail" :class="{ hidden: openUid !== it.uid }">
          <input type="time" :value="it.visitTime || ''" aria-label="방문 시각" @input="onField(it, 'visitTime', $event.target.value)">
          <input type="number" min="0" step="1000" :value="it.cost ?? ''" placeholder="비용" aria-label="비용" @input="onCost(it, $event.target.value)">
          <input class="memo" maxlength="300" :value="it.memo || ''" placeholder="메모" aria-label="메모" @input="onField(it, 'memo', $event.target.value)">
        </div>
      </div>
    </div>
  </div>
</template>
