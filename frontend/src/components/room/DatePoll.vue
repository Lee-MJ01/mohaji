<script setup>
/*
 * 날짜 맞추기. 달력은 라이브러리 없이 직접 그린다.
 * - 누구나: 날짜를 눌러(또는 훑어서) 내가 가능한 날을 켜고 끈다. 바뀐 뒤 0.5초 모아서 한 번에 저장한다.
 *   저장 전에는 화면에 먼저 반영하고, 실패하면 원래대로 되돌리고 안내한다.
 * - 방장: 후보 기간을 정하고, 달력에서 드래그(또는 시작·끝을 차례로 클릭)해 여행 날짜(최대 10일)를 정한다.
 */
import { computed, inject, onBeforeUnmount, ref, watch } from 'vue';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import {
  bestDays, clampTripRange, dateHeat, monthGrid, monthsBetween, namesForDay, rangeDays, shortDay,
} from '@/utils/room';
import MemberActionBar from './MemberActionBar.vue';

const MAX_WINDOW = 92;
const MAX_TRIP = 10;
const DEBOUNCE_MS = 500;

const room = useRoomStore();
const toast = useToastStore();
const { flashes } = inject('roomFlash', { flashes: {} });

const r = computed(() => room.snapshot.room);
const roomId = computed(() => r.value.roomId);
const members = computed(() => room.snapshot.members);
const hasWindow = computed(() => !!r.value.dateWindowStart);
const ws = computed(() => r.value.dateWindowStart);
const we = computed(() => r.value.dateWindowEnd);

const pad = (n) => String(n).padStart(2, '0');
const now = new Date();
const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;

// ---------- 후보 기간 (방장·공동 방장) ----------
const editingWindow = ref(!hasWindow.value && room.isManager);
const winStart = ref(r.value.dateWindowStart || today);
const winEnd = ref(r.value.dateWindowEnd || '');
const savingWindow = ref(false);
watch(() => room.isManager, (canManage) => {
  if (!canManage) {
    editingWindow.value = false;
    mode.value = 'mine';
  } else if (!hasWindow.value) {
    editingWindow.value = true;
  }
});
const windowError = computed(() => {
  if (!winStart.value || !winEnd.value) return '시작일과 끝나는 날을 모두 골라 주세요.';
  if (winStart.value < today) return '오늘 이후부터 정할 수 있어요.';
  if (winEnd.value < winStart.value) return '끝나는 날이 시작일보다 빠를 수 없어요.';
  if (rangeDays(winStart.value, winEnd.value).length > MAX_WINDOW) return `날짜 범위는 ${MAX_WINDOW}일까지 정할 수 있어요.`;
  return '';
});

function openWindowForm() {
  winStart.value = r.value.dateWindowStart && r.value.dateWindowStart >= today ? r.value.dateWindowStart : today;
  winEnd.value = r.value.dateWindowEnd || '';
  editingWindow.value = true;
}

async function saveWindow() {
  if (windowError.value || savingWindow.value) return;
  savingWindow.value = true;
  try {
    const res = await roomsApi.setDateWindow(roomId.value, winStart.value, winEnd.value);
    room.applyEvent({ type: 'DATE_WINDOW_SET', roomId: roomId.value, payload: res });
    local.value = null;
    editingWindow.value = false;
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    savingWindow.value = false;
  }
}

// ---------- 내 가능한 날 ----------
const local = ref(null); // 저장 전 내 날짜(있으면 화면에 먼저 보여 준다)
let timer = null;
let version = 0;

const mineSet = computed(() => new Set(local.value ?? room.snapshot.availability[room.myId] ?? []));
const effectiveAvail = computed(() => ({ ...room.snapshot.availability, [room.myId]: [...mineSet.value] }));
const heat = computed(() => dateHeat(effectiveAvail.value, members.value.length));
const best = computed(() => bestDays(effectiveAvail.value, members.value.length, 3));

function setDay(day, on) {
  if (mineSet.value.has(day) === on) return;
  const next = new Set(mineSet.value);
  if (on) next.add(day); else next.delete(day);
  local.value = [...next].sort();
  clearTimeout(timer);
  timer = setTimeout(flush, DEBOUNCE_MS);
}

