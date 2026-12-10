<script setup>
import { computed } from 'vue';
import { won } from '@/utils/format';
import { PLACE_KINDS, dayItems, isCustom, kakaoPlaceUrl, modeOf, returnPlace } from '@/utils/plan';
import { fmtMinutes, routeSummary } from '@/utils/route';
import { fmtClock } from '@/utils/schedule';
import { checkHoursWarning } from '@/utils/hours';
import { transitLine, transitStaleReason } from '@/utils/transit';
import ExternalMapLinks from '@/components/common/ExternalMapLinks.vue';

// 계획 보기의 하루 구간. 왼쪽 시간 축(번호 원 + 세로선) + 오른쪽 카드. 이동 정보는 카드 사이 작은 줄
const props = defineProps({
  d: { type: Number, required: true },
  blocks: { type: Array, required: true },
  color: { type: String, default: '#ff6f59' },
  dateLabel: { type: String, default: '' },
  dateIso: { type: String, default: '' },
  plan: { type: Object, required: true },
  links: { type: Array, default: () => [] },
  transits: { type: Object, default: () => ({}) },
  schedule: { type: Object, default: () => ({ items: {}, blocks: {} }) },
  legRes: { type: Object, default: () => ({ inner: {}, access: {} }) },
  hoursByNo: { type: Object, default: () => ({}) },
  weather: { type: Object, default: null },
  originDay: { type: Number, default: -1 },
  returnDay: { type: Number, default: -1 },
  returnBlock: { type: Object, default: null },
  active: { type: Boolean, default: false },
});
const emit = defineEmits(['hover-stop']);

const count = computed(() => dayItems(props.blocks).length);
/** 이 날 첫 장소 ~ 마지막 장소 시간대 */
const span = computed(() => {
  const mine = props.blocks.map((b) => props.schedule.blocks?.[b.uid]).filter((s) => s?.start != null);
  if (!mine.length) return '';
  return `${fmtClock(mine[0].start)}–${fmtClock(mine[mine.length - 1].end)}`;
});
const modes = computed(() => {
  const names = [...new Set(props.blocks.map((b) => modeOf(b.mode || props.plan.defaultMode)).map((m) => `${m.em} ${m.name}`))];
  return names.join(' · ');
});
const startOf = (b) => props.blocks.slice(0, b).reduce((a, x) => a + x.items.length, 1);

function stopTime(it) {
  const t = props.schedule.items?.[it.uid];
  if (!t) return '시간 미정';
  return [`${t.fixed ? '🔒' : ''}${fmtClock(t.arrive)} 도착`, t.night ? '숙박' : t.stay ? fmtMinutes(t.stay) : '잠깐',
    t.late ? `⚠ ${fmtMinutes(t.late)} 늦음` : ''].filter(Boolean).join(' · ');
}
const endTime = (uid, key) => { const t = props.schedule.items?.[uid]; return t ? ` · ${fmtClock(t[key])}` : ''; };
const blockTime = (blk) => {
  const s = props.schedule.blocks?.[blk.uid];
  return s?.start != null ? `⏱ ${fmtClock(s.start)}–${fmtClock(s.end)} · ` : '';
};
const prevName = (p) => (p?.endpoint ? `🏠 ${p.items[0]?.title}` : p?.name || '');
const hoursWarn = (it) => checkHoursWarning(it?.attractionNo ? props.hoursByNo[it.attractionNo] : null, props.dateIso, props.schedule.items?.[it.uid]);
const staleText = (t, prev, blk) => ({ region: '⚠ 블록 순서가 바뀌었어요', date: '⚠ 교통편 날짜가 이 날과 맞지 않아요' })[transitStaleReason(t, prev, blk, props.dateIso)];
const transitMeta = (t) => [t.minutes != null ? fmtMinutes(t.minutes) : '', t.fare ? won(t.fare) : ''].filter(Boolean).join(' · ');
function legLine(r) {
  if (!r) return '';
  const m = modeOf(r.mode);
  const how = r.chosen ? routeSummary(r) : '';
  const head = how ? (how.startsWith('🚇') || how.startsWith('🚌') ? how : `${m.em} ${how}`) : `${m.em} ${m.name}`;
  const km = r.meters != null ? ` · ${(r.meters / 1000).toFixed(1)}km` : '';
  const fare = r.fare ? ` · ${won(r.fare)}` : '';
  return `${head} · ${r.estimated ? '약 ' : ''}${fmtMinutes(r.minutes)}${km}${fare}`;
}
</script>

