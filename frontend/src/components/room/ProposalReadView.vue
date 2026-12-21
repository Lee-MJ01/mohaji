<script setup>
/*
 * 확정된(잠긴) 계획안 읽기 화면 : Day 별 장소 목록 + 지도(번호 핀·Day 색 동선).
 * snapshot = GET /rooms/{id}/proposals/{pid} 응답 (days[d][block].items)
 */
import { computed, nextTick, ref, watch } from 'vue';
import { useLeafletMap } from '@/composables/useLeafletMap';
import { numIcon } from '@/utils/mapIcons';
import { dayColor } from '@/utils/constants';
import { addDays, isCustom } from '@/utils/plan';
import { fmtShort } from '@/utils/format';

const props = defineProps({ snapshot: { type: Object, required: true } });

const mapEl = ref(null);
const map = useLeafletMap(mapEl);
const curDay = ref(null); // null = 모든 Day

const nameOf = (it) => it.title || it.place?.name || '장소';
const latOf = (it) => it.latitude ?? it.place?.lat ?? null;
const lngOf = (it) => it.longitude ?? it.place?.lng ?? null;
const imgOf = (it) => it.firstImage1 || it.firstImage || '';

/** Day 마다 [{ uid, n, name, img, lat, lng, custom, region }] — 번호는 Day 안에서 1부터 */
const days = computed(() => (props.snapshot.days || []).map((blocks) => {
  let n = 0;
  return blocks.flatMap((b) => b.items.map((it) => ({
    uid: it.uid, n: ++n, name: nameOf(it), img: imgOf(it), lat: latOf(it), lng: lngOf(it), custom: isCustom(it),
  })));
}));
const dateOf = (d) => (props.snapshot.startDate ? fmtShort(addDays(String(props.snapshot.startDate).slice(0, 10), d)) : '');
const total = computed(() => days.value.reduce((a, d) => a + d.length, 0));

function draw() {
  map.clear();
  const bounds = [];
  days.value.forEach((items, d) => {
    if (curDay.value != null && curDay.value !== d) return;
    const pts = [];
    items.forEach((it) => {
      if (it.lat == null || it.lng == null) return;
      const tip = document.createElement('span');
      tip.textContent = `Day ${d + 1} · ${it.n}. ${it.name}`;
      map.addMarker([it.lat, it.lng], numIcon(it.n, dayColor(d), it.custom), { tooltip: tip });
      pts.push([it.lat, it.lng]);
      bounds.push([it.lat, it.lng]);
    });
    map.addRoute(pts, dayColor(d));
  });
  map.fitTo(bounds, { padding: [40, 40], maxZoom: 14 });
  map.invalidate();
}
watch([days, curDay], () => nextTick(() => map.whenReady(draw)), { immediate: true });
</script>

<template>
  <section class="pr-read" aria-label="확정된 일정">
    <div class="pr-list">
      <div class="pr-days" role="tablist">
        <button type="button" role="tab" :aria-selected="curDay === null" :class="{ on: curDay === null }" @click="curDay = null">전체</button>
        <button
          v-for="(_, d) in days" :key="d" type="button" role="tab" :aria-selected="curDay === d" :class="{ on: curDay === d }"
          :style="{ '--c': dayColor(d) }" @click="curDay = d"
        >Day {{ d + 1 }}</button>
      </div>
      <p v-if="!total" class="muted pr-empty">담긴 장소가 없어요.</p>
      <template v-for="(items, d) in days" :key="d">
        <div v-if="curDay === null || curDay === d" class="pr-day">
          <h4><i :style="{ background: dayColor(d) }"></i>Day {{ d + 1 }}<small v-if="dateOf(d)"> · {{ dateOf(d) }}</small><small> · {{ items.length }}곳</small></h4>
          <p v-if="!items.length" class="muted pr-empty">쉬는 날이에요.</p>
          <ol>
            <li v-for="it in items" :key="it.uid">
              <span class="n" :style="{ '--c': dayColor(d) }">{{ it.n }}</span>
              <img v-if="it.img" :src="it.img" alt="" loading="lazy">
              <span v-else class="ph">{{ it.custom ? '📍' : '🏞️' }}</span>
              <span class="nm">{{ it.name }}<small v-if="it.custom" class="tag">직접</small></span>
            </li>
          </ol>
        </div>
      </template>
    </div>
    <div class="pr-map"><div ref="mapEl" class="map"></div></div>
  </section>
</template>

<style scoped>
.pr-read { display: grid; grid-template-columns: minmax(0, 340px) minmax(0, 1fr); gap: 0; margin-top: 16px; background: var(--lining); border: var(--bd-case); border-radius: var(--r-xl); box-shadow: var(--ledge); overflow: hidden; height: min(640px, calc(100vh - 220px)); min-height: 420px; }
.pr-list { overflow: auto; padding: 14px; border-right: 2px solid var(--case); }
.pr-map { position: relative; min-height: 0; }
.pr-map > .map { position: absolute; inset: 0; }
.pr-days { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 10px; }
.pr-days button { border: 1.5px solid var(--line); border-bottom: 2px solid var(--c, var(--line)); background: var(--white); color: var(--navy); border-radius: var(--r-btn); padding: 4px 12px; font-weight: 700; font-size: 13px; cursor: pointer; }
.pr-days button:hover { border-color: var(--case); }
.pr-days button.on { background: var(--case); border-color: var(--case); color: var(--white); }
.pr-day + .pr-day { margin-top: 14px; }
.pr-day h4 { display: flex; align-items: center; gap: 6px; font-size: 15px; margin: 0 0 6px; }
.pr-day h4 i { width: 10px; height: 10px; border-radius: 3px; display: inline-block; }
.pr-day h4 small { color: var(--navy-2); font-weight: 500; }
.pr-day ol { list-style: none; margin: 0; padding: 0 0 6px; display: grid; gap: 12px; }
.pr-day li { display: grid; grid-template-columns: 26px 40px minmax(0, 1fr); align-items: center; gap: 8px; padding: 6px 8px; border: 1.5px solid var(--line); border-radius: var(--r); background: var(--white); box-shadow: var(--ledge); }
.pr-day .n { font-weight: 800; color: color-mix(in srgb, var(--c, var(--case)) 55%, var(--navy)); text-align: center; }
.pr-day img, .pr-day .ph { width: 40px; height: 40px; border-radius: 8px; object-fit: cover; border: 1px solid var(--line); display: grid; place-items: center; background: var(--case-s); }
.pr-day .nm { font-weight: 700; font-size: 14px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pr-day .tag { margin-left: 6px; font-size: 11px; font-weight: 700; padding: 0 6px; }
.pr-empty { font-size: 13px; padding: 4px 2px; }
@media (max-width: 767px) {
  .pr-read { grid-template-columns: minmax(0, 1fr); height: auto; }
  .pr-map { height: 320px; order: -1; border-bottom: 2px solid var(--case); }
  .pr-list { border-right: 0; max-height: none; }
}
</style>
