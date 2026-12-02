<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router';
import L from 'leaflet';
import { plansApi } from '@/api/plans';
import { NO_VIEW } from '@/api/views';
import { attractionsApi } from '@/api/attractions';
import { feedsApi } from '@/api/feeds';
import { routesApi } from '@/api/routes';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { useLeafletMap, textNode } from '@/composables/useLeafletMap';
import { useDebounce } from '@/composables/useDebounce';
import { useRouteLegs } from '@/composables/useRouteLegs';
import { clearSnapshot, parsePrefill, readSnapshot, restoreSnapshot, writeSnapshot } from '@/utils/guestPlan';
import { handleApiError } from '@/utils/apiError';
import { numIcon, evIcon, stationIcon } from '@/utils/mapIcons';
import { dayColor } from '@/utils/constants';
import { fmtShort, won } from '@/utils/format';
import {
  DAY_MS, MAX_DAYS, MAX_ITEMS, MAX_REGIONS, MODES, WEEK, addDays, allItemsOf, blockKey, buildPlanBody, dayItems, dayKm,
  daysBetween, daysFromDetail, iso, newUid, placeKey, placeRegionName, prevBlock, resizeDays, spentTotal, toDate,
} from '@/utils/plan';
import { OpError, PLAN_FIELDS, applyOp } from '@/utils/planOps';
import { buildLegs, effectiveLeg, estimateMinutes, fmtMinutes, legKm, parseChoice } from '@/utils/route';
import { buildSchedule } from '@/utils/schedule';
import { locateTransit, needsCoords, transitFareTotal, transitsByBlock } from '@/utils/transit';
import PlanDayColumn from '@/components/plan/PlanDayColumn.vue';
import AttractionSearchPanel from '@/components/plan/AttractionSearchPanel.vue';
import TransitPicker from '@/components/plan/TransitPicker.vue';
import SearchDock from '@/components/plan/SearchDock.vue';
import PlacePeek from '@/components/plan/PlacePeek.vue';
import PlanGuide from '@/components/plan/PlanGuide.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

/**
 * 편집은 모두 op(docs/ROOM_PLAN_OPS.md) 로 한다 : dispatch(op) → applyOp 로 새 상태 → 화면 반영 → 'op' 이벤트.
 * 여행방 공동 편집에서는 감싼 쪽이 'op' 를 서버로 보내고, 다른 사람의 op 는 applyRemoteOp 로 넣는다 (저장·이벤트 없이).
 * 날짜·공개 여부는 op 가 아니다 (방은 날짜를 방이 정하고 계획안은 항상 비공개).
 */
const emit = defineEmits(['op']);

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const confirm = useConfirmStore();
const toast = useToastStore();

/** 장소 uid : 서버가 준 안정 ID 그대로, 새 장소는 새 UUID */
const withUid = (it) => ({ ...it, uid: it.uid || newUid() });
const fromAttraction = (a) => withUid({
  attractionNo: a.no, title: a.title, firstImage1: a.firstImage1, latitude: a.latitude, longitude: a.longitude,
  contentTypeId: a.contentTypeId, areaCode: a.areaCode, siGunGuCode: a.siGunGuCode, sidoName: a.sidoName, gugunName: a.gugunName,
  visitTime: null, stayMinutes: null, cost: null, memo: null, pinned: Number(a.contentTypeId) === 32, legMode: null, // 숙소는 자동 📌
});

const state = reactive({
  planId: route.params.id ? Number(route.params.id) : null,
  title: '', startDate: '', endDate: '', budget: 0, memo: '', isPublic: false,
  defaultMode: 'TRANSIT', autoWalk: true, dayStart: '09:00',
  /** days[d] = 지역 블록 배열, 블록 = { uid, sidoCode, gugunCode, name, mode, items[] } */
  days: [], curDay: 0,
  /** 장소를 담을 활성 블록 uid */
  activeUid: null,
  /** 도착 블록 uid → 교통편 (연결 카드) */
  transits: {},
});
/** 교통편 고르기 모달 { d, b, fromBlock, toBlock, date, current } */
const picker = ref(null);
const loadError = ref('');
const dirty = ref(false);
const saving = ref(false);
const showRoute = ref(true);
const evOn = ref(false);
const sheetOpen = ref(false);
const titleInvalid = ref(false);
const dateInvalid = ref(false);
/** 주소의 ?sido= 로 검색 패널 시도를 미리 고른다 (새 계획에서만) */
const prefillSido = ref(null);
const mapEl = ref(null);
const dayListEl = ref(null);

