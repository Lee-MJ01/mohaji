<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { transitApi } from '@/api/transit';
import { routesApi } from '@/api/routes';
import { useAuthStore } from '@/stores/auth';
import { blockKey } from '@/utils/plan';
import { TRANSIT_MODES, blockSido, hhmm, locateTransit, transitModeOf } from '@/utils/transit';
import { buildManualTransit, sortByWant } from '@/utils/transitSort';
import { fmtMinutes, routeSummary } from '@/utils/route';
import { won } from '@/utils/format';
import RouteJourney from './RouteJourney.vue';

// 연결 카드의 교통편 고르기 : 수단 탭 → (도시 간) 출발·도착 역 → 그날 시간표에서 한 편 / (근교) 자동차·대중교통 이동 시간
const props = defineProps({
  fromBlock: { type: Object, required: true },
  toBlock: { type: Object, required: true },
  /** 도착 블록 날짜 "YYYY-MM-DD" */
  date: { type: String, required: true },
  /** 원하는 출발 시각 기본값 "HH:mm" (전 블록 마지막 장소 예상 출발 시각 → 하루 시작 → 09:00) */
  wantTime: { type: String, default: '09:00' },
  current: { type: Object, default: null },
});
const emit = defineEmits(['save', 'remove', 'close']);

const guest = !useAuthStore().isLoggedIn; // 비로그인은 역·시간표·이동 시간을 서버에 묻지 않는다
const mode = ref(props.current?.mode || 'TRAIN');
/** 고속·시외버스 : 서버가 날짜와 상관없이 오늘 시간표를 그 날짜로 옮겨 준다 (참고 시간표) */
const bus = computed(() => mode.value === 'EXPRESS' || mode.value === 'INTERCITY');
/** 시간표 날짜 : 도착 블록 Day(기본) 또는 그 전날 (밤 버스·밤 열차처럼 전날 밤에 떠나 이날 도착하는 편) */
const dayBefore = (iso) => { const t = new Date(`${iso}T00:00:00`); t.setDate(t.getDate() - 1); return `${t.getFullYear()}-${String(t.getMonth() + 1).padStart(2, '0')}-${String(t.getDate()).padStart(2, '0')}`; };
const prevNight = ref(false);
const searchDate = computed(() => (prevNight.value ? dayBefore(props.date) : props.date));
/** 전날 시간표에서는 이날 도착하는 편만 (전날 안에 도착하는 편은 이 블록으로 가는 교통편이 아니다) */
const shown = computed(() => (timetable.value?.options || []).filter((o) => !prevNight.value || String(o.arrTime || '').slice(0, 10) === props.date));
const wantTime = ref(props.wantTime || '09:00');
const sortedShown = computed(() => sortByWant(shown.value, wantTime.value));
const SHOW_LIMIT = 8;
const showAll = ref(false);
const visibleShown = computed(() => (showAll.value ? sortedShown.value : sortedShown.value.slice(0, SHOW_LIMIT)));
const m = computed(() => transitModeOf(mode.value));
const ends = reactive({
  from: { list: [], q: '', id: '', name: '', loading: false },
  to: { list: [], q: '', id: '', name: '', loading: false },
});
const live = ref(!guest); // false = 공공데이터 연결 안 됨·비로그인 → 직접 입력
const manualOpen = ref(!live.value);
const manual = reactive({ depTime: '', arrTime: '', fare: '', carrier: '' });
const timetable = ref(null); // { options, notice }
const ttLoading = ref(false);
const error = ref('');
/** 시간표 요청이 실패했을 때 (다시 불러오기·직접 입력 바로가기를 보여 준다) */
const ttFailed = ref(false);
/** 자동차·대중교통 : 카카오 경로 후보들 (RouteOption[]) · 고른 후보 · 고른 것 */
const localOptions = ref(null);
const localIdx = ref(0);
const local = computed(() => localOptions.value?.[localIdx.value] || null);

const blockOf = (side) => (side === 'from' ? props.fromBlock : props.toBlock);

