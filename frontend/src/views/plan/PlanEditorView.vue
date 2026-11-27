<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router';
import L from 'leaflet';
import { plansApi } from '@/api/plans';
import { NO_VIEW } from '@/api/views';
import { attractionsApi } from '@/api/attractions';
import { feedsApi } from '@/api/feeds';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { useLeafletMap, textNode } from '@/composables/useLeafletMap';
import { useDebounce } from '@/composables/useDebounce';
import { handleApiError } from '@/utils/apiError';
import { numIcon, evIcon } from '@/utils/mapIcons';
import { dayColor } from '@/utils/constants';
import { fmtShort, won } from '@/utils/format';
import {
  DAY_MS, MAX_DAYS, MAX_ITEMS, WEEK, addDays, buildPlanBody, dayKm, daysBetween, iso, moveItem, resizeDays, spentTotal, toDate,
} from '@/utils/plan';
import PlanDayColumn from '@/components/plan/PlanDayColumn.vue';
import AttractionSearchPanel from '@/components/plan/AttractionSearchPanel.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

const route = useRoute();
const router = useRouter();
const confirm = useConfirmStore();
const toast = useToastStore();

let uid = 0;
const withUid = (it) => ({ ...it, uid: ++uid });
const fromAttraction = (a) => withUid({
  attractionNo: a.no, title: a.title, firstImage1: a.firstImage1, latitude: a.latitude, longitude: a.longitude,
  contentTypeId: a.contentTypeId, visitTime: null, cost: null, memo: null,
});

const state = reactive({
  planId: route.params.id ? Number(route.params.id) : null,
  title: '', startDate: '', endDate: '', budget: 0, memo: '', isPublic: false,
  days: [], curDay: 0,
});
const loadError = ref('');
const dirty = ref(false);
const saving = ref(false);
const showRoute = ref(true);
const evOn = ref(false);
const sheetOpen = ref(false);
const titleInvalid = ref(false);
const dateInvalid = ref(false);
const mapEl = ref(null);
const dayListEl = ref(null);

const map = useLeafletMap(mapEl);
let searchLayer = null;
let evLayer = null;
let searchResults = [];

const touch = () => { dirty.value = true; };
const allItems = computed(() => state.days.flat());
const spent = computed(() => spentTotal(state.days));
const ratio = computed(() => (state.budget > 0 ? Math.min(100, (spent.value / state.budget) * 100) : 0));
const over = computed(() => state.budget > 0 && spent.value > state.budget);
const totalKm = computed(() => state.days.reduce((a, d) => a + dayKm(d), 0));
const dayLabel = (d) => { const dt = toDate(addDays(state.startDate, d)); return `${fmtShort(iso(dt))} (${WEEK[dt.getDay()]})`; };

// ---------------- 지도 ----------------
function drawRoute(fit) {
  map.clear();
  const bounds = [];
  state.days.forEach((items, d) => {
    const pts = [];
    items.forEach((it, i) => {
      if (!it.latitude || !it.longitude) return;
      const p = [it.latitude, it.longitude];
      pts.push(p); bounds.push(p);
      const tip = document.createElement('span');
      tip.textContent = it.title;
      map.addMarker(p, numIcon(i + 1, dayColor(d)), { tooltip: tip });
    });
    if (showRoute.value) map.addRoute(pts, dayColor(d));
  });
  if (fit) map.fitTo(bounds, { padding: [60, 60], maxZoom: 14 });
}
const redraw = (fit = false) => map.whenReady(() => drawRoute(fit));

function drawSearchPins() {
  if (!searchLayer) return;
  searchLayer.clearLayers();
  searchResults.forEach((a) => {
    if (!a.latitude || !a.longitude) return;
    const box = textNode([a.title]);
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'btn btn-sm btn-yellow';
    btn.textContent = '일정에 추가';
    btn.addEventListener('click', () => { addPlace(a); map.getMap().closePopup(); });
    box.appendChild(btn);
    const icon = L.divIcon({ className: '', iconSize: [22, 22], iconAnchor: [11, 11], html: '<div class="pin-search"></div>' });
    L.marker([a.latitude, a.longitude], { icon }).bindPopup(box).addTo(searchLayer);
  });
}

function onResults(list) {
  searchResults = list;
  drawSearchPins();
  const pts = list.filter((a) => a.latitude && a.longitude).map((a) => [a.latitude, a.longitude]);
  map.fitTo(pts, { padding: [60, 60], maxZoom: 14 });
}
function focusPlace(a) {
  if (a.latitude) map.getMap().flyTo([a.latitude, a.longitude], 15, { duration: 0.6 });
}