async function flush() {
  clearTimeout(timer);
  timer = null;
  if (local.value === null) return;
  const mine = ++version;
  try {
    const res = await roomsApi.setMyDates(roomId.value, local.value);
    room.applyEvent({ type: 'MY_DATES_UPDATED', roomId: roomId.value, payload: { userId: room.myId, days: res?.days ?? local.value } });
    if (mine === version) local.value = null;
  } catch (e) {
    if (mine === version) local.value = null; // 원래대로 되돌린다
    toast.show(e.message, 'err');
  }
}
onBeforeUnmount(() => { if (timer) flush(); document.removeEventListener('pointerup', onUp); });

// ---------- 방장: 여행 날짜 ----------
const mode = ref('mine'); // 'mine' | 'trip'
const anchor = ref(null);
const current = ref(null);
const dragging = ref(false);
watch(mode, () => { anchor.value = null; current.value = null; dragging.value = false; });

const tripSet = computed(() => new Set(r.value.tripStart ? rangeDays(r.value.tripStart, r.value.tripEnd) : []));
const previewSet = computed(() => {
  if (!anchor.value || !hasWindow.value) return new Set();
  const c = clampTripRange(anchor.value, current.value ?? anchor.value, ws.value, we.value, MAX_TRIP);
  return new Set(c ? rangeDays(c.start, c.end) : []);
});