async function loadStations(side) {
  const e = ends[side];
  const b = blockOf(side);
  e.loading = true;
  error.value = '';
  try {
    const params = e.q.trim() ? { mode: mode.value, q: e.q.trim() }
      : { mode: mode.value, sidoCode: b.sidoCode, region: b.name, sido: blockSido(b) };
    const res = await transitApi.stations(params);
    live.value = res.live;
    if (!res.live) manualOpen.value = true;
    e.list = res.stations;
    if (!e.id || !e.list.some((s) => s.id === e.id)) {
      const first = e.list.find((s) => s.recommended) || e.list[0];
      e.id = first?.id || '';
      e.name = first?.name || e.name;
    }
  } catch (err) {
    error.value = err.message;
  } finally {
    e.loading = false;
  }
}
function pick(side, id) {
  const s = ends[side].list.find((x) => x.id === id);
  ends[side].id = id;
  ends[side].name = s?.name || '';
  timetable.value = null;
}

async function loadTimetable() {
  if (!ends.from.id || !ends.to.id) { error.value = `출발·도착 ${m.value.place}을 골라 주세요.`; return; }
  ttLoading.value = true;
  error.value = '';
  ttFailed.value = false;
  try {
    showAll.value = false;
    timetable.value = await transitApi.timetable({
      mode: mode.value, from: ends.from.id, to: ends.to.id, date: searchDate.value, fromName: ends.from.name, toName: ends.to.name,
    });
    if (timetable.value?.live === false) {
      live.value = false;
      manualOpen.value = true;
    } else if (!shown.value.length) {
      manualOpen.value = true;
    }
  } catch (err) {
    error.value = err.message;
    ttFailed.value = true;
  } finally {
    ttLoading.value = false;
  }
}

/** 근교 이동 : 앞 블록 마지막 장소 → 이 블록 첫 장소 */
async function loadLocal() {
  const a = props.fromBlock.items[props.fromBlock.items.length - 1];
  const b = props.toBlock.items[0];
  localOptions.value = null;
  localIdx.value = 0;
  if (!a?.latitude || !b?.latitude) { error.value = '위치 정보가 있는 장소가 있어야 이동 시간을 계산할 수 있어요.'; return; }
  try {
    const res = await routesApi.options(a, b, mode.value);
    localOptions.value = res.options || [];
  } catch (err) {
    error.value = err.message;
  }
}

/**
 * 고속·시외버스 노선 찾기 : 두 지역 추천 터미널 가운데 오늘 실제로 편이 있는 쌍 (편 많은 순).
 * 지금 고른 쌍에 편이 없으면 가장 많은 쌍으로 바꿔 준다 — 서울 → 전주는 서울경부가 아니라 센트럴시티처럼
 */
const routes = ref(null); // { pairs: [{ fromId, fromName, toId, toName, count }], notice } | null
const routesLoading = ref(false);
let routesSeq = 0;
async function loadRoutes() {
  routes.value = null;
  if (!bus.value || guest || !live.value) return;
  const my = ++routesSeq;
  routesLoading.value = true;
  try {
    const f = props.fromBlock;
    const t = props.toBlock;
    const r = await transitApi.routes({
      mode: mode.value, fromSidoCode: f.sidoCode, fromRegion: f.name, fromSido: blockSido(f),
      toSidoCode: t.sidoCode, toRegion: t.name, toSido: blockSido(t),
    });
    if (my !== routesSeq) return; // 그 사이 수단을 바꿨다
    routes.value = r;
    const hasCurrent = r.pairs.some((p) => p.fromId === ends.from.id && p.toId === ends.to.id);
    if (!hasCurrent && r.pairs.length && !props.current?.fromId) usePair(r.pairs[0]);
  } catch {
    if (my === routesSeq) routes.value = null; // 노선 찾기가 안 돼도 터미널을 직접 고를 수 있다
  } finally {
    if (my === routesSeq) routesLoading.value = false;
  }
}
/** 노선 쌍을 출발·도착 터미널로 (목록에 없으면 넣는다) */
function usePair(p) {
  [['from', p.fromId, p.fromName], ['to', p.toId, p.toName]].forEach(([side, id, name]) => {
    const e = ends[side];
    if (!e.list.some((x) => x.id === id)) e.list = [{ id, name, city: null, recommended: true }, ...e.list];
    e.id = id;
    e.name = name;
  });
  timetable.value = null;
}
const isPair = (p) => p.fromId === ends.from.id && p.toId === ends.to.id;