// ---------------- 충전소 레이어 ----------------
async function loadEv() {
  if (!evOn.value) return;
  const c = map.getMap().getCenter();
  try {
    const res = await feedsApi.chargers({ lat: c.lat, lng: c.lng, radiusKm: 5 });
    evLayer.clearLayers();
    res.stations.forEach((s) => {
      const st = s.state === 'ok' ? `대기 ${s.available}` : s.state === 'use' ? `충전중 ${s.charging}` : '점검중';
      L.marker([s.lat, s.lng], { icon: evIcon(s.state), zIndexOffset: 300 })
        .bindPopup(textNode([s.statNm, `${st} / ${s.total}대${res.mock ? ' · 샘플' : ''}`])).addTo(evLayer);
    });
  } catch (e) {
    toast.show(e.message, 'err');
  }
}
const reloadEv = useDebounce(loadEv, 300);
function toggleEv() {
  evOn.value = !evOn.value;
  if (evOn.value) { evLayer.addTo(map.getMap()); loadEv(); } else { map.getMap().removeLayer(evLayer); evLayer.clearLayers(); }
}
function toggleRoute() { showRoute.value = !showRoute.value; redraw(false); }
function toggleSheet() {
  sheetOpen.value = !sheetOpen.value;
  map.invalidate();
}

// ---------------- 편집 ----------------
function onDates(which, value) {
  const s = which === 'start' ? value || state.startDate : state.startDate;
  let e = which === 'end' ? value || state.endDate : state.endDate;
  if (toDate(e) < toDate(s)) e = s;
  if (daysBetween(s, e) > MAX_DAYS) { e = addDays(s, MAX_DAYS - 1); toast.show('여행 기간은 30일까지예요', 'err'); }
  state.startDate = s; state.endDate = e; dateInvalid.value = false; touch();
  const n = daysBetween(s, e);
  const r = resizeDays(state.days, n);
  state.days = r.days;
  if (r.moved) toast.show(`${n + 1}일차 이후 장소를 마지막 날로 옮겼어요`);
  if (state.curDay >= n) state.curDay = n - 1;
  redraw(false);
}

function onMoved(info) {
  state.days = moveItem(state.days, info);
  touch();
  redraw(false);
}
function removeStop(d, i) { state.days[d].splice(i, 1); touch(); redraw(false); }
function selectDay(d) {
  state.curDay = d;
  dayListEl.value?.querySelector(`[data-day-block="${d}"]`)?.scrollIntoView({ block: 'start' });
}

function addPlace(a) {
  if (allItems.value.length >= MAX_ITEMS) { toast.show('장소는 100개까지 담을 수 있어요', 'err'); return; }
  const day = state.days[state.curDay];
  if (day.some((it) => it.attractionNo === a.no)) { toast.show('이미 담긴 장소예요', 'err'); return; }
  day.push(fromAttraction(a));
  touch();
  redraw(false);
  toast.show(`Day ${state.curDay + 1} 에 담았어요`, 'ok');
  nextTick(() => dayListEl.value?.querySelectorAll('.stops')[state.curDay]?.lastElementChild?.scrollIntoView({ block: 'nearest' }));
}

// ---------------- 저장 ----------------
async function save() {
  if (!state.title.trim()) { titleInvalid.value = true; toast.show('제목을 입력해 주세요', 'err'); return; }
  if (!state.startDate || !state.endDate || toDate(state.endDate) < toDate(state.startDate)) {
    dateInvalid.value = true; toast.show('날짜를 확인해 주세요', 'err'); return;
  }
  saving.value = true;
  try {
    const body = buildPlanBody(state);
    if (state.planId) {
      await plansApi.update(state.planId, body);
    } else {
      const res = await plansApi.create(body);
      state.planId = res.planId;
      dirty.value = false; // 주소만 바꾸므로 이탈 확인 없이
      router.replace(`/plans/${res.planId}/edit`);
    }
    dirty.value = false;
    toast.show('저장했어요', 'ok');
  } catch (e) {
    handleApiError(e);
  } finally {
    saving.value = false;
  }
}

onBeforeRouteLeave(async () => {
  if (!dirty.value) return true;
  return confirm.ask({ title: '저장하지 않고 나갈까요?', message: '바꾼 내용이 사라져요.', okText: '나가기', danger: true });
});
const beforeUnload = (e) => { if (dirty.value) { e.preventDefault(); e.returnValue = ''; } };