const map = useLeafletMap(mapEl);
let searchLayer = null;
let evLayer = null;
let searchResults = [];

const touch = () => { dirty.value = true; };

// ---------------- op 적용 ----------------
/** applyOp 결과를 화면 상태에 넣는다 (계획 값·Day·교통편만 — 날짜·선택 같은 화면 값은 그대로) */
function commit(next) {
  PLAN_FIELDS.forEach((f) => { if (next[f] !== state[f]) state[f] = next[f]; });
  state.days = next.days;
  state.transits = next.transits;
  if (state.curDay >= state.days.length) state.curDay = Math.max(0, state.days.length - 1);
  if (state.activeUid && !findBlock(state.activeUid)) selectDay(state.curDay);
}
/**
 * 내 편집 하나 : 적용 → 표시 → 'op' 이벤트. 거절(OpError)이면 안내하고 false.
 * opts.quiet : 안내 없이 · opts.redraw=false : 지도를 다시 그리지 않음 (입력칸 타이핑)
 */
function dispatch(op, { quiet = false, redraw: draw = true } = {}) {
  let next;
  try {
    next = applyOp(state, op);
  } catch (e) {
    if (!(e instanceof OpError)) throw e;
    if (!quiet) toast.show(e.message, 'err');
    return false;
  }
  commit(next);
  touch();
  if (draw) redraw(false);
  emit('op', op);
  return true;
}
/** 다른 사람의 op (여행방) : 적용만 하고 저장 표시·이벤트는 없다. 거절되면 OpError 를 그대로 던진다 (감싼 쪽이 다시 받기) */
function applyRemoteOp(op) {
  commit(applyOp(state, op));
  redraw(false);
}
defineExpose({ applyRemoteOp, dispatch });

/** 목록 안 위치(index) → "누구 뒤" uid (드래그 결과를 op 로). 옮기는 대상은 빼고 센다 */
const afterOf = (list, skipUid, index) => {
  const rest = list.filter((x) => x.uid !== skipUid);
  return index > 0 ? rest[Math.min(index, rest.length) - 1].uid : null;
};
const updateItem = (uid, set, opts) => dispatch({ type: 'UPDATE_ITEM', uid, set }, opts);
const setPlan = (set, opts) => dispatch({ type: 'SET_PLAN', set }, opts);
const allItems = computed(() => allItemsOf(state.days));
const links = computed(() => state.days.map((bs, d) => bs.map((_, b) => prevBlock(state.days, d, b))));
const findBlock = (uid) => state.days.flat().find((b) => b.uid === uid) || null;
const activeBlock = computed(() => findBlock(state.activeUid));
const transitFare = computed(() => transitFareTotal(state.transits, links.value, state.days));
const spent = computed(() => spentTotal(state.days) + transitFare.value); // 경비 = 장소 비용 + 도시 간 교통비
const ratio = computed(() => (state.budget > 0 ? Math.min(100, (spent.value / state.budget) * 100) : 0));
const over = computed(() => state.budget > 0 && spent.value > state.budget);
const totalKm = computed(() => state.days.reduce((a, d) => a + dayKm(dayItems(d)), 0));