function reset() {
  routes.value = null;
  timetable.value = null;
  showAll.value = false;
  localOptions.value = null;
  error.value = '';
  ttFailed.value = false;
  ['from', 'to'].forEach((side) => Object.assign(ends[side], { list: [], q: '', id: '', name: '' }));
}
watch(prevNight, () => { timetable.value = null; showAll.value = false; });
watch(wantTime, () => { showAll.value = false; });
watch(mode, () => {
  reset();
  if (guest) return;
  if (m.value.tago) { loadStations('from'); loadStations('to'); loadRoutes(); } else loadLocal();
});

const base = () => ({ mode: mode.value, fromKey: blockKey(props.fromBlock), toKey: blockKey(props.toBlock) });
const saving = ref(false);

/** 역·터미널·공항 좌표를 찾아 붙인다 (역까지 가는 길·일정 계산용, 못 찾으면 좌표 없이) */
async function withCoords(t) {
  saving.value = true;
  try {
    return await locateTransit({ ...t, fromLat: null, fromLng: null, toLat: null, toLng: null }, props.fromBlock, props.toBlock);
  } finally {
    saving.value = false;
  }
}
const emitSave = async (t) => emit('save', guest ? { ...t, fromLat: null, fromLng: null, toLat: null, toLng: null } : await withCoords(t));

function choose(o) {
  emitSave({
    ...base(), fromId: ends.from.id || null, toId: ends.to.id || null, fromName: o.depName || ends.from.name, toName: o.arrName || ends.to.name,
    // 참고 시간표(고속·시외버스 먼 날짜)에서 고른 편은 등급 뒤에 표시를 남긴다 (연결 카드·보기 화면에서 보이게)
    carrier: timetable.value?.referenceDate ? `${o.carrier || ''} (참고 시간표)`.trim().slice(0, 50) : o.carrier,
    vehicleNo: o.vehicleNo, depTime: o.depTime, arrTime: o.arrTime, minutes: o.minutes, fare: o.fare,
  });
}
/** 편을 고르지 않고 수단·역만 저장 (시외버스 다른 날, 연결 안 됨 등) */
function saveWithout() {
  emitSave({
    ...base(), fromId: ends.from.id || null, toId: ends.to.id || null, fromName: ends.from.name.trim() || null,
    toName: ends.to.name.trim() || null, carrier: null, vehicleNo: null, depTime: null, arrTime: null, minutes: null, fare: null,
  });
}
/** 직접 입력한 출발·도착 시각, 요금, 이름 저장 */
function saveManual() {
  if (!manual.depTime || !manual.arrTime) {
    error.value = '출발 시각과 도착 시각을 모두 입력해 주세요.';
    return;
  }
  error.value = '';
  emitSave(buildManualTransit({
    ...base(),
    date: searchDate.value,
    fromId: ends.from.id || null,
    toId: ends.to.id || null,
    fromName: ends.from.name,
    toName: ends.to.name,
    depTime: manual.depTime,
    arrTime: manual.arrTime,
    fare: manual.fare,
    carrier: manual.carrier,
  }));
}
/** 대중교통 경로를 못 찾아 직선거리로 어림잡은 값 (먼 도시 사이 — 카카오 대중교통 길찾기는 도시 안·근교 위주) */
const noTransit = computed(() => mode.value === 'TRANSIT' && local.value?.estimated);
/** 근교 길찾기의 출발·도착 이름 : 앞 블록 마지막 장소 → 뒤 블록 첫 장소 */
const localFrom = computed(() => props.fromBlock.items[props.fromBlock.items.length - 1]?.title || props.fromBlock.name);
const localTo = computed(() => props.toBlock.items[0]?.title || props.toBlock.name);
/** 연결 카드에는 요약(경부고속도로 → 중앙고속도로 / 🚌 9300 → 🚌 8543)을 등급 칸(carrier)에 남긴다 */
const localSummary = (o) => (routeSummary(o) || '').slice(0, 50) || null;
function saveLocal() {
  emit('save', {
    ...base(), fromName: props.fromBlock.name, toName: props.toBlock.name,
    carrier: noTransit.value ? null : localSummary(local.value), vehicleNo: null,
    depTime: null, arrTime: null, minutes: noTransit.value ? null : local.value?.minutes ?? null, fare: local.value?.fare ?? null,
    fromLat: null, fromLng: null, toLat: null, toLng: null,
  });
}