async function commitTrip(a, b) {
  anchor.value = null;
  current.value = null;
  const c = clampTripRange(a, b, ws.value, we.value, MAX_TRIP);
  if (!c) return;
  if (rangeDays(a, b).length > MAX_TRIP) toast.show(`여행 날짜는 최대 ${MAX_TRIP}일까지 정할 수 있어요.`);
  try {
    const res = await roomsApi.setTripDates(roomId.value, c.start, c.end);
    room.applyEvent({ type: 'TRIP_DATES_SET', roomId: roomId.value, payload: res });
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

async function clearTrip() {
  try {
    const res = await roomsApi.setTripDates(roomId.value, null, null);
    room.applyEvent({ type: 'TRIP_DATES_SET', roomId: roomId.value, payload: res ?? { tripStart: null, tripEnd: null } });
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

// ---------- 포인터(마우스·터치)와 키보드 ----------
let paint = true; // 훑을 때 켜는 중인지 끄는 중인지
const dayAt = (e) => document.elementFromPoint(e.clientX, e.clientY)?.closest('[data-day]')?.dataset.day ?? null;

function onDown(e) {
  const day = e.target.closest?.('[data-day]')?.dataset.day;
  if (!day || e.button > 0) return;
  if (mode.value === 'mine') {
    paint = !mineSet.value.has(day);
    dragging.value = true;
    setDay(day, paint);
  } else if (anchor.value && !dragging.value) {
    commitTrip(anchor.value, day); // 두 번째 클릭 = 끝 날짜
    return;
  } else {
    anchor.value = day;
    current.value = day;
    dragging.value = true;
  }
  document.addEventListener('pointerup', onUp, { once: true });
}

function onMove(e) {
  hoverDay.value = e.target.closest?.('[data-day]')?.dataset.day ?? hoverDay.value;
  if (mode.value === 'mine') {
    if (!dragging.value) return;
    const day = dayAt(e);
    if (day) setDay(day, paint);
  } else if (anchor.value) {
    const day = dayAt(e);
    if (day) current.value = day;
  }
}

function onUp() {
  if (!dragging.value) return;
  dragging.value = false;
  if (mode.value === 'trip' && anchor.value && current.value && current.value !== anchor.value) {
    commitTrip(anchor.value, current.value); // 드래그로 끝냄
  } // 같은 칸에서 뗐으면 "끝 날짜를 눌러 주세요" 상태로 둔다
}

function onKeyActivate(e) {
  if (e.detail !== 0) return; // 마우스 클릭은 위의 포인터 처리에서 끝났다
  const day = e.target.closest?.('[data-day]')?.dataset.day;
  if (!day) return;
  if (mode.value === 'mine') setDay(day, !mineSet.value.has(day));
  else if (anchor.value) commitTrip(anchor.value, day);
  else { anchor.value = day; current.value = day; }
}

// ---------- 달력 그리기 ----------
const hoverDay = ref(null);
const months = computed(() => (hasWindow.value
  ? monthsBetween(ws.value, we.value).map(({ year, month }) => ({ year, month, cells: monthGrid(year, month) }))
  : []));
const inWindow = (d) => d && d >= ws.value && d <= we.value;
const cellTip = (d) => {
  const names = namesForDay(effectiveAvail.value, members.value, d);
  return names.length ? `${shortDay(d)} · ${names.length}명 가능: ${names.join(', ')}` : `${shortDay(d)} · 아직 아무도 없어요`;
};
const hoverNames = computed(() => (hoverDay.value ? namesForDay(effectiveAvail.value, members.value, hoverDay.value) : []));
const tripText = computed(() => (r.value.tripStart
  ? (r.value.tripStart === r.value.tripEnd ? shortDay(r.value.tripStart) : `${shortDay(r.value.tripStart)} ~ ${shortDay(r.value.tripEnd)}`)
  : ''));
</script>

<template>
  <div class="dp">
    <!-- 후보 기간 -->
    <section class="box" :class="{ 'rm-flash': flashes.window }">
      <div class="box-head">
        <h3>날짜 범위</h3>
        <span v-if="flashes.window" class="rm-who">{{ flashes.window }}</span>
      </div>
      <p v-if="hasWindow && !editingWindow" class="line">
        <b>{{ ws }} ~ {{ we }}</b> 안에서 가능한 날을 골라요.
        <button v-if="room.isManager" class="btn btn-sm" type="button" @click="openWindowForm">범위 바꾸기</button>
      </p>
      <div v-else-if="!room.isManager" class="line">
        <p class="muted">방장이 날짜 범위를 정하면 여기서 가능한 날을 고를 수 있어요.</p>
        <MemberActionBar v-if="r.status === 'PLANNING'" topic="DATES" />
      </div>
      <form v-if="room.isManager && editingWindow" class="win-form" @submit.prevent="saveWindow">
        <label>시작 <input v-model="winStart" name="dateWindowStart" class="input" type="date" :min="today"></label>
        <label>끝 <input v-model="winEnd" name="dateWindowEnd" class="input" type="date" :min="winStart || today"></label>
        <button class="btn btn-sm btn-coral" type="submit" :disabled="!!windowError || savingWindow">범위 정하기</button>
        <button v-if="hasWindow" class="btn btn-sm btn-ghost" type="button" @click="editingWindow = false">취소</button>
        <p class="hint" :class="{ err: windowError && winEnd }">
          {{ windowError || `최대 ${MAX_WINDOW}일까지예요. 범위를 줄이면 범위 밖의 가능한 날과 여행 날짜는 지워져요.` }}
        </p>
      </form>
    </section>

    <template v-if="hasWindow">
      <!-- 방장·공동 방장: 무엇을 고를지 -->
      <div v-if="room.isManager" class="modes" role="radiogroup" aria-label="고르는 방법">
        <button class="mode" :class="{ on: mode === 'mine' }" type="button" role="radio" :aria-checked="mode === 'mine'" @click="mode = 'mine'">
          내 가능한 날 고르기
        </button>
        <button class="mode" :class="{ on: mode === 'trip' }" type="button" role="radio" :aria-checked="mode === 'trip'" @click="mode = 'trip'">
          {{ r.tripStart ? '날짜 확정됨 ✓ (다시 정하기)' : '여행 날짜 정하기' }}
        </button>
      </div>
      <p class="guide">
        <template v-if="mode === 'mine'">갈 수 있는 날을 눌러서 켜고 꺼요. 훑어서 여러 날을 한 번에 고를 수도 있어요.</template>
        <template v-else-if="anchor">끝나는 날을 눌러 주세요. (최대 {{ MAX_TRIP }}일 · 처음 고른 날: {{ shortDay(anchor) }})</template>
        <template v-else>시작하는 날에서 끝나는 날까지 끌어 놓거나, 시작일과 끝나는 날을 차례로 눌러요. (최대 {{ MAX_TRIP }}일)</template>
      </p>

      <div
        class="cal-wrap" :class="{ 'no-scroll': mode === 'trip' }" @pointerdown="onDown" @pointermove="onMove"
        @pointerleave="hoverDay = null" @click="onKeyActivate" @keydown.esc="anchor = null"
      >
        <div v-for="m in months" :key="`${m.year}-${m.month}`" class="month">
          <h4>{{ m.year }}년 {{ m.month }}월</h4>
          <div class="grid head"><span v-for="w in ['일','월','화','수','목','금','토']" :key="w">{{ w }}</span></div>
          <div class="grid">
            <template v-for="(d, i) in m.cells" :key="i">
              <span v-if="!inWindow(d)" class="cell blank" :class="{ gap: !d }">{{ d ? Number(d.slice(8)) : '' }}</span>
              <button
                v-else type="button" class="cell" :data-day="d" :title="cellTip(d)" :aria-label="cellTip(d)"
                :aria-pressed="mode === 'mine' ? mineSet.has(d) : undefined"
                :class="[`l${heat[d]?.level ?? 0}`, { mine: mineSet.has(d), trip: tripSet.has(d), pick: previewSet.has(d) }]"
              >
                <span class="n">{{ Number(d.slice(8)) }}</span>
                <span v-if="heat[d]" class="c">{{ heat[d].count }}</span>
                <span v-if="mineSet.has(d)" class="ck" aria-hidden="true">✓</span>
              </button>
            </template>
          </div>
        </div>
      </div>

      <p class="hover-line" aria-live="polite">
        <template v-if="hoverDay">
          <b>{{ shortDay(hoverDay) }}</b> —
          {{ hoverNames.length ? `${hoverNames.length}명 가능: ${hoverNames.join(', ')}` : '아직 아무도 없어요' }}
        </template>
        <template v-else>날짜 위에 올리면 그날 가능한 사람을 볼 수 있어요.</template>
      </p>
      <div class="legend" aria-hidden="true">
        적음 <i class="sw l1"></i><i class="sw l2"></i><i class="sw l3"></i><i class="sw l4"></i> 많음
        <span class="key"><i class="sw mine-sw">✓</i> 내가 가능한 날</span>
        <span class="key"><i class="sw trip-sw"></i> 여행 날짜</span>
      </div>

      <!-- 요약 -->
      <section class="box" :class="{ 'rm-flash': flashes.trip }">
        <div class="box-head">
          <h3>여행 날짜</h3>
          <span v-if="flashes.trip" class="rm-who">{{ flashes.trip }}</span>
        </div>
        <p v-if="r.tripStart" class="line"><span class="tag forest">날짜 확정됨 ✓</span> <b class="big">{{ tripText }}</b>
          <button v-if="room.isManager" class="btn btn-sm" type="button" @click="clearTrip">다시 정하기</button>
        </p>
        <div v-else class="line">
          <p class="muted">아직 정하지 않았어요.{{ room.isManager ? ' 위에서 “여행 날짜 정하기”를 골라 달력에서 정해요.' : ' 방장이 정하면 여기에 보여요.' }}</p>
          <MemberActionBar v-if="!room.isManager && r.status === 'PLANNING'" topic="DATES" />
        </div>
        <p v-if="best.length" class="line best">
          많이 되는 날
          <span v-for="d in best" :key="d.day" class="chip">
            {{ shortDay(d.day) }} · {{ d.count }}명
            <button
              v-if="room.isManager && !r.tripStart && r.status === 'PLANNING'" class="pick-day" type="button"
              :aria-label="`${shortDay(d.day)}로 여행 날짜 확정`" @click="commitTrip(d.day, d.day)"
            >이 날로 확정</button>
          </span>
        </p>
      </section>
      <span v-if="flashes.dates" class="rm-who dates-who">{{ flashes.dates }}</span>
    </template>
  </div>
</template>

<style scoped>
.dp { display: grid; gap: 14px; }
.box { background: var(--lining); border: var(--bd); border-radius: var(--r-xl); padding: 16px; display: grid; gap: 10px; box-shadow: var(--ledge); }
.box-head { display: flex; align-items: center; gap: 10px; }
.box h3 { font-size: 16px; }
.line { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.big { font-family: var(--disp); font-weight: 400; font-size: 22px; }
.win-form { display: flex; flex-wrap: wrap; gap: 10px; align-items: flex-end; }
.win-form label { display: grid; gap: 4px; color: var(--navy-2); font-weight: 700; font-size: 13px; }
.win-form .input { height: 38px; width: 160px; }
.win-form .hint { flex-basis: 100%; }
.modes { display: flex; gap: 8px; flex-wrap: wrap; }
.mode { border: 1.5px solid var(--case); border-radius: var(--r-btn); background: var(--white); color: var(--case); padding: 6px 16px; font-weight: 700; cursor: pointer; }
.mode:hover { background: var(--case-s); }
.mode.on { background: var(--case); color: var(--white); }
.guide { color: var(--muted); font-size: 14px; }
.cal-wrap { display: flex; gap: 18px; flex-wrap: wrap; user-select: none; -webkit-user-select: none; }
.cal-wrap.no-scroll { touch-action: none; }
.month { flex: 1 1 280px; max-width: 360px; background: var(--white); border: var(--bd); border-radius: var(--r-lg); padding: 12px; }
.month h4 { margin-bottom: 8px; text-align: center; }
.grid { display: grid; grid-template-columns: repeat(7, 1fr); gap: 4px; }
.grid.head { margin-bottom: 4px; text-align: center; font-size: 12px; font-weight: 700; color: var(--muted); }
.cell { position: relative; aspect-ratio: 1; min-height: 40px; border: 1.5px solid var(--line); border-radius: 10px; background: var(--paper); display: grid; place-items: center; font-size: 14px; font-weight: 700; color: var(--ink); padding: 0; cursor: pointer; touch-action: manipulation; }
.cell.blank { cursor: default; background: transparent; border-color: transparent; color: var(--muted); font-weight: 400; opacity: .45; }
.cell.blank.gap { opacity: 0; }
.cell .c { position: absolute; left: 4px; bottom: 2px; font-size: 10px; font-weight: 800; color: var(--navy); }
.cell .ck { position: absolute; right: 4px; top: 1px; font-size: 11px; color: var(--forest); }
.cell.l4 .ck { color: var(--navy); }
.cell.l1 { background: #eaf6ee; } .cell.l2 { background: #c8e9d4; } .cell.l3 { background: #97d3b0; } .cell.l4 { background: #5fb487; }
.cell.mine { border-color: var(--forest); border-width: 2px; }
.cell.trip { outline: 3px solid var(--coral); outline-offset: -2px; }
.cell.pick { background: var(--go); border-color: var(--case); }
.cell:hover:not(.blank) { border-color: var(--case); }
.cell.trip:focus-visible { outline: 3px solid var(--focus); outline-offset: 2px; }
.hover-line { min-height: 1.6em; font-size: 14px; }
.legend { display: flex; align-items: center; gap: 4px; flex-wrap: wrap; font-size: 12px; color: var(--muted); }
.legend .key { margin-left: 12px; display: inline-flex; align-items: center; gap: 4px; }
.sw { display: inline-grid; place-items: center; width: 16px; height: 16px; border-radius: 4px; border: 1px solid var(--line); font-style: normal; font-size: 10px; }
.sw.l1 { background: #eaf6ee; } .sw.l2 { background: #c8e9d4; } .sw.l3 { background: #97d3b0; } .sw.l4 { background: #5fb487; }
.mine-sw { border: 2px solid var(--forest); color: var(--forest); background: var(--paper); }
.trip-sw { outline: 2px solid var(--coral); outline-offset: -2px; background: var(--paper); }
.chip { display: inline-block; padding: 1px 10px; border-radius: 8px; background: var(--case-s); color: var(--case-d); font-weight: 700; font-size: 13px; }
.best { gap: 6px; }
.dates-who { justify-self: start; }
.pick-day { margin-left: 6px; padding: 0 8px; border: 1.5px solid var(--case); border-radius: var(--r-btn); background: var(--white); color: var(--case); font-weight: 700; font-size: 12px; cursor: pointer; }
.pick-day:hover { background: var(--case-s); }
</style>