// ---------------- 구간 이동 시간 (블록 안 이웃 장소 사이) ----------------
const routeLegs = useRouteLegs({ onUpdate: () => redraw(false), enabled: () => auth.isLoggedIn }); // 비로그인은 서버 길찾기 없이 직선거리 추정
/** 고른 경로가 있으면 그 값, 아니면 자동 (가장 빠른 경로 · 추정) */
const legRes = (leg) => effectiveLeg(leg, routeLegs);
const optimizingUid = ref(null);
const legs = computed(() => buildLegs(state.days, state));
/** 블록 uid → { 도착 장소 uid → { leg, res } } */
const legsByBlock = computed(() => {
  const out = {};
  state.days.forEach((bs) => bs.forEach((b) => { out[b.uid] = {}; }));
  const owner = {};
  state.days.forEach((bs) => bs.forEach((b) => b.items.forEach((it) => { owner[it.uid] = b.uid; })));
  legs.value.forEach((leg) => { if (leg.kind === 'inner') out[owner[leg.toUid]][leg.toUid] = { leg, res: legRes(leg) }; });
  return out;
});
/** 블록 uid → { in: 앞 장소→출발역, out: 도착역→첫 장소 } 각각 { leg, res } */
const accessByBlock = computed(() => {
  const out = {};
  legs.value.forEach((leg) => { if (leg.kind !== 'inner') (out[leg.blockUid] ||= {})[leg.kind] = { leg, res: legRes(leg) }; });
  return out;
});
/** 장소 uid → 앞 장소에서 오는 구간 분 */
const innerMinutes = computed(() => {
  const out = {};
  Object.values(legsByBlock.value).forEach((m) => Object.entries(m).forEach(([uid, v]) => { out[uid] = v.res.minutes; }));
  return out;
});
/** 교통편을 안 고른 지역 사이 : 앞 블록 마지막 → 첫 장소 직선거리로 자동차 추정 */
function gapMinutes(blockUid) {
  for (let d = 0; d < state.days.length; d++) {
    const b = state.days[d].findIndex((x) => x.uid === blockUid);
    if (b < 0) continue;
    const prev = links.value[d][b]?.prev;
    const km = prev ? legKm(prev.items[prev.items.length - 1], state.days[d][b].items[0]) : null;
    return km == null ? 0 : estimateMinutes(km, 'CAR');
  }
  return 0;
}
const schedule = computed(() => buildSchedule(state.days, {
  dayStart: state.dayStart, links: links.value, transits: state.transits,
  dates: state.startDate ? state.days.map((_, d) => addDays(state.startDate, d)) : null, // 밤을 넘기는 교통편
  legMinutes: (uid) => innerMinutes.value[uid] ?? null,
  access: (uid) => ({ in: accessByBlock.value[uid]?.in?.res.minutes ?? null, out: accessByBlock.value[uid]?.out?.res.minutes ?? null }),
  gapMinutes,
}));
const moveTotal = computed(() => {
  const rs = legs.value.map((l) => legRes(l));
  return { min: rs.reduce((a, r) => a + r.minutes, 0), estimated: rs.some((r) => r.estimated), fare: rs.reduce((a, r) => a + (r.fare || 0), 0) };
});
// 고른 경로가 있는 구간은 다시 묻지 않는다
const autoLegs = () => legs.value.filter((l) => !l.choice);
watch(() => legs.value.map((l) => l.key).join('|'), () => routeLegs.refresh(autoLegs()));

const dayLabel = (d) => { const dt = toDate(addDays(state.startDate, d)); return `${fmtShort(iso(dt))} (${WEEK[dt.getDay()]})`; };

