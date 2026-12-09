<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';
import { dayColor } from '@/utils/constants';
import { fmtMinutes } from '@/utils/route';
import { fmtClock, fmtHm } from '@/utils/schedule';
import { transitLine } from '@/utils/transit';
import { checkHoursWarning } from '@/utils/hours';

/**
 * 시간표 보기 (혼합 방식) : 순서는 목록이 기준이고, 시각은 buildSchedule 이 계산한 값을 세로 시간축에 그린다.
 * 여기서 하는 편집은 모두 장소 값으로 돌아간다 —
 *   장소 칸을 위아래로 끌기 → 그 시각에 도착 고정(visitTime) · 아래 끝 끌기 → 체류 시간(stayMinutes, 구경·식사·쉬는 시간 포함)
 *   🔒 → 도착 고정 풀기 · 🏨 출발 → Day 출발 시각
 * 순서 바꾸기는 목록에서 (시간표에서 칸을 끌면 시각만 바뀐다).
 * days 는 출발지·귀가지를 붙인 Day(plan.withEndpoints) — 🏠 줄은 보기만 한다 (목록 머리의 🏠 에서 바꾼다).
 * Day 는 가로로 나란히, 자정을 넘는 일정은 아래로 이어지고("+1 01:00"), 전날 밤 출발편은 전날 칸 아래에 흐리게 보인다.
 */
const props = defineProps({
  days: { type: Array, required: true },
  /** buildSchedule() 결과 { items, blocks, days } */
  schedule: { type: Object, required: true },
  /** links[d][b] = prevBlock() */
  links: { type: Array, required: true },
  transits: { type: Object, default: () => ({}) },
  labels: { type: Array, default: () => [] },
  dayStarts: { type: Array, default: () => [] },
  defaultStart: { type: String, default: '09:00' },
  dates: { type: Array, default: () => [] },
  hoursByNo: { type: Object, default: () => ({}) },
});
const emit = defineEmits(['update', 'day-start', 'select']);

const PX = 1.1;            // 1분 = 1.1px (1시간 66px)
const SNAP = 10;           // 끌기 단위 (분)
const MIN_H = 24;          // 칸 최소 높이(px) — 짧은 머묾도 글자가 보이게
const HOME_MIN = 40;       // 🏠 출발·귀가 줄 높이 (분)