<template>
  <section class="day-sec" :class="{ active }" :data-day-block="d" :style="{ '--c': color }">
    <header class="day-head">
      <i class="day-dot" aria-hidden="true"></i>
      <h2>Day {{ d + 1 }} <span class="day-date">{{ dateLabel }}</span></h2>
      <span class="day-meta">
        {{ count }}곳<template v-if="span"> · {{ span }}</template><template v-if="modes"> · {{ modes }}</template>
        <template v-if="weather"> · <span :title="weather.title">{{ weather.text }}</span></template>
      </span>
    </header>

    <p v-if="originDay === d" class="endpoint-row" :title="plan.origin.addr || ''">
      <span aria-hidden="true">🏠</span><b>{{ plan.origin.name }}</b> 출발<small>{{ endTime('@origin', 'depart') }}</small>
    </p>

    <div v-for="(blk, b) in blocks" :key="blk.uid" class="region">
      <div v-if="links[b]?.prev && !links[b].same" class="region-link" :class="{ empty: !transits[blk.uid] }">
        <template v-if="transits[blk.uid]">
          <span>{{ transitLine(transits[blk.uid]) }}</span>
          <small>{{ staleText(transits[blk.uid], links[b].prev, blk) || transitMeta(transits[blk.uid]) }}</small>
          <small v-if="schedule.blocks?.[blk.uid]?.leaveBy != null && !staleText(transits[blk.uid], links[b].prev, blk)" class="access">
            ↳ {{ fmtClock(schedule.blocks[blk.uid].leaveBy) }}까지 {{ transits[blk.uid].fromName || '출발지' }}로 출발{{ legRes.access[blk.uid]?.in ? ` (${fmtMinutes(legRes.access[blk.uid].in.minutes)})` : '' }}
          </small>
          <small v-if="legRes.access[blk.uid]?.out && !staleText(transits[blk.uid], links[b].prev, blk)" class="access">
            ↳ {{ transits[blk.uid].toName || '도착지' }} → {{ blk.items[0]?.title || blk.name }} · {{ legLine(legRes.access[blk.uid].out) }}
          </small>
        </template>
        <span v-else>🧭 {{ prevName(links[b].prev) }} → {{ blk.name }}</span>
      </div>
      <div class="region-head">
        <b>📍 {{ blk.name }}<small v-if="b === 0 && links[b]?.same"> (이어서)</small></b>
        <small class="meta">{{ blockTime(blk) }}{{ blk.items.length }}곳 · {{ modeOf(blk.mode || plan.defaultMode).em }} {{ modeOf(blk.mode || plan.defaultMode).name }}</small>
      </div>

      <ol class="stops">
        <li v-for="(it, i) in blk.items" :key="it.itemId" class="stop-li">
          <div v-if="i > 0 && legRes.inner[it.uid]" class="leg-row" :class="{ est: legRes.inner[it.uid].estimated }">
            <span>{{ legLine(legRes.inner[it.uid]) }}</span>
            <ExternalMapLinks class="no-print" :to="it" :from="blk.items[i - 1]" :mode="legRes.inner[it.uid].mode" label="" compact />
          </div>
          <div class="stop-row" :data-uid="it.uid" @mouseenter="emit('hover-stop', it.uid)" @mouseleave="emit('hover-stop', null)">
            <span class="stop-n" aria-hidden="true">{{ startOf(b) + i }}</span>
            <article class="stop-card">
              <img v-if="it.firstImage1" :src="it.firstImage1" alt="" width="96" height="96" loading="lazy" @error="$event.target.style.visibility = 'hidden'">
              <span v-else-if="isCustom(it)" class="stop-kind" aria-hidden="true">{{ PLACE_KINDS[it.place.kind]?.em || '📍' }}</span>
              <span v-else class="stop-kind" aria-hidden="true">📍</span>
              <div class="stop-body">
                <b class="stop-title">
                  <template v-if="isCustom(it)"><a v-if="kakaoPlaceUrl(it)" :href="kakaoPlaceUrl(it)" target="_blank" rel="noopener noreferrer">{{ it.title }}</a><template v-else>{{ it.title }}</template><em class="custom-badge">직접</em></template>
                  <RouterLink v-else :to="`/attractions/${it.attractionNo}`">{{ it.title }}</RouterLink>
                </b>
                <small class="stop-time">{{ stopTime(it) }}{{ it.cost ? ' · ' + won(it.cost) : '' }}</small>
                <small v-if="hoursWarn(it).closedWarning" class="hours-warn" :title="hoursWarn(it).restDate || '휴무일 안내'">
                  ⚠ {{ hoursWarn(it).closedWarning }}<template v-if="hoursWarn(it).restDate"> ({{ hoursWarn(it).restDate }})</template>
                </small>
                <small v-if="hoursWarn(it).breakWarning" class="hours-warn break" :title="hoursWarn(it).openHours || '브레이크타임 안내'">
                  ⏰ {{ hoursWarn(it).breakWarning }}
                </small>
                <span v-if="it.memo" class="stop-memo">📝 {{ it.memo }}</span>
              </div>
              <div class="stop-ext no-print">
                <ExternalMapLinks :to="it" :from="i > 0 ? blk.items[i - 1] : null" :mode="legRes.inner[it.uid]?.mode || blk.mode || plan.defaultMode" label="🧭 길찾기" compact />
              </div>
            </article>
          </div>
        </li>
      </ol>
    </div>

    <template v-if="returnDay === d">
      <div v-if="returnBlock" class="region-link" :class="{ empty: !transits.RETURN }">
        <template v-if="transits.RETURN"><span>{{ transitLine(transits.RETURN) }}</span><small>{{ transitMeta(transits.RETURN) }}</small></template>
        <span v-else>🧭 {{ blocks[blocks.length - 1]?.name }} → 🏠 {{ returnPlace(plan).name }}</span>
      </div>
      <div v-else-if="legRes.inner['@return']" class="leg-row end" :class="{ est: legRes.inner['@return'].estimated }">
        <span>{{ legLine(legRes.inner['@return']) }}</span>
      </div>
      <p class="endpoint-row" :title="returnPlace(plan).addr || ''">
        <span aria-hidden="true">🏁</span><b>{{ returnPlace(plan).name }}</b> 도착<small>{{ endTime('@return', 'arrive') }}</small>
      </p>
    </template>
    <p v-if="!blocks.length" class="muted day-empty">담긴 장소가 없어요.</p>
  </section>