onMounted(() => {
  const c = props.current;
  if (c && transitModeOf(c.mode).tago) {
    manual.depTime = hhmm(c.depTime);
    manual.arrTime = hhmm(c.arrTime);
    manual.fare = c.fare != null ? String(c.fare) : '';
    manual.carrier = c.carrier || '';
  }
  if (guest) {
    if (c && transitModeOf(c.mode).tago) { ends.from.name = c.fromName || ''; ends.to.name = c.toName || ''; }
    return;
  }
  if (c && transitModeOf(c.mode).tago) {
    Object.assign(ends.from, { id: c.fromId || '', name: c.fromName || '' });
    Object.assign(ends.to, { id: c.toId || '', name: c.toName || '' });
  }
  if (m.value.tago) { loadStations('from'); loadStations('to'); loadRoutes(); } else loadLocal();
});
</script>

<template>
  <div class="modal-backdrop" @click.self="emit('close')" @keydown.esc="emit('close')">
    <div class="modal transit-modal" role="dialog" aria-modal="true" aria-labelledby="transit-title">
      <h3 id="transit-title">{{ fromBlock.name }} → {{ toBlock.name }}</h3>
      <p class="muted" style="margin-bottom:10px">{{ date }} · 시간표는 국토교통부 TAGO 참고용이에요 (좌석·예매 정보 없음)</p>
      <div class="transit-tabs" role="tablist">
        <button v-for="t in TRANSIT_MODES" :key="t.id" type="button" role="tab" :aria-selected="mode === t.id" :class="{ on: mode === t.id }" @click="mode = t.id">
          {{ t.em }} {{ t.name }}
        </button>
      </div>

      <template v-if="m.tago">
        <div class="transit-ends">
          <div v-for="side in ['from', 'to']" :key="side" class="transit-end">
            <label :for="'transit-station-' + side">{{ side === 'from' ? '출발' : '도착' }} {{ m.place }} <small class="muted">({{ blockOf(side).name }})</small></label>
            <template v-if="live">
              <form class="transit-search" @submit.prevent="loadStations(side)">
                <input :name="'station-keyword-' + side" v-model="ends[side].q" class="input" :placeholder="`${m.place} 이름 검색`" maxlength="20" :aria-label="`${side === 'from' ? '출발' : '도착'} ${m.place} 검색`">
                <button class="btn btn-sm" type="submit">찾기</button>
              </form>
              <select :id="'transit-station-' + side" class="select" :value="ends[side].id" :disabled="ends[side].loading" :aria-label="`${side === 'from' ? '출발' : '도착'} ${m.place}`" @change="pick(side, $event.target.value)">
                <option v-if="ends[side].loading" value="">불러오는 중…</option>
                <option v-else-if="!ends[side].list.length" value="">맞는 {{ m.place }}이 없어요 — 이름으로 찾아 보세요</option>
                <option v-for="s in ends[side].list" :key="s.id" :value="s.id">{{ s.recommended ? '★ ' : '' }}{{ s.name }}{{ s.city ? ` (${s.city})` : '' }}</option>
              </select>
            </template>
            <input v-else :id="'transit-station-' + side" v-model="ends[side].name" class="input" maxlength="50" :placeholder="`${m.place} 이름 (직접 입력)`">
          </div>
        </div>
        <div v-if="bus && live && !guest" class="route-pairs">
          <p v-if="routesLoading" class="muted">🔎 두 지역 사이 {{ m.name }} 노선 찾는 중…</p>
          <template v-else-if="routes">
            <template v-if="routes.pairs.length">
              <small class="muted">편이 있는 터미널 (오늘 기준) — 눌러서 바꾸기</small>
              <div class="route-chips">
                <button v-for="p in routes.pairs" :key="`${p.fromId}>${p.toId}`" type="button" class="route-chip" :class="{ on: isPair(p) }"
                        :aria-pressed="isPair(p)" @click="usePair(p)">{{ p.fromName }} → {{ p.toName }} <b>{{ p.count }}편</b></button>
              </div>
            </template>
            <p v-else class="route-none" role="note">⚠ {{ routes.notice }}</p>
          </template>
        </div>
        <p v-if="live && mode === 'INTERCITY'" class="muted" style="font-size:13px">
          TAGO 시외버스 정보는 전라·경상 지역 위주라 서울·경기·강원·충청 터미널은 거의 없어요. 없으면 "편 없이 저장"을 써 주세요.
        </p>
        <p v-if="live && bus && !timetable" class="transit-ref" role="note">📋 {{ mode === 'EXPRESS' ? '고속버스는 대부분 매일 같은 시각에 다녀서' : '시외버스는 당일 배차만 조회돼서' }} <b>오늘 시간표를 기준으로</b> 보여 드려요. 실제 예매 시간표·요금은 이와 다를 수 있어요.</p>
        <p v-if="!live" class="muted" style="font-size:13px">지금은 시간표를 불러올 수 없어요. 직접 입력해 주시면 일정에 반영돼요.</p>
        <div v-if="live" class="transit-want-row">
          <label for="transit-want-time">원하는 출발 시각</label>
          <input id="transit-want-time" name="transit-want-time" v-model="wantTime" type="time" class="input">
        </div>
        <label v-if="live && mode !== 'INTERCITY'" class="switch" style="font-size:13px;margin-top:6px">
          <input name="previous-night" v-model="prevNight" type="checkbox"> 🌙 전날 밤 출발편 보기 (이날 아침 도착)
        </label>
        <div class="form-actions" style="justify-content:flex-start;margin:8px 0">
          <button v-if="live" class="btn btn-sm btn-yellow" type="button" :disabled="ttLoading" @click="loadTimetable">{{ ttLoading ? '찾는 중…' : bus ? '🕒 오늘 기준 시간표 보기' : '🕒 그날 시간표 보기' }}</button>
          <button v-if="live" class="btn btn-sm" type="button" :aria-expanded="manualOpen" @click="manualOpen = !manualOpen">
            {{ manualOpen ? '직접 입력 접기' : '✍️ 직접 입력할게요' }}
          </button>
          <button class="btn btn-sm" type="button" @click="saveWithout">편 없이 {{ m.name }}만 저장</button>
        </div>
        <div v-if="timetable" class="transit-table">
          <p v-if="timetable.referenceDate" class="transit-ref" role="note">📋 <b>참고 시간표</b> · {{ timetable.notice }}</p>
          <p v-else-if="timetable.notice" class="muted" style="font-size:13px">{{ timetable.notice }}</p>
          <p v-if="prevNight && timetable.options?.length && !shown.length" class="muted" style="font-size:13px">전날 출발해 이날 도착하는 편이 없어요.</p>
          <button v-for="(o, i) in visibleShown" :key="i" type="button" class="transit-row" :class="{ ref: timetable.referenceDate, closest: i === 0 && wantTime }" @click="choose(o)">
            <b>
              <span v-if="i === 0 && wantTime" class="transit-best">⭐ 가장 가까운 편</span>
              {{ prevNight ? '전날 ' : '' }}{{ hhmm(o.depTime) }} → {{ hhmm(o.arrTime) }}
            </b>
            <span>{{ o.minutes != null ? fmtMinutes(o.minutes) : '' }}</span>
            <span>{{ [o.carrier, o.vehicleNo].filter(Boolean).join(' ') }}</span>
            <span>{{ o.fare ? won(o.fare) : '' }}</span>
          </button>
          <button v-if="!showAll && sortedShown.length > SHOW_LIMIT" type="button" class="linkish transit-more" @click="showAll = true">
            더 보기 ({{ sortedShown.length - SHOW_LIMIT }}편 더)
          </button>
        </div>
        <form v-if="manualOpen" class="transit-manual" @submit.prevent="saveManual">
          <p class="transit-manual-title">✍️ 직접 입력</p>
          <div class="transit-manual-grid">
            <label for="transit-manual-dep">출발 시각
              <input id="transit-manual-dep" name="transit-manual-dep" v-model="manual.depTime" type="time" class="input" required>
            </label>
            <label for="transit-manual-arr">도착 시각
              <input id="transit-manual-arr" name="transit-manual-arr" v-model="manual.arrTime" type="time" class="input" required>
            </label>
            <label for="transit-manual-fare">1인 요금 (원)
              <input id="transit-manual-fare" name="transit-manual-fare" v-model="manual.fare" type="number" min="0" step="100" placeholder="예: 59800" class="input">
            </label>
            <label for="transit-manual-carrier">{{ m.name }} 이름 (선택)
              <input id="transit-manual-carrier" name="transit-manual-carrier" v-model="manual.carrier" type="text" maxlength="50" placeholder="예: KTX, 우등고속" class="input">
            </label>
          </div>
          <div class="form-actions" style="justify-content:flex-start;margin:6px 0 0">
            <button class="btn btn-sm btn-yellow" type="submit">직접 입력한 편 저장</button>
          </div>
        </form>
      </template>

      <template v-else>
        <p style="font-size:14px">{{ localFrom }} → {{ localTo }}</p>
        <template v-if="local">
          <p v-if="noTransit" class="route-none" role="note">
            ⚠ 이 두 곳 사이는 대중교통 길찾기 결과가 없어요 (카카오 대중교통 길찾기는 도시 안·근교 위주예요). 멀리 갈 때는 열차·고속버스 탭에서 골라 보세요.
          </p>
          <template v-else>
            <RouteJourney v-model="localIdx" :options="localOptions" :from-name="localFrom" :to-name="localTo" />
            <small v-if="local.estimated" class="muted">(직선거리로 어림잡은 시간)</small>
          </template>
        </template>
        <p v-else-if="guest" class="muted">로그인하면 이동 시간을 볼 수 있어요</p>
        <p v-else-if="!error" class="muted">경로 찾는 중…</p>
        <div class="form-actions" style="justify-content:flex-start">
          <button class="btn btn-sm btn-yellow" type="button" @click="saveLocal">{{ m.em }} {{ m.name }}로 저장</button>
        </div>
      </template>

      <p v-if="saving" class="muted" style="font-size:13px">역 위치를 찾는 중…</p>
      <p v-if="error" class="muted" style="color:var(--danger);font-size:13px">{{ error }}</p>
      <div v-if="ttFailed" class="form-actions transit-retry" style="justify-content:flex-start;margin:4px 0 8px">
        <button class="btn btn-sm btn-yellow" type="button" :disabled="ttLoading" @click="loadTimetable">다시 불러오기</button>
        <button class="btn btn-sm" type="button" @click="manualOpen = true; ttFailed = false; error = ''">✍️ 직접 입력할게요</button>
      </div>
      <div class="form-actions">
        <button v-if="current" type="button" class="btn btn-ghost" @click="emit('remove')">교통편 지우기</button>
        <button type="button" class="btn" @click="emit('close')">닫기</button>
      </div>
    </div>
  </div>
</template>