// ---------------- 지도 ----------------
function drawRoute(fit) {
  map.clear();
  const bounds = [];
  const byTo = {};
  legs.value.forEach((l) => { byTo[l.toUid] = l; });
  state.days.forEach((blocks, d) => {
    dayItems(blocks).forEach((it, i) => {
      if (!it.latitude || !it.longitude) return;
      const p = [it.latitude, it.longitude];
      bounds.push(p);
      const tip = document.createElement('span');
      tip.textContent = it.title;
      map.addMarker(p, numIcon(i + 1, dayColor(d)), { tooltip: tip });
    });
    if (!showRoute.value) return;
    // 역·터미널·공항 핀
    blocks.forEach((blk) => {
      const t = state.transits[blk.uid];
      if (!t) return;
      [[t.fromLat, t.fromLng, t.fromName], [t.toLat, t.toLng, t.toName]].forEach(([lat, lng, name]) => {
        if (lat == null || lng == null) return;
        const tip = document.createElement('span');
        tip.textContent = name || '';
        map.addMarker([lat, lng], stationIcon(t.mode, dayColor(d)), { tooltip: tip });
        bounds.push([lat, lng]);
      });
    });
    // 역까지 가는 길 (앞 장소 → 출발역, 도착역 → 첫 장소)
    blocks.forEach((blk) => Object.values(accessByBlock.value[blk.uid] || {}).forEach(({ res }) => {
      map.addRoute(res.path, dayColor(d), res.estimated ? { weight: 3 } : { dashArray: null, opacity: 0.6, weight: 3 });
    }));
    // 블록 안 : 카카오 경로선(추정이면 점선 직선) · 블록 사이(도시 간 이동) : 점선 직선
    let prev = null;
    blocks.forEach((blk) => blk.items.forEach((it, i) => {
      if (!it.latitude || !it.longitude) return;
      const leg = i > 0 ? byTo[it.uid] : null;
      if (leg) {
        const r = legRes(leg);
        map.addRoute(r.path, dayColor(d), r.estimated ? {} : { dashArray: null, opacity: 0.85 });
      } else if (prev) {
        // 블록 사이 : 역·공항 좌표가 있으면 출발역 → 도착역 (역까지 가는 길은 위에서 그림), 없으면 장소끼리 직선
        const t = i === 0 ? state.transits[blk.uid] : null;
        const hop = t?.fromLat != null && t?.toLat != null ? [[t.fromLat, t.fromLng], [t.toLat, t.toLng]] : [prev, [it.latitude, it.longitude]];
        map.addRoute(hop, dayColor(d), { weight: 3, opacity: 0.6 });
      }
      prev = [it.latitude, it.longitude];
    }));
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
    const info = document.createElement('button');
    info.type = 'button';
    info.className = 'btn btn-sm';
    info.style.marginLeft = '6px';
    info.textContent = '정보 보기';
    info.addEventListener('click', () => { peek.value = a; map.getMap().closePopup(); });
    box.appendChild(btn);
    box.appendChild(info);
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
/** 검색 결과에서 연 장소 정보 패널 (같은 장소를 다시 누르면 닫는다) */
const peek = ref(null);
function focusPlace(a) {
  if (peek.value?.no === a.no) { peek.value = null; return; }
  peek.value = a;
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
        .bindPopup(textNode([s.statNm, `${st} / ${s.total}대${res.mock ? ' · 예시' : ''}`])).addTo(evLayer);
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

/** 장소 드래그 (같은 지역 블록 사이만 — 다른 지역이면 applyOp 가 거절) */
function onMoved({ fromDay, fromBlock, toDay, toBlock, oldIndex, newIndex }) {
  const it = state.days[fromDay]?.[fromBlock]?.items[oldIndex];
  const dst = state.days[toDay]?.[toBlock];
  if (!it || !dst) return;
  dispatch({ type: 'MOVE_ITEM', uid: it.uid, to: { blockUid: dst.uid, afterUid: afterOf(dst.items, it.uid, newIndex) } }, { quiet: true });
}
function onBlockMoved({ fromDay, toDay, oldIndex, newIndex }) {
  const blk = state.days[fromDay]?.[oldIndex];
  if (!blk) return;
  dispatch({ type: 'MOVE_BLOCK', blockUid: blk.uid, dayNo: toDay + 1, afterBlockUid: afterOf(state.days[toDay], blk.uid, newIndex) });
}
function removeStop(d, b, i) {
  const it = state.days[d][b].items[i];
  if (it) dispatch({ type: 'REMOVE_ITEM', uid: it.uid }); // 빈 블록 정리·이웃 같은 지역 합치기는 applyOp 가
}
function openTransit(d, b) {
  const block = state.days[d][b];
  const prev = links.value[d][b].prev;
  if (!prev) return;
  if (!prev.items.length || !block.items.length) { toast.show('장소가 담긴 블록 사이에서 고를 수 있어요', 'err'); return; }
  picker.value = { fromBlock: prev, toBlock: block, date: addDays(state.startDate, d), current: state.transits[block.uid] || null };
}
/** 좌표 없는 교통편의 역·공항 위치를 다시 찾는다 (찾으면 다음 저장 때 함께 저장) */
async function relocate(d, b, quiet = false) {
  const block = state.days[d][b];
  const t = state.transits[block.uid];
  const prev = links.value[d][b]?.prev;
  if (!auth.isLoggedIn || !needsCoords(t) || !prev) return; // 비로그인은 역 위치를 서버에 묻지 않는다
  const next = await locateTransit(t, prev, block);
  if (needsCoords(next)) { if (!quiet) toast.show('위치를 아직 못 찾았어요. 잠시 뒤 다시 시도해 주세요', 'err'); return; }
  // 찾는 사이 교통편이 바뀌었으면(다시 고름·삭제) 덮어쓰지 않는다
  if (state.transits[block.uid] !== t) return;
  if (dispatch({ type: 'SET_TRANSIT', toBlockUid: block.uid, transit: next }, { quiet }) && !quiet) toast.show('역 위치를 찾아 가는 시간을 넣었어요', 'ok');
}
function relocateAll() {
  state.days.forEach((bs, d) => bs.forEach((blk, b) => { if (needsCoords(state.transits[blk.uid])) relocate(d, b, true); }));
}

/** 이동 방법 고르기 : target = { kind: 'inner', i } | { kind: 'in' | 'out' }, choice = null 이면 자동 */
function chooseRoute(d, b, target, choice) {
  const block = state.days[d][b];
  let ok;
  if (target.kind === 'inner') {
    const it = block.items[target.i];
    if (!it) return;
    ok = updateItem(it.uid, { legChoice: choice, legMode: choice ? choice.mode : null });
  } else {
    const t = state.transits[block.uid];
    if (!t) return;
    // 교통편은 스냅샷 통째로 (고른 경로도 그 안에)
    ok = dispatch({ type: 'SET_TRANSIT', toBlockUid: block.uid, transit: { ...t, [target.kind === 'in' ? 'inChoice' : 'outChoice']: choice } });
  }
  if (ok) toast.show(choice ? '이 구간 경로를 바꿨어요' : '가장 빠른 경로(자동)로 돌렸어요', 'ok');
}
/** 패널에서 마우스를 올린 후보 경로를 지도에 진하게 */
let previewLayer = null;
function previewRoute(path) {
  if (!previewLayer) return;
  previewLayer.clearLayers();
  if (path?.length > 1) {
    L.polyline(path, { color: '#2b2118', weight: 8, opacity: 0.45 }).addTo(previewLayer);
    map.fitTo(path, { padding: [80, 80], maxZoom: 15 });
  }
}

/** 지도 위 장소 검색 패널 접기 (지도를 넓게 볼 때) — 이 기기에 기억 */
const SEARCH_KEY = 'enjoytrip.plan.searchOpen';
const searchOpen = ref((() => { try { return localStorage.getItem(SEARCH_KEY) !== '0'; } catch { return true; } })());
watch(searchOpen, (v) => {
  try { localStorage.setItem(SEARCH_KEY, v ? '1' : '0'); } catch { /* 저장 못 해도 동작 */ }
});

function saveTransit(t) {
  const uid = picker.value.toBlock.uid;
  picker.value = null;
  if (dispatch({ type: 'SET_TRANSIT', toBlockUid: uid, transit: t })) toast.show('교통편을 담았어요', 'ok');
}
function removeTransit() {
  const uid = picker.value.toBlock.uid;
  picker.value = null;
  dispatch({ type: 'SET_TRANSIT', toBlockUid: uid, transit: null });
}

function setMode(d, b, mode) { dispatch({ type: 'SET_BLOCK_MODE', blockUid: state.days[d][b].uid, mode: mode || null }); }
function setLegMode(d, b, i, mode) { updateItem(state.days[d][b].items[i].uid, { legMode: mode || null }); }
function togglePin(d, b, i) { const it = state.days[d][b].items[i]; updateItem(it.uid, { pinned: !it.pinned }, { redraw: false }); }
/** 장소 칸 입력 (머무는 분·비용·메모·도착 고정) — 타이핑 중엔 지도를 다시 그리지 않는다 */
function setItem(uid, set) { updateItem(uid, set, { redraw: false }); }

/** 블록 안 순서 최적화 → 바로 반영 + 토스트 "되돌리기" */
async function optimize(d, b) {
  if (!auth.isLoggedIn) return; // 서버 길찾기가 필요해요 (버튼도 막혀 있음)
  const blk = state.days[d][b];
  const blockUid = blk.uid;
  const before = blk.items.map((it) => it.uid); // 서버가 돌려주는 순서는 보낼 때의 목록 기준
  optimizingUid.value = blockUid;
  try {
    const r = await routesApi.optimize(blk, state);
    if (r.order.every((v, i) => v === i)) { toast.show('이미 가장 빠른 순서예요', 'ok'); return; }
    // 계산하는 사이 장소가 바뀌었으면 applyOp 가 TARGET_GONE 으로 거절한다
    const reorder = (order, msg) => {
      if (!dispatch({ type: 'REORDER_BLOCK', blockUid, order }, { quiet: true })) { toast.show(msg, 'err'); return false; }
      return true;
    };
    if (!reorder(r.order.map((i) => before[i]), '계산하는 사이 장소가 바뀌었어요. 다시 눌러 주세요')) return;
    toast.show(`순서를 바꿨어요 · 약 ${fmtMinutes(r.beforeMin)} → ${fmtMinutes(r.afterMin)}`, 'ok', {
      label: '되돌리기',
      run: () => reorder(before, '그 사이 장소가 바뀌어 되돌릴 수 없어요'),
    });
  } catch (e) {
    handleApiError(e);
  } finally {
    optimizingUid.value = null;
  }
}
function activate(d, b) { state.curDay = d; state.activeUid = state.days[d][b].uid; }
function selectDay(d) {
  state.curDay = d;
  const day = state.days[d] || [];
  state.activeUid = day.length ? day[day.length - 1].uid : null;
}
function goDay(d) {
  selectDay(d);
  dayListEl.value?.querySelector(`[data-day-block="${d}"]`)?.scrollIntoView({ block: 'start' });
}

/**
 * 담을 블록 고르기 : 활성 블록(현재 Day)과 지역이 같으면 그 블록, 아니면 Day 의 마지막 블록과 같으면 그 블록,
 * 둘 다 아니면 "새 지역 블록을 만들까요?" 확인 후 Day 끝에 새 블록 (빈 Day 는 확인 없이)
 * → { uid, name, to } (to = op 배치 : 그 블록 맨 뒤 · 새 블록)
 */
const intoBlock = (blk) => ({ uid: blk.uid, name: blk.name, to: { blockUid: blk.uid, afterUid: blk.items[blk.items.length - 1]?.uid ?? null } });
async function targetBlock(a) {
  const day = state.days[state.curDay];
  const key = placeKey(a);
  const active = day.find((b) => b.uid === state.activeUid);
  if (active && blockKey(active) === key) return intoBlock(active);
  const last = day[day.length - 1];
  if (last && blockKey(last) === key) return intoBlock(last);
  if (state.days.flat().length >= MAX_REGIONS) { toast.show('지역 블록은 60개까지 만들 수 있어요', 'err'); return null; }
  if (day.length) {
    const cur = active || last;
    const ok = await confirm.ask({
      title: `새 '${placeRegionName(a)}' 블록을 만들까요?`,
      message: `'${cur.name}' 과(와) 다른 지역이에요. Day ${state.curDay + 1} 끝에 새 지역 블록을 만들어 담아요.`,
      okText: '만들어 담기',
    });
    if (!ok) return null;
  }
  return newBlockAt(a, state.curDay, state.days[state.curDay]); // 확인하는 사이 Day 가 바뀌었을 수 있어 다시 읽는다
}
/** Day d 끝에 새 블록 (uid 는 보내는 쪽이 만든다 — 낙관적 반영과 서버 결과가 같게) */
function newBlockAt(a, d, day) {
  const uid = newUid();
  return { uid, name: placeRegionName(a), to: { newBlock: { uid, dayNo: d + 1, afterBlockUid: day[day.length - 1]?.uid ?? null, mode: null } } };
}

async function addPlace(a) {
  if (allItems.value.length >= MAX_ITEMS) { toast.show('장소는 100개까지 담을 수 있어요', 'err'); return; }
  const day = state.days[state.curDay];
  if (dayItems(day).some((it) => it.attractionNo === a.no)) { toast.show('이미 담긴 장소예요', 'err'); return; }
  const blk = await targetBlock(a);
  if (!blk) return;
  // op 의 item 에는 표시 값(이름·사진·좌표·지역 코드)도 실린다 — 받는 쪽이 관광지 조회 없이 바로 그릴 수 있게
  if (!dispatch({ type: 'ADD_ITEM', item: fromAttraction(a), to: blk.to })) return;
  state.activeUid = blk.uid;
  toast.show(`Day ${state.curDay + 1} · ${blk.name} 에 담았어요`, 'ok');
  nextTick(() => dayListEl.value?.querySelector(`[data-b-uid="${blk.uid}"] .stops`)?.lastElementChild?.scrollIntoView({ block: 'nearest' }));
}

// ---------------- 저장 ----------------
async function save() {
  if (!state.title.trim()) { titleInvalid.value = true; toast.show('제목을 입력해 주세요', 'err'); return; }
  if (!state.startDate || !state.endDate || toDate(state.endDate) < toDate(state.startDate)) {
    dateInvalid.value = true; toast.show('날짜를 확인해 주세요', 'err'); return;
  }
  if (!auth.isLoggedIn) { // 로그인 전 : 작성 내용을 보관하고 로그인으로. 돌아오면 자동 저장
    guestSave.cancel();
    writeSnapshot(state);
    dirty.value = false;
    toast.show('저장하려면 로그인해 주세요. 작성한 내용은 그대로 있어요');
    router.push({ name: 'login', query: { redirect: '/plans/new?resume=1' } });
    return;
  }
  saving.value = true;
  try {
    const body = buildPlanBody(state);
    if (state.planId) {
      await plansApi.update(state.planId, body);
    } else {
      const res = await plansApi.create(body);
      clearSnapshot();
      guestSave.cancel();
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
    previewLayer = L.layerGroup().addTo(map.getMap());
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
        defaultMode: p.defaultMode || 'TRANSIT', autoWalk: p.autoWalk !== false,
        dayStart: p.dayStart ? String(p.dayStart).slice(0, 5) : '09:00',
      });
      state.days = daysFromDetail(res.regions || [], res.items, daysBetween(state.startDate, state.endDate),
        (it) => withUid({ ...it, visitTime: it.visitTime ? String(it.visitTime).slice(0, 5) : null, legChoice: parseChoice(it.legChoice) }));
      state.transits = transitsByBlock(state.days, (res.transits || []).map((t) => ({
        ...t, inChoice: parseChoice(t.inChoice), outChoice: parseChoice(t.outChoice),
      })));
    } catch (e) {
      loadError.value = e.message;
      return;
    }
  } else {
    const snap = readSnapshot();
    if (snap) {
      // 로그인 전에 만들던 계획 (또는 로그인하고 돌아온 길)
      resumeSnap = snap;
      applyState(restoreSnapshot(snap, withUid));
      toast.show('작성하던 계획을 불러왔어요');
    } else {
      resetBlank();
      const pre = parsePrefill(route.query);
      if (pre.startDate) {
        Object.assign(state, { startDate: pre.startDate, endDate: pre.endDate });
        state.days = Array.from({ length: daysBetween(pre.startDate, pre.endDate) }, () => []);
      }
      prefillSido.value = pre.sido;
    }
    const addNo = Number(route.query.add);
    if (addNo) {
      try {
        const a = await attractionsApi.get(addNo);
        dispatch({ type: 'ADD_ITEM', item: fromAttraction(a), to: newBlockAt(a, 0, state.days[0]).to }, { redraw: false });
      } catch (e) {
        toast.show(e.message, 'err');
      }
    }
  }
  selectDay(state.curDay < state.days.length ? state.curDay : 0);
  relocateAll(); // 예전에 좌표 없이 저장된 교통편 (카카오 검색 실패 등)
  routeLegs.refresh(autoLegs(), true);
  redraw(true);
  map.invalidate();
  ready = true;
  // 로그인하고 돌아왔으면 보관한 계획을 한 번 자동 저장
  if (!state.planId && resumeSnap && auth.isLoggedIn && route.query.resume === '1') await save();
});
onBeforeUnmount(() => window.removeEventListener('beforeunload', beforeUnload));

// ---------------- 비로그인 임시 보관 ----------------
let ready = false;
let resumeSnap = null;
const guestSave = useDebounce(() => { if (!auth.isLoggedIn && !state.planId) writeSnapshot(state); }, 600);
watch(state, () => { if (ready && !auth.isLoggedIn && !state.planId) guestSave(); }, { deep: true });

function applyState(r) {
  const { days, transits, curDay, ...rest } = r;
  Object.assign(state, rest, { curDay });
  state.days = days;
  state.transits = transits;
  state.activeUid = null;
  selectDay(curDay);
}
function resetBlank() {
  const start = iso(new Date(Date.now() + 7 * DAY_MS));
  Object.assign(state, {
    title: '새 여행', startDate: start, endDate: addDays(start, 1), budget: 0, memo: '', isPublic: false,
    defaultMode: 'TRANSIT', autoWalk: true, dayStart: '09:00', curDay: 0, activeUid: null, transits: {},
  });
  state.days = [[], []];
}
/** 보관해 둔 계획을 버리고 빈 계획으로 */
async function startOver() {
  const ok = await confirm.ask({ title: '새로 시작할까요?', message: '지금 담아 둔 내용이 사라져요.', okText: '새로 시작', danger: true });
  if (!ok) return;
  guestSave.cancel();
  clearSnapshot();
  resumeSnap = null;
  resetBlank();
  selectDay(0);
  dirty.value = false;
  routeLegs.refresh(autoLegs(), true);
  redraw(true);
}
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
          <input :value="state.title" class="title-input" :class="{ invalid: titleInvalid }" aria-label="여행 제목" maxlength="100"
                 placeholder="여행 제목" @input="setPlan({ title: $event.target.value }, { redraw: false }); titleInvalid = false">
          <div class="dates">
            <input type="date" :value="state.startDate" :class="{ invalid: dateInvalid }" aria-label="출발일" @change="onDates('start', $event.target.value)"> ~
            <input type="date" :value="state.endDate" :class="{ invalid: dateInvalid }" aria-label="도착일" @change="onDates('end', $event.target.value)">
            <label class="switch" style="margin-left:auto"><input v-model="state.isPublic" type="checkbox" @change="touch"> 공개</label>
          </div>
          <div style="font-size:13px;display:flex;align-items:center;gap:6px;flex-wrap:wrap">
            경비 <b>{{ won(spent) }}</b> / 예산
            <input type="number" min="0" step="10000" placeholder="0" aria-label="예산" style="width:110px;height:30px;border:var(--bd);border-radius:8px;padding:0 8px"
                   :value="state.budget || ''" @input="setPlan({ budget: Number($event.target.value) || 0 }, { redraw: false })">
          </div>
          <div class="budget-bar" :class="{ over }"><i :style="{ width: ratio + '%' }"></i></div>
          <small v-if="transitFare" class="muted" style="font-size:12px">경비에 도시 간 교통비 {{ won(transitFare) }} 포함</small>
          <div class="mode-row">
            기본 이동
            <select :value="state.defaultMode" class="mode-select" aria-label="기본 이동 수단" @change="setPlan({ defaultMode: $event.target.value })">
              <option v-for="m in MODES" :key="m.id" :value="m.id">{{ m.em }} {{ m.name }}</option>
            </select>
            <label class="switch"><input :checked="state.autoWalk" type="checkbox" @change="setPlan({ autoWalk: $event.target.checked })"> 가까우면 도보</label>
            <label style="display:flex;align-items:center;gap:4px">하루 시작
              <input :value="state.dayStart" type="time" class="mode-select" aria-label="하루 시작 시각"
                     @change="$event.target.value ? setPlan({ dayStart: $event.target.value }, { redraw: false }) : ($event.target.value = state.dayStart)">
            </label>
          </div>
        </div>
        <div class="day-tabs">
          <button v-for="(_, d) in state.days" :key="d" type="button" :class="{ on: d === state.curDay }" :style="{ '--c': dayColor(d) }" @click="goDay(d)">Day {{ d + 1 }}</button>
        </div>
        <div ref="dayListEl" class="day-list">
          <PlanDayColumn v-for="(blocks, d) in state.days" :key="d" :d="d" :blocks="blocks" :links="links[d]" :label="dayLabel(d)" :date="addDays(state.startDate, d)"
                         :default-mode="state.defaultMode" :active-uid="state.activeUid"
                         :legs-by-block="legsByBlock" :optimizing-uid="optimizingUid" :transits="state.transits"
                         :access-by-block="accessByBlock" :schedule="schedule"
                         @moved="onMoved" @block-moved="onBlockMoved" @remove="removeStop" @update="setItem"
                         @activate="activate" @mode="setMode" @leg-mode="setLegMode" @pin="togglePin" @optimize="optimize" @transit="openTransit" @relocate="relocate"
                         @choose="chooseRoute" @preview="previewRoute" />
        </div>
        <div class="planner-foot">
          <span :title="routeLegs.live.value === false ? '길찾기 정보를 받지 못해 직선거리로 어림잡았어요' : '블록 안 이동만 (도시 간 이동 제외)'">
            이동 <b>{{ moveTotal.estimated ? '약 ' : '' }}{{ fmtMinutes(moveTotal.min) }}</b> · {{ totalKm.toFixed(1) }}km<template v-if="moveTotal.fare"> · 시내 교통비 {{ won(moveTotal.fare) }}</template> · 장소 <b>{{ allItems.length }}</b>곳
          </span>
          <button v-if="!state.planId" class="linkish" type="button" style="margin-left:auto" @click="startOver">새로 시작</button>
          <button class="btn btn-forest btn-sm" type="button" :disabled="saving" @click="save">저장</button>
        </div>
      </aside>
      <section class="planner-map">
        <div ref="mapEl" class="map"></div>
        <SearchDock v-show="!sheetOpen" v-model="searchOpen">
          <AttractionSearchPanel :prefer-sido="activeBlock?.sidoCode ?? prefillSido" :region-name="activeBlock?.name ?? ''"
                               @results="onResults" @add="addPlace" @focus="focusPlace" />
        </SearchDock>
        <PlacePeek v-if="peek" :key="peek.no" :attraction="peek" @add="addPlace" @close="peek = null" />
        <div class="map-tools">
          <button class="btn btn-sm" :class="{ on: showRoute }" type="button" @click="toggleRoute">🧭 경로</button>
          <button class="btn btn-sm" :class="{ on: evOn }" type="button" @click="toggleEv">⚡ 충전소</button>
        </div>
      </section>
    </div>
    <PlanGuide />
    <TransitPicker v-if="picker" :from-block="picker.fromBlock" :to-block="picker.toBlock" :date="picker.date" :current="picker.current"
                   @save="saveTransit" @remove="removeTransit" @close="picker = null" />
  </main>
</template>