</template>

<style scoped>
.day-sec { scroll-margin-top: 64px; padding: 18px 0 8px; }
.day-sec + .day-sec { border-top: 1px dashed var(--line); }
.day-head { display: flex; align-items: center; flex-wrap: wrap; gap: 6px 10px; margin-bottom: 12px; }
.day-dot { width: 14px; height: 14px; border-radius: 5px; background: var(--c); border: 2px solid var(--ink); flex: none; }
.day-head h2 { margin: 0; font-size: 20px; }
.day-date { font-size: 14px; font-weight: 600; color: var(--muted); margin-left: 4px; }
.day-meta { margin-left: auto; font-size: 13px; color: var(--muted); }
.day-empty { font-size: 13px; padding: 6px; }

.endpoint-row { display: flex; align-items: center; gap: 6px; margin: 0 0 10px; padding: 7px 12px; border: 1.5px solid var(--c); border-radius: 12px; background: color-mix(in srgb, var(--c) 8%, var(--white)); font-size: 13.5px; }
.endpoint-row small { color: var(--muted); }

.region { margin-bottom: 14px; }
.region-link { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 10px; margin: 0 0 10px; padding: 8px 12px; border-radius: 10px; background: var(--mustard-s); border: 1px solid rgb(43 33 24 / 18%); font-size: 13px; font-weight: 600; }
.region-link small { font-size: 12.5px; color: var(--muted); font-weight: 500; }
.region-link .access { flex: 1 1 100%; }
.region-link.empty { background: transparent; border-style: dashed; }
.region-head { display: flex; align-items: baseline; gap: 8px; margin: 0 0 8px; }
.region-head b { font-size: 14.5px; }
.region-head b small { font-weight: 400; color: var(--muted); }
.region-head .meta { margin-left: auto; font-size: 12.5px; color: var(--muted); }