const hhmm = (m) => `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;

/** Day 별 칸 목록 { kind: place|wait|leg|transit|access, start, end, … } */
const cols = computed(() => {
  const out = props.days.map(() => []);
  props.days.forEach((bs, d) => {
    const segs = out[d];
    bs.forEach((blk, b) => {
      const bi = props.schedule.blocks?.[blk.uid] || {};
      const link = props.links?.[d]?.[b] || {};
      const t = props.transits?.[blk.uid];
      if (link.prev && !link.same) {
        if (bi.dep != null && bi.arr != null) {
          if (bi.leaveBy != null && bi.leaveBy < bi.dep) segs.push({ key: `in-${blk.uid}`, kind: 'access', start: bi.leaveBy, end: bi.dep, label: `${t?.fromName || '역'}까지 · 탑승 대기` });
          segs.push({ key: `tr-${blk.uid}`, kind: 'transit', start: bi.dep, end: bi.arr, label: transitLine(t) });
          if (bi.start > bi.arr) segs.push({ key: `out-${blk.uid}`, kind: 'access', start: bi.arr, end: bi.start, label: `${t?.toName || '역'}에서 이동` });
          if (bi.overnight && d > 0) { // 전날 밤 출발 : 전날 칸 아래에도 보여 준다
            out[d - 1].push({ key: `ghost-${blk.uid}`, kind: 'transit', ghost: true, start: 1440 + (bi.leaveBy ?? bi.dep), end: 1440 + bi.arr, label: `🌙 다음 날 ${transitLine(t)}` });
          }
        } else if (bi.transitMinutes) {
          segs.push({
            key: `tr-${blk.uid}`, kind: 'transit', est: bi.estimated, start: bi.start - bi.transitMinutes, end: bi.start,
            label: t ? transitLine(t) : `🚗 ${link.prev.name} → ${blk.name} (추정)`,
          });
        }
      }
      let prevEnd = null;
      blk.items.forEach((it, i) => {
        const s = props.schedule.items?.[it.uid];
        if (!s) return;
        const reach = s.arrive - s.wait;
        if (i > 0 && prevEnd != null && reach > prevEnd) segs.push({ key: `leg-${it.uid}`, kind: 'leg', start: prevEnd, end: reach, label: fmtMinutes(reach - prevEnd) });
        if (s.wait) segs.push({ key: `wait-${it.uid}`, kind: 'wait', start: reach, end: s.arrive, label: `${fmtMinutes(s.wait)} 기다림` });
        // 출발지·귀가지(가짜 장소) : 끌 수 없는 🏠 줄 — 출발은 떠나는 시각에서 끝나고(그 위), 귀가는 도착 시각에서 시작한다
        if (it.endpoint === 'ORIGIN') segs.push({ key: `home-${it.uid}`, kind: 'home', start: s.depart - HOME_MIN, end: s.depart, at: s.depart, it, s });
        else if (it.endpoint) segs.push({ key: `home-${it.uid}`, kind: 'home', start: s.arrive, end: s.arrive + HOME_MIN, at: s.arrive, it, s });
        else segs.push({ key: `pl-${it.uid}`, kind: 'place', start: s.arrive, end: s.arrive + s.stay, it, s, blockName: blk.name });
        prevEnd = s.depart;
      });
    });
  });
  return out;
});

/** 시간축 범위 : 가장 이른 출발 ~ 가장 늦은 끝 (시 단위, 최소 8시간) */
const range = computed(() => {
  let lo = Infinity;
  let hi = -Infinity;
  props.days.forEach((_, d) => {
    const st = props.schedule.days?.[d]?.start;
    if (st != null) { lo = Math.min(lo, st); hi = Math.max(hi, st); }
    cols.value[d].forEach((g) => { lo = Math.min(lo, g.start); hi = Math.max(hi, g.end); });
  });
  if (!Number.isFinite(lo)) { lo = 8 * 60; hi = 20 * 60; }
  lo = Math.max(0, Math.floor(lo / 60) * 60);
  hi = Math.min(1440 + 12 * 60, Math.max(lo + 8 * 60, Math.ceil(hi / 60) * 60));
  return { lo, hi };
});
const hours = computed(() => {
  const out = [];
  for (let m = range.value.lo; m <= range.value.hi; m += 60) out.push(m);
  return out;
});
const y = (m) => (Math.max(m, range.value.lo) - range.value.lo) * PX;

// ---------------- 끌기 ----------------
/** { key, uid, kind: 'move'|'stay', y0, delta(분), moved } */
const drag = reactive({ key: null, uid: null, kind: null, y0: 0, delta: 0, moved: false, seg: null });

function startDrag(e, seg, kind) {
  if (e.button !== 0) return;
  e.preventDefault();
  e.stopPropagation();
  Object.assign(drag, { key: seg.key, uid: seg.it.uid, kind, y0: e.clientY, delta: 0, moved: false, seg });
  window.addEventListener('pointermove', onMove);
  window.addEventListener('pointerup', onUp);
}
function onMove(e) {
  const dy = e.clientY - drag.y0;
  if (Math.abs(dy) > 3) drag.moved = true;
  drag.delta = Math.round(dy / PX / SNAP) * SNAP;
}
function onUp() {
  window.removeEventListener('pointermove', onMove);
  window.removeEventListener('pointerup', onUp);
  const { seg, kind, delta, moved } = drag;
  Object.assign(drag, { key: null, uid: null, kind: null, delta: 0, seg: null });
  if (!seg) return;
  if (!moved) { if (kind === 'move') emit('select', seg.it.uid); return; }
  if (!delta) return;
  if (kind === 'move') {
    const at = seg.s.arrive + delta;
    if (at < 0 || at >= 1440) return; // 그날 0시~24시 안에서만 고정
    emit('update', seg.it.uid, { visitTime: hhmm(at) });
  } else if (kind === 'stay') {
    emit('update', seg.it.uid, { stayMinutes: Math.min(1440, Math.max(0, seg.s.stay + delta)) });
  }
}

/** 칸 위치·높이 (끄는 중이면 미리 보기) */
function boxStyle(seg, d) {
  let top = y(seg.start);
  let h = Math.max(MIN_H, (seg.end - Math.max(seg.start, range.value.lo)) * PX);
  if (drag.key === seg.key) {
    if (drag.kind === 'move') top += drag.delta * PX;
    else h = Math.max(MIN_H, h + drag.delta * PX);
  }
  if (seg.kind === 'leg' || seg.kind === 'wait' || seg.kind === 'access') h = Math.max(2, (seg.end - seg.start) * PX);
  return { top: `${top}px`, height: `${h}px`, '--c': dayColor(d) };
}
const previewTime = (seg) => {
  if (drag.key !== seg.key || !drag.moved) return null;
  if (drag.kind === 'move') return `${fmtClock(seg.s.arrive + drag.delta)} 도착 고정`;
  return `체류 ${fmtHm(Math.max(0, seg.s.stay + drag.delta))}`;
};
const placeHoursWarn = (seg, d) => {
  const no = seg?.it?.attractionNo;
  if (!no) return null;
  const w = checkHoursWarning(props.hoursByNo?.[no], props.dates?.[d] || '', seg.s);
  return w.hasWarning ? w : null;
};
const height = computed(() => (range.value.hi - range.value.lo) * PX + 24);

// 반반 모드·모바일에서 Day 열이 패널 폭을 넘을 때 가로 스크롤 가능함을 알린다
const rootEl = ref(null);
const scrollHint = reactive({ overflow: false, left: false, right: false, width: 0 });
let scroller = null;
let resizeObserver = null;

function updateScrollHint() {
  if (!scroller) return;
  const { scrollWidth, clientWidth, scrollLeft } = scroller;
  scrollHint.overflow = scrollWidth > clientWidth + 2;
  scrollHint.left = scrollLeft > 2;
  scrollHint.right = scrollLeft + clientWidth < scrollWidth - 2;
  scrollHint.width = clientWidth;
}

function nudge(dir) {
  if (!scroller) return;
  const delta = dir * 170;
  if (typeof scroller.scrollBy === 'function') scroller.scrollBy({ left: delta, behavior: 'smooth' });
  else scroller.scrollLeft += delta;
  updateScrollHint();
}

onMounted(() => {
  scroller = rootEl.value?.closest('.planner-side') || rootEl.value?.parentElement || null;
  if (!scroller) return;
  scroller.addEventListener('scroll', updateScrollHint, { passive: true });
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(updateScrollHint);
    resizeObserver.observe(scroller);
    if (rootEl.value) resizeObserver.observe(rootEl.value);
  }
  updateScrollHint();
  nextTick(updateScrollHint);
});
onBeforeUnmount(() => {
  scroller?.removeEventListener('scroll', updateScrollHint);
  resizeObserver?.disconnect();
  resizeObserver = null;
  scroller = null;
});
watch(() => props.days.length, () => nextTick(updateScrollHint));
</script>

<template>
  <div ref="rootEl" class="tl-root">
    <div v-if="scrollHint.overflow" class="tl-scroll-hint"
         :style="scrollHint.width ? { width: `${Math.max(180, scrollHint.width - 12)}px` } : undefined" role="note">
      <button type="button" class="tl-scroll-btn" :disabled="!scrollHint.left" aria-label="이전 날짜 보기" @click="nudge(-1)">◀</button>
      <span>좌우로 넘겨 다른 날도 볼 수 있어요</span>
      <button type="button" class="tl-scroll-btn" :disabled="!scrollHint.right" aria-label="다음 날짜 보기" @click="nudge(1)">▶</button>
    </div>
    <div class="timeline" :class="{ dragging: !!drag.key }">
      <div class="tl-axis" :style="{ height: `${height}px` }" aria-hidden="true">
        <span v-for="m in hours" :key="m" :style="{ top: `${y(m)}px` }" :class="{ midnight: m % 1440 === 0 && m > 0 }">{{ fmtClock(m) }}</span>
      </div>
      <div v-for="(segs, d) in cols" :key="d" class="tl-col" :data-day-block="d" :style="{ '--c': dayColor(d) }">
        <div class="tl-head">
          <div class="tl-head-row">
            <b><i></i>Day {{ d + 1 }}</b>
            <small>{{ labels[d] }}</small>
          </div>
          <label class="tl-start" :class="{ own: !!dayStarts[d] }" title="이 날 숙소 등에서 떠나는 시각 · 비우면 계획의 하루 시작">
            <span aria-hidden="true">🏨</span>
            <input :name="'timeline-start-' + d" type="time" :value="dayStarts[d] || defaultStart" aria-label="이 날 출발 시각" @change="emit('day-start', d, $event.target.value)">
            <button v-if="dayStarts[d]" type="button" class="linkish" title="계획의 하루 시작으로" @click="emit('day-start', d, '')">기본</button>
          </label>
        </div>
        <div class="tl-body" :style="{ height: `${height}px` }">
          <i v-for="m in hours" :key="m" class="tl-line" :class="{ midnight: m % 1440 === 0 && m > 0 }" :style="{ top: `${y(m)}px` }"></i>
          <p v-if="!segs.length" class="tl-empty">목록에서 장소를 담으면 시간표에 보여요</p>
          <template v-for="seg in segs" :key="seg.key">
            <div v-if="seg.kind === 'place'" class="tl-box place" :class="{ late: seg.s.late, fixed: seg.s.fixed, night: seg.s.night, grabbing: drag.key === seg.key }"
                 :style="boxStyle(seg, d)" :title="`${seg.it.title} · 끌어서 도착 시각 고정, 아래 끝을 끌어 체류 시간`"
                 @pointerdown="startDrag($event, seg, 'move')">
              <div class="tl-row">
                <b>{{ seg.it.title }}</b>
                <button v-if="seg.s.fixed" type="button" class="tl-icon" title="도착 고정 풀기" aria-label="도착 고정 풀기"
                        @pointerdown.stop @click.stop="emit('update', seg.it.uid, { visitTime: null })">🔒</button>
              </div>
              <small>{{ previewTime(seg) || `${fmtClock(seg.s.arrive)}–${fmtClock(seg.s.arrive + seg.s.stay)} · ${seg.s.night ? '숙박' : fmtMinutes(seg.s.stay)}` }}
                <template v-if="seg.s.late"> · ⚠ {{ fmtMinutes(seg.s.late) }} 늦음</template>
                <template v-if="placeHoursWarn(seg, d)?.closedWarning"> · ⚠ 휴무 주의</template>
                <template v-else-if="placeHoursWarn(seg, d)?.breakWarning"> · ⏰ 브레이크타임</template></small>
              <span class="tl-grip" title="끌어서 체류 시간" @pointerdown="startDrag($event, seg, 'stay')"></span>
            </div>
            <div v-else-if="seg.kind === 'home'" class="tl-box home" :style="boxStyle(seg, d)"
                 :title="`${seg.it.endpoint === 'ORIGIN' ? '출발지' : '귀가지'} · ${seg.it.title} (목록 머리의 🏠 에서 바꿔요)`">
              <div class="tl-row"><b>🏠 {{ seg.it.endpoint === 'ORIGIN' ? '출발' : '귀가' }} · {{ seg.it.title }}</b></div>
              <small>{{ fmtClock(seg.at) }} {{ seg.it.endpoint === 'ORIGIN' ? '출발' : '도착' }}</small>
            </div>
            <div v-else-if="seg.kind === 'transit'" class="tl-box transit" :class="{ ghost: seg.ghost, est: seg.est }" :style="boxStyle(seg, d)">
              <b>{{ seg.label }}</b>
              <small>{{ fmtClock(seg.start) }}–{{ fmtClock(seg.end) }}{{ seg.est ? ' · 추정' : '' }}</small>
            </div>
            <div v-else class="tl-gap" :class="seg.kind" :style="boxStyle(seg, d)" :title="seg.label">
              <small v-if="(seg.end - seg.start) * 1.1 >= 14">{{ seg.label }}</small>
            </div>
          </template>
        </div>
      </div>
    </div>
  </div>
</template>
