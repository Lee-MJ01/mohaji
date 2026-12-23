<script setup>
import { computed, nextTick, ref, watch } from 'vue';
import { useLeafletMap } from '@/composables/useLeafletMap';
import { dayColor } from '@/utils/constants';
import { haversineKm } from '@/utils/geo';
import { numIcon } from '@/utils/mapIcons';

// AI 초안 지도 미리보기 (F3) : 일차별 번호 핀과 동선 선을 보여 주고, 일차별로 걸러 볼 수 있다
const props = defineProps({
  days: { type: Array, default: () => [] },
  /** 여러 도시 초안일 때 일차별 지역 목록 (비어 있으면 일차 번호만 표시) */
  dayRegions: { type: Array, default: () => [] },
  /** "dayNo:seq" 형식으로 특정 장소를 지도에서 강조·이동 */
  focusKey: { type: String, default: '' },
});

const INTERCITY_SPLIT_KM = 100;

const open = ref(true);
const selectedDay = ref(0); // 0 = 전체, 1..N = 해당 일차
const mapEl = ref(null);
const map = useLeafletMap(mapEl, { center: [36.35, 127.8], zoom: 7 });

const plottedDays = computed(() => (props.days || [])
  .map((day) => {
    const items = (day.items || []).filter((it) => Number.isFinite(Number(it.lat)) && Number.isFinite(Number(it.lng)));
    const city = props.dayRegions?.[day.dayNo - 1]?.name || '';
    return { dayNo: day.dayNo, city, color: dayColor(Math.max(0, (day.dayNo || 1) - 1)), items };
  })
  .filter((d) => d.items.length > 0));

const visibleDays = computed(() => (selectedDay.value === 0
  ? plottedDays.value
  : plottedDays.value.filter((d) => d.dayNo === selectedDay.value)));

let markersByKey = new Map();

function draw(fit = true) {
  map.clear();
  markersByKey = new Map();
  const bounds = [];
  visibleDays.value.forEach((day) => {
    // 같은 일차 안에서만 선을 잇고, 도시 사이처럼 100km 를 넘는 구간은 직선으로 잇지 않는다
    let seg = [];
    day.items.forEach((it) => {
      const pt = [Number(it.lat), Number(it.lng)];
      bounds.push(pt);
      if (seg.length && haversineKm(seg[seg.length - 1], pt) > INTERCITY_SPLIT_KM) {
        if (seg.length > 1) map.addRoute(seg, day.color, { weight: 3, opacity: 0.85, dashArray: '4 6' });
        seg = [pt];
      } else {
        seg.push(pt);
      }
      const tip = document.createElement('span');
      tip.textContent = `${day.dayNo}일차 · ${it.seq}. ${it.name}${it.time ? ` (${it.time})` : ''}`;
      const marker = map.addMarker(pt, numIcon(it.seq, day.color), { tooltip: tip });
      if (marker) markersByKey.set(`${day.dayNo}:${it.seq}`, { marker, pt });
    });
    if (seg.length > 1) {
      map.addRoute(seg, day.color, { weight: 3, opacity: 0.85, dashArray: '4 6' });
    }
  });
  if (fit && bounds.length) {
    map.fitTo(bounds, { padding: [32, 32], maxZoom: 14 });
  }
}

watch(
  [() => props.days, selectedDay],
  () => {
    if (selectedDay.value !== 0 && !plottedDays.value.some((d) => d.dayNo === selectedDay.value)) {
      selectedDay.value = 0;
    }
    if (open.value) map.whenReady(() => draw(true));
  },
  { deep: true, immediate: true },
);

watch(open, async (shown) => {
  if (!shown) return;
  await nextTick();
  map.whenReady(() => {
    draw(true);
    map.invalidate();
  });
});

watch(() => props.focusKey, async (key) => {
  if (!key) return;
  const dayNo = Number(key.split(':')[0]);
  if (selectedDay.value !== 0 && selectedDay.value !== dayNo) selectedDay.value = 0;
  if (!open.value) {
    open.value = true;
    await nextTick();
  }
  map.whenReady(() => {
    const hit = markersByKey.get(key);
    if (!hit) return;
    map.setView(hit.pt, 14);
    hit.marker.openTooltip?.();
  });
});
</script>

<template>
  <div v-if="plottedDays.length" class="ai-map-wrap">
    <div class="ai-map-bar">
      <div class="ai-map-days" role="group" aria-label="지도 일차 선택">
        <button type="button" class="ai-map-chip" :class="{ on: selectedDay === 0 }" @click="selectedDay = 0">전체</button>
        <button v-for="d in plottedDays" :key="d.dayNo" type="button" class="ai-map-chip"
                :class="{ on: selectedDay === d.dayNo }" @click="selectedDay = d.dayNo">
          <i class="ai-map-dot" :style="{ background: d.color }" aria-hidden="true"></i>{{ d.city ? `${d.dayNo}일차 ${d.city}` : `${d.dayNo}일차` }}
        </button>
      </div>
      <button type="button" class="btn btn-ghost btn-sm ai-map-toggle" :aria-expanded="open" @click="open = !open">
        {{ open ? '🗺 지도 접기' : '🗺 지도 보기' }}
      </button>
    </div>
    <div v-show="open" class="ai-map-frame">
      <div ref="mapEl" class="map ai-map-canvas" aria-label="AI 일정 초안 지도 미리보기"></div>
    </div>
  </div>
</template>

<style scoped>
.ai-map-wrap {
  display: grid;
  gap: 8px;
  padding: 10px;
  background: var(--paper);
  border: 1.5px solid var(--line);
  border-radius: var(--r);
}
.ai-map-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
.ai-map-days {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.ai-map-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 10px;
  border: 1.5px solid var(--line);
  border-radius: 999px;
  background: var(--white);
  font-size: 12.5px;
  font-weight: 700;
  color: var(--ink);
  cursor: pointer;
}
.ai-map-chip.on {
  background: var(--mustard);
}
.ai-map-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  border: 1px solid var(--line);
  display: inline-block;
}
.ai-map-toggle {
  height: 28px;
  padding: 0 10px;
  font-size: 12.5px;
}
.ai-map-frame {
  height: 250px;
  border: 1.5px solid var(--line);
  border-radius: 10px;
  overflow: hidden;
  background: var(--white);
}
.ai-map-canvas {
  width: 100%;
  height: 100%;
}
@media (max-width: 640px) {
  .ai-map-frame { height: 210px; }
}
</style>