.stops { list-style: none; margin: 0; padding: 0; }
.stop-li { position: relative; }
/* 카드 사이 이동 줄 : 세로선이 이어진다 */
.leg-row { position: relative; display: flex; align-items: center; flex-wrap: wrap; gap: 4px 10px; padding: 4px 0 4px 52px; font-size: 12.5px; color: var(--ink); }
.leg-row::before { content: ""; position: absolute; left: 16px; top: 0; bottom: 0; width: 0; border-left: 3px solid color-mix(in srgb, var(--c) 60%, transparent); }
.leg-row.est { color: var(--muted); }
.leg-row.est::before { border-left-style: dashed; }
.leg-row.end { padding-top: 0; }
.stop-row { position: relative; display: grid; grid-template-columns: 36px minmax(0, 1fr); gap: 16px; align-items: start; padding: 2px 0; }
.stop-row::before { content: ""; position: absolute; left: 16px; top: 20px; bottom: -2px; width: 0; border-left: 3px solid color-mix(in srgb, var(--c) 60%, transparent); }
.stop-li:last-child .stop-row::before { display: none; }
.stop-n { position: relative; z-index: 1; width: 36px; height: 36px; border-radius: 50%; background: var(--c); color: #fff; border: 2px solid #fff; box-shadow: 0 1px 4px rgb(43 33 24 / 35%); display: grid; place-items: center; font-family: var(--disp); font-size: 17px; }
.stop-card { display: grid; grid-template-columns: 96px minmax(0, 1fr) auto; gap: 14px; align-items: center; padding: 8px 12px 8px 8px; background: #fffdf5; border: 1px solid rgb(43 33 24 / 22%); border-radius: 14px; transition: box-shadow var(--t-fast), border-color var(--t-fast); }
.stop-row:hover .stop-card { box-shadow: 0 4px 14px rgb(43 33 24 / 16%); border-color: var(--c); }
.stop-card img, .stop-kind { width: 96px; height: 96px; border-radius: 10px; object-fit: cover; background: var(--paper); }
.stop-kind { display: grid; place-items: center; font-size: 32px; border: 1.5px dashed rgb(43 33 24 / 35%); box-sizing: border-box; }
.stop-body { display: grid; gap: 3px; min-width: 0; align-content: center; }
.stop-title { font-size: 16px; color: var(--ink); line-height: 1.3; overflow-wrap: anywhere; }
.stop-title a:hover { text-decoration: underline; }
.stop-time { font-size: 13px; color: var(--muted); }
.stop-memo { font-size: 13px; color: var(--muted); overflow-wrap: anywhere; }
.stop-ext { align-self: end; }
@media (max-width: 1100px) {
  .stop-card { grid-template-columns: 72px minmax(0, 1fr); }
  .stop-card img, .stop-kind { width: 72px; height: 72px; }
  .stop-ext { grid-column: 1 / -1; }
}
@media print {
  .stop-card { break-inside: avoid; }
}
</style>