// ---------------- 초기화 ----------------
onMounted(async () => {
  window.addEventListener('beforeunload', beforeUnload);
  map.whenReady(() => {
    searchLayer = L.layerGroup().addTo(map.getMap());
    evLayer = L.layerGroup();
    map.onMoveEnd(() => reloadEv());
  });

  if (state.planId) {
    try {
      const res = await plansApi.get(state.planId, NO_VIEW);
      if (!res.mine) {
        toast.show('내 계획만 고칠 수 있어요', 'err');
        router.replace(`/plans/${state.planId}`);
        return;
      }
      const p = res.plan;
      Object.assign(state, {
        title: p.title, startDate: String(p.startDate).slice(0, 10), endDate: String(p.endDate).slice(0, 10),
        budget: p.budget || 0, memo: p.memo || '', isPublic: !!p.isPublic,
      });
      state.days = Array.from({ length: daysBetween(state.startDate, state.endDate) }, () => []);
      res.items.forEach((it) => state.days[it.dayNo - 1].push(withUid({ ...it, visitTime: it.visitTime ? String(it.visitTime).slice(0, 5) : null })));
    } catch (e) {
      loadError.value = e.message;
      return;
    }
  } else {
    const start = iso(new Date(Date.now() + 7 * DAY_MS));
    Object.assign(state, { title: '새 여행', startDate: start, endDate: addDays(start, 1) });
    state.days = [[], []];
    const addNo = Number(route.query.add);
    if (addNo) {
      try {
        state.days[0].push(fromAttraction(await attractionsApi.get(addNo)));
        touch();
      } catch (e) {
        toast.show(e.message, 'err');
      }
    }
  }
  redraw(true);
  map.invalidate();
});
onBeforeUnmount(() => window.removeEventListener('beforeunload', beforeUnload));
</script>

<template>
  <main id="editor" class="wrap">
    <EmptyBox v-if="loadError" em="🧭" title="계획을 불러오지 못했어요" :desc="loadError">
      <RouterLink class="btn btn-coral" to="/plans">목록으로</RouterLink>
    </EmptyBox>
    <div v-show="!loadError" class="planner">
      <aside id="sheet" class="planner-side" :class="{ expanded: sheetOpen }">
        <button class="sheet-handle" type="button" aria-label="목록 펼치기" @click="toggleSheet"></button>
        <div class="planner-head">
          <input v-model="state.title" class="title-input" :class="{ invalid: titleInvalid }" aria-label="여행 제목" maxlength="100"
                 placeholder="여행 제목" @input="touch(); titleInvalid = false">
          <div class="dates">
            <input type="date" :value="state.startDate" :class="{ invalid: dateInvalid }" aria-label="출발일" @change="onDates('start', $event.target.value)"> ~
            <input type="date" :value="state.endDate" :class="{ invalid: dateInvalid }" aria-label="도착일" @change="onDates('end', $event.target.value)">
            <label class="switch" style="margin-left:auto"><input v-model="state.isPublic" type="checkbox" @change="touch"> 공개</label>
          </div>
          <div style="font-size:13px;display:flex;align-items:center;gap:6px;flex-wrap:wrap">
            경비 <b>{{ won(spent) }}</b> / 예산
            <input type="number" min="0" step="10000" placeholder="0" aria-label="예산" style="width:110px;height:30px;border:var(--bd);border-radius:8px;padding:0 8px"
                   :value="state.budget || ''" @input="state.budget = Number($event.target.value) || 0; touch()">
          </div>
          <div class="budget-bar" :class="{ over }"><i :style="{ width: ratio + '%' }"></i></div>
        </div>
        <div class="day-tabs">
          <button v-for="(_, d) in state.days" :key="d" type="button" :class="{ on: d === state.curDay }" :style="{ '--c': dayColor(d) }" @click="selectDay(d)">Day {{ d + 1 }}</button>
        </div>
        <div ref="dayListEl" class="day-list">
          <PlanDayColumn v-for="(items, d) in state.days" :key="d" :d="d" :items="items" :label="dayLabel(d)"
                         @moved="onMoved" @remove="removeStop" @change="touch" />
        </div>
        <div class="planner-foot">
          <span>이동 <b>{{ totalKm.toFixed(1) }}km</b> · 장소 <b>{{ allItems.length }}</b>곳</span>
          <button class="btn btn-forest btn-sm" type="button" :disabled="saving" @click="save">저장</button>
        </div>
      </aside>
      <section class="planner-map">
        <div ref="mapEl" class="map"></div>
        <AttractionSearchPanel v-show="!sheetOpen" @results="onResults" @add="addPlace" @focus="focusPlace" />
        <div class="map-tools">
          <button class="btn btn-sm" :class="{ on: showRoute }" type="button" @click="toggleRoute">🧭 경로</button>
          <button class="btn btn-sm" :class="{ on: evOn }" type="button" @click="toggleEv">⚡ 충전소</button>
        </div>
      </section>
    </div>
  </main>
</template>
