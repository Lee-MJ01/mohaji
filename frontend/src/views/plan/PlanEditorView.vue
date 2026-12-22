<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router';
import L from 'leaflet';
import { plansApi } from '@/api/plans';
import { NO_VIEW } from '@/api/views';
import { attractionsApi } from '@/api/attractions';
import { hotplacesApi } from '@/api/hotplaces';
import { feedsApi } from '@/api/feeds';
import { routesApi } from '@/api/routes';
import { placesApi } from '@/api/places';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { useLeafletMap, textNode } from '@/composables/useLeafletMap';
import { useDebounce } from '@/composables/useDebounce';
import { useRouteLegs } from '@/composables/useRouteLegs';
import { useSplitLayout } from '@/composables/useSplitLayout';
import { clearSnapshot, makeSnapshot, parsePrefill, readSnapshot, restoreSnapshot, writeSnapshot } from '@/utils/guestPlan';
import { handleApiError } from '@/utils/apiError';
import { isAuthReloading } from '@/utils/authSync';
import { readSessionDraft, registerDraftCapturer, removeSessionDraft } from '@/utils/sessionDraft';
import { numIcon, evIcon, pinIcon, stationIcon, homeIcon, parkingIcon } from '@/utils/mapIcons';
import { dayColor } from '@/utils/constants';
import { fmtShort, won } from '@/utils/format';
import { SIDO_CENTER } from '@/utils/sidoCenter';
import {
  DAY_MS, MAX_DAYS, MAX_ITEMS, MAX_REGIONS, WEEK, addDays, allItemsOf, blockKey, buildPlanBody, dayItems,
  daysBetween, daysFromDetail, iso, newUid, placeKey, placeRegionName, prevBlock, resizeDays, spentTotal, toDate, fitDayStarts,
  isCustom, itemFromPlace, samePlace, ORIGIN, RETURN, returnPlace, withEndpoints, linksByUid,
} from '@/utils/plan';
import { ENDPOINT_FIELDS, OpError, PLAN_FIELDS, applyOp } from '@/utils/planOps';
import { blockAnchors, buildLegs, effectiveLeg, estimateMinutes, fmtMinutes, legKm, moveChangeText, parseChoice } from '@/utils/route';
import { buildSchedule, stayOf } from '@/utils/schedule';
import { moveTotals } from '@/utils/moveTotal';
import { locateTransit, needsCoords, transitFareTotal, transitsByBlock } from '@/utils/transit';
import { isCarArrival, parkingMeta, sumNearestParking } from '@/utils/parking';
import { fetchParking, parkingKey } from '@/utils/parkingCache';
import { endpointBlockUids, legFareTotals, planCost, unpricedLinkCount } from '@/utils/planCost';
import { buildPlanContext, pickToAttraction } from '@/utils/planContext';
import PlanDayColumn from '@/components/plan/PlanDayColumn.vue';
import PlanHeader from '@/components/plan/PlanHeader.vue';
import PlanTimeline from '@/components/plan/PlanTimeline.vue';
import AttractionSearchPanel from '@/components/plan/AttractionSearchPanel.vue';
import RoomWishStrip from '@/components/plan/RoomWishStrip.vue';
import TransitPicker from '@/components/plan/TransitPicker.vue';
import SearchDock from '@/components/plan/SearchDock.vue';
import PlacePeek from '@/components/plan/PlacePeek.vue';
import PlanGuide from '@/components/plan/PlanGuide.vue';
import CustomPlaceForm from '@/components/plan/CustomPlaceForm.vue';
import EndpointPicker from '@/components/plan/EndpointPicker.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import AiAssistPanel from '@/components/ai/AiAssistPanel.vue';
import MascotDog from '@/components/common/MascotDog.vue';
import { useCheer } from '@/composables/useMascotMotion';

/**
 * 편집은 모두 op(docs/ROOM_PLAN_OPS.md) 로 한다 : dispatch(op) → applyOp 로 새 상태 → 화면 반영 → 'op' 이벤트.
 * 여행방 공동 편집에서는 감싼 쪽이 'op' 를 서버로 보내고, 다른 사람의 op 는 applyRemoteOp 로 넣는다 (저장·이벤트 없이).
 * 날짜·공개 여부는 op 가 아니다 (방은 날짜를 방이 정하고 계획안은 항상 비공개).
 */
// wishes : 여행방 계획안일 때 방 찜 목록 (검색 패널 위 "방 찜" 줄)
const props = defineProps({ roomSnapshot: { type: Object, default: null }, wishes: { type: Array, default: () => [] } });
const opContext = () => props.roomSnapshot ? { maxDays: 10 } : {};
// cost : 여행방 계획안의 경비 값(시내 교통비·주차비)이 저장된 값과 달라졌을 때 — 감싼 쪽이 서버에 저장한다
const emit = defineEmits(['op', 'cost']);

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
  planId: !props.roomSnapshot && route.params.id ? Number(route.params.id) : null,
  title: '', startDate: '', endDate: '', budget: 0, memo: '', isPublic: false,
  defaultMode: 'TRANSIT', autoWalk: true, dayStart: '09:00',
  /** days[d] = 지역 블록 배열, 블록 = { uid, sidoCode, gugunCode, name, mode, items[] } */
  days: [], curDay: 0,
  /** Day 별 출발 시각 "HH:mm" | null (null = dayStart) */
  dayStarts: [],
  /** 장소를 담을 활성 블록 uid */
  activeUid: null,
  /** 도착 블록 uid → 교통편 (연결 카드) · RETURN → 귀가 교통편 */
  transits: {},
  /** 출발지·귀가지 (로그인만) — 귀가 SAME 출발지로 · PLACE returnTo 로 · NONE 편도 */
  origin: null, returnMode: 'SAME', returnTo: null, returnLegMode: null, returnLegChoice: null,
});
/** 교통편 고르기 모달 { fromBlock, toBlock, date, wantTime, current } */
const picker = ref(null);
const loadError = ref('');
const dirty = ref(false);
const saving = ref(false);
const showRoute = ref(true);
const evOn = ref(false);
const sheetOpen = ref(false);
const titleInvalid = ref(false);
const dateInvalid = ref(false);
/** 주소의 ?sido= 로 새 계획 지도 위치를 정한다 */
const prefillSido = !state.planId && !props.roomSnapshot ? parsePrefill(route.query).sido : null;
const mapEl = ref(null);
const dayListEl = ref(null);
const dayTabsEl = ref(null);
const footEl = ref(null);

const searchOpen = ref(false);
const draggingFrom = ref(null);
const viewport = ref(null);
const mapMoving = ref(false);
let viewportRevision = 0;
let editorMovingMap = false;

const map = useLeafletMap(mapEl);
/** 계획 목록·지도 비율 (계획 크게 · 반반 · 지도 크게 · 경계 끌기) — 폭이 바뀌면 지도 크기를 다시 잰다 */
const plannerEl = ref(null);
const sideEl = ref(null);
const layout = useSplitLayout(plannerEl, sideEl, { onResize: () => map.invalidate() });
const { wide, collapsed } = layout;
/** 계획을 크게 볼 때는 좁아진 지도에 검색 알약만 둔다 */
function setLayout(m) {
  layout.setMode(m);
  if (m === 'plan' && layout.mode.value === 'plan') searchOpen.value = false;
}
let searchLayer = null;
/** 카카오 장소 검색 결과 핀 · 지도에서 찍은 곳 표시 */
let placeLayer = null;
let parkingLayer = null;
let evLayer = null;
let searchResults = [];

/** 바뀜 표시 + 자동 저장 예약 (이미 저장된 계획만 — 새 계획은 처음 한 번 저장을 눌러야 한다) */
const touch = () => {
  if (props.roomSnapshot) return;
  dirty.value = true;
  editSeq += 1;
  if (ready && auth.isLoggedIn && state.planId) autoSave();
};

// ---------------- op 적용 ----------------
/** applyOp 결과를 화면 상태에 넣는다 (계획 값·Day·교통편만 — 날짜·선택 같은 화면 값은 그대로) */
function commit(next) {
  PLAN_FIELDS.forEach((f) => { if (next[f] !== state[f]) state[f] = next[f]; });
  ENDPOINT_FIELDS.forEach((f) => { if (next[f] !== undefined && next[f] !== state[f]) state[f] = next[f]; });
  state.days = next.days;
  state.dayStarts = next.dayStarts;
  state.transits = next.transits;
  if (state.curDay >= state.days.length) state.curDay = Math.max(0, state.days.length - 1);
  if (state.activeUid && !findBlock(state.activeUid)) selectDay(state.curDay);
}
/**
 * 내 편집 하나 : 적용 → 표시 → 'op' 이벤트. 거절(OpError)이면 안내하고 false.
 * op 배열이면 전부 적용되거나 하나도 안 된다 (Day 전체 최적화처럼 한 번에 여러 블록).
 * opts.quiet : 안내 없이 · opts.redraw=false : 지도를 다시 그리지 않음 (입력칸 타이핑)
 */
function dispatch(opOrOps, { quiet = false, redraw: draw = true } = {}) {
  const ops = Array.isArray(opOrOps) ? opOrOps : [opOrOps];
  let next = state;
  try {
    ops.forEach((op) => { next = applyOp(next, op, opContext()); });
  } catch (e) {
    if (!(e instanceof OpError)) throw e;
    if (!quiet) toast.show(e.message, 'err');
    return false;
  }
  if (!ops.length) return true;
  commit(next);
  touch();
  if (draw) redraw(false);
  ops.forEach((op) => emit('op', op));
  return true;
}
/** 다른 사람의 op (여행방) : 적용만 하고 저장 표시·이벤트는 없다. 거절되면 OpError 를 그대로 던진다 (감싼 쪽이 다시 받기) */
function applyRemoteOp(op) {
  commit(applyOp(state, op, opContext()));
  redraw(false);
}
function replaceRoomSnapshot(snap) {
  const days = snap.days.map(blocks => blocks.map(b => ({ ...b, items: b.items.map(it => ({
    ...it, visitTime: it.visitTime?.slice(0,5), legChoice: parseChoice(it.legChoice),
  })) })));
  const transits = Object.fromEntries(Object.entries(snap.transits).map(([uid,t]) =>
    [uid, { ...t, inChoice: parseChoice(t.inChoice), outChoice: parseChoice(t.outChoice) }]));
  state.startDate = snap.startDate;
  state.endDate = addDays(snap.startDate, days.length - 1);
  commit({ ...snap.plan, dayStart: snap.plan.dayStart?.slice(0,5), days, dayStarts: snap.dayStarts, transits });
  const sc = snap.savedCost || {};
  savedExtras = { moveFare: sc.moveFare ?? null, moveFarePublic: sc.moveFarePublic ?? null, parkingCost: sc.parkingCost ?? null };
  syncCost();
  if (state.curDay >= days.length) selectDay(days.length-1);
  if (ready) redraw(false);
}
watch(() => props.roomSnapshot, snap => { if (snap) replaceRoomSnapshot(snap); });
defineExpose({ applyRemoteOp, dispatch });

/** 목록 안 위치(index) → "누구 뒤" uid (드래그 결과를 op 로). 옮기는 대상은 빼고 센다 */
const afterOf = (list, skipUid, index) => {
  const rest = list.filter((x) => x.uid !== skipUid);
  return index > 0 ? rest[Math.min(index, rest.length) - 1].uid : null;
};
const updateItem = (uid, set, opts) => dispatch({ type: 'UPDATE_ITEM', uid, set }, opts);
const setPlan = (set, opts) => dispatch({ type: 'SET_PLAN', set }, opts);
function setHeaderPlan(set, opts) {
  if (setPlan(set, opts) && 'title' in set) titleInvalid.value = false;
}
function setPublic(value) {
  state.isPublic = value;
  touch();
}
const allItems = computed(() => allItemsOf(state.days));
/**
 * 출발지·귀가지를 붙인 Day (plan.withEndpoints) — 연결·구간·일정은 이걸로 계산한다.
 * 화면 블록(state.days)의 연결은 같은 uid 의 연결, 귀가 가짜 블록(RETURN)은 b = -1 로 다룬다
 */
const aug = computed(() => withEndpoints(state.days, state));
const augLinks = computed(() => aug.value.map((bs, d) => bs.map((_, b) => prevBlock(aug.value, d, b))));
const linkMap = computed(() => linksByUid(aug.value));
const NO_LINK = { prev: null, same: false };
const links = computed(() => state.days.map((bs) => bs.map((b) => linkMap.value[b.uid] || NO_LINK)));
/** 귀가 가짜 블록 (귀가지가 마지막 블록과 다른 지역일 때만) · 그 연결 · 그날 */
const returnBlock = computed(() => aug.value.flat().find((b) => b.uid === RETURN) || null);
const returnLink = computed(() => linkMap.value[RETURN] || NO_LINK);
const blockAt = (d, b) => (b < 0 ? returnBlock.value : state.days[d]?.[b]);
const linkAt = (d, b) => (b < 0 ? returnLink.value : links.value[d]?.[b]);
const findBlock = (uid) => state.days.flat().find((b) => b.uid === uid) || null;
const activeBlock = computed(() => findBlock(state.activeUid));
/** 활성 블록 장소들의 가운데 (좌표 있는 곳만) */
const blockCenter = computed(() => {
  const pts = (activeBlock.value?.items || []).filter((it) => it.latitude != null && it.longitude != null);
  if (!pts.length) return null;
  return { lat: pts.reduce((a, it) => a + Number(it.latitude), 0) / pts.length, lng: pts.reduce((a, it) => a + Number(it.longitude), 0) / pts.length };
});
/** 현재 Day 전체 장소들의 가운데 (AI 추천 서랍이 현재 Day 근처를 우선하도록) */
const curDayCenter = computed(() => {
  const items = dayItems(state.days[state.curDay] || []).filter((it) => it.latitude != null && it.longitude != null);
  if (!items.length) return blockCenter.value;
  return {
    lat: items.reduce((a, it) => a + Number(it.latitude), 0) / items.length,
    lng: items.reduce((a, it) => a + Number(it.longitude), 0) / items.length,
  };
});
const curDayRegion = computed(() => {
  const blocks = state.days[state.curDay] || [];
  const active = blocks.find((b) => b.uid === state.activeUid) || blocks[blocks.length - 1] || activeBlock.value;
  return { sidoCode: active?.sidoCode ?? prefillSido ?? null, gugunCode: active?.gugunCode ?? null };
});
const transitFare = computed(() => transitFareTotal(state.transits, augLinks.value, aug.value)); // 출발지 → 첫 블록 · 귀가 교통편 포함
/** 요금이 경비에 빠진 지역 간 이동 (교통편 미선택 · 요금 없는 열차·버스·항공) */
const unpricedLinks = computed(() => unpricedLinkCount(state.transits, augLinks.value, aug.value));

// ---------------- 구간 이동 시간 (블록 안 이웃 장소 사이) ----------------
const routeLegs = useRouteLegs({ onUpdate: () => redraw(false), enabled: () => auth.isLoggedIn }); // 비로그인은 서버 길찾기 없이 직선거리 추정
/** 고른 경로가 있으면 그 값, 아니면 자동 (가장 빠른 경로 · 추정) */
const legRes = (leg) => effectiveLeg(leg, routeLegs);
const optimizingUid = ref(null);
const legs = computed(() => buildLegs(aug.value, state));
/** 블록 uid → { 도착 장소 uid → { leg, res } } (출발지 → 첫 장소 · 마지막 장소 → 귀가지도 같은 블록이면 여기) */
const legsByBlock = computed(() => {
  const out = {};
  aug.value.forEach((bs) => bs.forEach((b) => { out[b.uid] = {}; }));
  const owner = {};
  aug.value.forEach((bs) => bs.forEach((b) => b.items.forEach((it) => { owner[it.uid] = b.uid; })));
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
  for (let d = 0; d < aug.value.length; d++) {
    const b = aug.value[d].findIndex((x) => x.uid === blockUid);
    if (b < 0) continue;
    const prev = augLinks.value[d][b]?.prev;
    const km = prev ? legKm(prev.items[prev.items.length - 1], aug.value[d][b].items[0]) : null;
    return km == null ? 0 : estimateMinutes(km, 'CAR');
  }
  return 0;
}
const schedule = computed(() => buildSchedule(aug.value, {
  dayStart: state.dayStart, dayStarts: state.dayStarts, links: augLinks.value, transits: state.transits,
  dates: state.startDate ? state.days.map((_, d) => addDays(state.startDate, d)) : null, // 밤을 넘기는 교통편
  legMinutes: (uid) => innerMinutes.value[uid] ?? null,
  access: (uid) => ({ in: accessByBlock.value[uid]?.in?.res.minutes ?? null, out: accessByBlock.value[uid]?.out?.res.minutes ?? null }),
  gapMinutes,
}));
/** Day 칸에 그릴 출발·귀가 줄 { d, name, addr, time, leg?, block?, link? } */
const originRow = computed(() => {
  if (!state.origin) return null;
  const d = aug.value.findIndex((bs) => bs.some((b) => b.items.some((it) => it.uid === '@origin')));
  if (d < 0) return null;
  return { d, name: state.origin.name, addr: state.origin.addr, time: schedule.value.items['@origin']?.depart ?? null };
});
const returnRow = computed(() => {
  const p = returnPlace(state);
  if (!p) return null;
  const d = aug.value.findIndex((bs) => bs.some((b) => b.items.some((it) => it.uid === '@return')));
  if (d < 0) return null;
  const owner = aug.value[d].find((b) => b.items.some((it) => it.uid === '@return'));
  return {
    d, name: p.name, addr: p.addr, time: schedule.value.items['@return']?.arrive ?? null,
    leg: owner.uid === RETURN ? null : legsByBlock.value[owner.uid]?.['@return'] || null,
    block: returnBlock.value, link: returnLink.value,
  };
});
/** 시내 이동 요금 (대중교통 요금 · 자동차 통행료) : all = 전체, open = 출발지·귀가지 구간 뺀 값 (공개 목록용 저장 값) */
const legFares = computed(() => legFareTotals(legs.value, legRes, endpointBlockUids(aug.value, augLinks.value)));
/** 하단 이동 합계 : 시내 구간 + 도시 간 교통편 탑승 시간 (utils/moveTotal), 직선 km 도 같은 구간 */
const moveTotal = computed(() => moveTotals({
  legs: legs.value, resOf: legRes, days: aug.value, links: augLinks.value, transits: state.transits, gapMinutes,
}));
const moveTitle = computed(() => [
  `시내 ${fmtMinutes(moveTotal.value.localMinutes)} + 도시 간 ${fmtMinutes(moveTotal.value.intercityMinutes)} (탑승 시간, 역 대기 제외)`,
  routeLegs.live.value === false ? '길찾기 정보를 받지 못해 직선거리로 어림잡았어요' : '교통편을 안 고른 지역 사이는 자동차 추정',
  'km 는 같은 구간의 직선거리 합계',
].join('\n'));
/** 예상 총 교통비 (1인) = 도시 간 교통편 + 시내 이동 요금 */
const fareTotal = computed(() => transitFare.value + legFares.value.all);
/** 불러온 장소별 주변 주차장 결과 (저장하지 않는 화면 계산값) */
const parkingByUid = reactive({});
function onParkingLoaded({ uid, live, items }) {
  parkingByUid[uid] = { live, items };
}
/** 불러온 관광지별 영업시간·휴무일·브레이크타임 캐시 (F4·D6 : 실패·미지원이면 조용히 생략) */
const hoursByNo = reactive({});
const fetchedHoursNos = new Set();
async function loadMissingHours() {
  if (typeof attractionsApi.hoursBatch !== 'function') return;
  const missing = [...new Set(allItems.value.map((it) => Number(it.attractionNo)).filter((n) => n > 0 && !fetchedHoursNos.has(n)))];
  if (!missing.length) return;
  missing.forEach((n) => fetchedHoursNos.add(n));
  try {
    const res = await attractionsApi.hoursBatch(missing);
    const mapData = res?.items || {};
    Object.entries(mapData).forEach(([k, v]) => {
      if (v) hoursByNo[Number(k)] = v;
    });
  } catch { /* 키 없음·일시 오류는 경고 없이 조용히 넘어간다 */ }
}
const scheduleHoursFetch = useDebounce(loadMissingHours, 200);
watch(() => allItems.value.map((it) => it.attractionNo || 0).filter(Boolean).sort((a, b) => a - b).join(','), () => {
  scheduleHoursFetch();
});
const carStopUids = computed(() => {
  const uids = [];
  state.days.forEach((blocks, d) => blocks.forEach((blk, b) => {
    const blkLegs = legsByBlock.value[blk.uid] || {};
    const blkAccess = accessByBlock.value[blk.uid] || {};
    const blkLink = links.value[d]?.[b] || NO_LINK;
    const blkTransit = state.transits[blk.uid] || null;
    blk.items.forEach((it, i) => {
      if (isCarArrival(it, i, {
        legs: blkLegs, access: blkAccess, link: blkLink, transit: blkTransit,
        blockMode: blk.mode, defaultMode: state.defaultMode,
      })) uids.push(it.uid);
    });
  }));
  return uids;
});
const parkingTotal = computed(() => sumNearestParking(carStopUids.value, parkingByUid));
/** 경비 (1인 기준) = 장소 비용 + 도시 간 교통비 + 시내 교통비 + 주차비(추정) — 보기 화면·목록과 같은 규칙 (utils/planCost) */
const cost = computed(() => planCost({
  places: spentTotal(state.days), intercity: transitFare.value, local: legFares.value.all, parking: parkingTotal.value.sum,
}));

// 자동차로 도착하는 장소의 주변 주차장을 미리 불러와 경비에 넣는다 (펼치지 않아도). 결과는 StopParking 과 같은 캐시
const carStops = computed(() => {
  const set = new Set(carStopUids.value);
  const out = [];
  state.days.forEach((blocks) => blocks.forEach((blk) => blk.items.forEach((it, i) => {
    if (!set.has(it.uid)) return;
    const stay = schedule.value.items[it.uid]?.stay ?? stayOf(it, i === blk.items.length - 1);
    out.push({ it, key: parkingKey(it, stay), stay });
  })));
  return out;
});
let parkingRun = 0;
const loadParkingEstimates = useDebounce(async () => {
  if (!auth.isLoggedIn) return;
  const run = ++parkingRun;
  const todo = carStops.value.filter((s) => parkingByUid[s.it.uid]?.key !== s.key);
  for (const s of todo) { // 하나씩 (주차장 조회가 몰리지 않게)
    if (run !== parkingRun) return; // 그 사이 일정이 바뀌었다
    try {
      const r = await fetchParking(s.it, s.stay);
      if (run === parkingRun) parkingByUid[s.it.uid] = { live: r.live, items: r.items, key: s.key };
    } catch { /* 주차 정보는 덧붙이는 값 — 실패하면 경비에서 빠진다 */ }
  }
}, 800);
watch(() => carStops.value.map((s) => `${s.it.uid}@${s.key}`).join(';'), () => loadParkingEstimates());
/** 지도에 주차장 🅿 핀 표시 (첫 번째 곳은 펼칠 때, 선택한 곳은 강조·이동) */
function focusParking(payload) {
  if (!parkingLayer) return;
  parkingLayer.clearLayers();
  const lot = payload?.lot;
  if (!lot || lot.lat == null || lot.lng == null) return;
  const active = !!payload.active;
  const tip = document.createElement('span');
  tip.textContent = `${lot.name} · ${parkingMeta(lot, payload.stay)}`;
  L.marker([lot.lat, lot.lng], { icon: parkingIcon(active), zIndexOffset: active ? 450 : 350 })
    .bindTooltip(tip)
    .addTo(parkingLayer);
  if (active) moveMap(() => searchMap?.flyTo([lot.lat, lot.lng], 16, { duration: 0.5 }));
}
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
  // 출발지·귀가지도 함께 (🏠 핀, 번호는 담은 장소만)
  aug.value.forEach((blocks, d) => {
    let n = 0;
    dayItems(blocks).forEach((it) => {
      if (!it.latitude || !it.longitude) return;
      const p = [it.latitude, it.longitude];
      bounds.push(p);
      const tip = document.createElement('span');
      tip.textContent = it.endpoint ? `${it.endpoint === ORIGIN ? '출발' : '귀가'} · ${it.title}` : it.title;
      map.addMarker(p, it.endpoint ? homeIcon(dayColor(d)) : numIcon(++n, dayColor(d), isCustom(it)), { tooltip: tip });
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
  if (fit) moveMap(() => map.fitTo(bounds, { padding: [60, 60], maxZoom: 14 }));
}
const redraw = (fit = false) => map.whenReady(() => drawRoute(fit));

// 장소 정보를 보거나 결과에 맞춰 지도를 옮길 때는 검색 창을 그대로 둔다
function moveMap(move) {
  editorMovingMap = true;
  try { move(); } finally { editorMovingMap = false; }
}
function publishViewport() {
  if (!searchMap) return;
  const bounds = searchMap.getBounds();
  const { lat, lng } = searchMap.getCenter();
  viewport.value = {
    center: { lat, lng },
    bounds: {
      minLat: Math.max(-90, bounds.getSouth()), maxLat: Math.min(90, bounds.getNorth()),
      minLng: Math.max(-180, bounds.getWest()), maxLng: Math.min(180, bounds.getEast()),
    },
    revision: viewportRevision,
  };
  mapMoving.value = false;
}
const publishAfterMove = useDebounce(publishViewport, 300);
let searchMap = null;
function markMapMoving() {
  if (editorMovingMap) return;
  publishAfterMove.cancel();
  if (!mapMoving.value) viewportRevision += 1;
  mapMoving.value = true;
  searchOpen.value = false;
  peek.value = null;
}
function onMapMoveEnd() {
  publishAfterMove();
  reloadEv();
}
function showRegion(sido, point) {
  const center = point ? [point.lat, point.lng] : SIDO_CENTER[sido];
  if (!center || !searchMap) return false;
  moveMap(() => searchMap.setView(center, sido > 8 ? 9 : 10, { animate: false }));
  return true;
}
watch(() => activeBlock.value?.uid, () => {
  if (!ready || !activeBlock.value) return;
  const point = blockCenter.value;
  if (point && searchMap?.getBounds().contains([point.lat, point.lng])) return;
  markMapMoving();
  showRegion(activeBlock.value.sidoCode, point);
  publishAfterMove();
}, { flush: 'sync' });

function drawSearchPins(highlightNo = null) {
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
    info.addEventListener('click', () => { peek.value = a; searchOpen.value = true; map.getMap().closePopup(); });
    box.appendChild(btn);
    box.appendChild(info);
    const active = highlightNo != null && Number(a.no) === Number(highlightNo);
    // 여행지 찾기 화면과 같은 유형별 핀 (담은 장소는 번호 원이라 구분된다)
    L.marker([a.latitude, a.longitude], { icon: pinIcon(a.contentTypeId, active), zIndexOffset: active ? 500 : 0 })
      .bindPopup(box).addTo(searchLayer);
  });
}

function onResults(list, { fit = false } = {}) {
  searchResults = list;
  drawSearchPins();
  if (fit) {
    const pts = list.filter((a) => a.latitude && a.longitude).map((a) => [a.latitude, a.longitude]);
    moveMap(() => map.fitTo(pts, { padding: [60, 60], maxZoom: 14 }));
  }
}

// ---------------- 화면 속 AI 추천 (R18) ----------------
const excludeNos = computed(() => allItems.value.map((it) => it.attractionNo).filter((n) => n != null));
const aiContext = computed(() => ({
  sidoCode: curDayRegion.value.sidoCode,
  gugunCode: curDayRegion.value.gugunCode,
  bounds: curDayCenter.value ? null : (viewport.value?.bounds ?? null),
  near: curDayCenter.value ?? viewport.value?.center ?? null,
  excludeNos: excludeNos.value,
  contextNote: buildPlanContext(state, state.curDay),
}));
const aiChips = computed(() => {
  const n = state.curDay + 1;
  return [`${n}일차 점심 먹을 곳`, `${n}일차 저녁·야경`, '비 오면 갈 실내', '숙소 추천', '근처 카페'];
});
function onAiResults(items) {
  const list = (items || []).map((p) => pickToAttraction(p, activeBlock.value?.sidoCode));
  onResults(list, { fit: false });
}
function addAiPlace(item) {
  addPlace(pickToAttraction(item, activeBlock.value?.sidoCode));
}
function focusAiPlace(item) {
  const a = pickToAttraction(item, activeBlock.value?.sidoCode);
  drawSearchPins(a.no);
  focusPlace(a);
}
/** 검색 결과에서 연 장소 정보 패널 (같은 장소를 다시 누르면 닫는다) */
const peek = ref(null);
/** 넓은 화면(1101px~)이면 장소 정보를 검색 서랍 안에, 좁으면 아래 시트로 (PlacePeek 의 미디어 쿼리와 같은 기준) */
const wideMq = typeof window !== 'undefined' && window.matchMedia ? window.matchMedia('(min-width: 1101px)') : null;
const wideScreen = ref(wideMq ? wideMq.matches : true);
const onWideChange = (e) => { wideScreen.value = e.matches; };
wideMq?.addEventListener?.('change', onWideChange);
onBeforeUnmount(() => wideMq?.removeEventListener?.('change', onWideChange));
function focusPlace(a) {
  if (peek.value?.no === a.no) { peek.value = null; return; }
  peek.value = a;
  searchOpen.value = true; // 정보를 닫으면 보던 검색 결과로 돌아간다
  if (a.latitude) moveMap(() => searchMap?.flyTo([a.latitude, a.longitude], 15, { duration: 0.6 }));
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
// ---------------- 직접 고른 위치 (카카오 장소 검색 · 지도 찍기, 로그인만) ----------------
const kindLabel = (k) => (k === 'HOTEL' ? '🏨 숙소로' : '📍');
function placeButton(text, onClick, extra = '') {
  const b = document.createElement('button');
  b.type = 'button';
  b.className = `btn btn-sm ${extra}`.trim();
  b.textContent = text;
  b.addEventListener('click', onClick);
  return b;
}
/** 카카오 검색 결과 핀 : 유형 핀(숙소면 숙박 모양) + 담기 버튼 */
function onPlaces(list) {
  if (!placeLayer) return;
  placeLayer.clearLayers();
  list.forEach((p) => {
    const box = textNode([p.name, p.addr || '']);
    box.appendChild(placeButton(`${kindLabel(p.kind)} 담기`, () => { addCustom(p, p.kind); map.getMap().closePopup(); }, 'btn-yellow'));
    L.marker([p.lat, p.lng], { icon: pinIcon(p.kind === 'HOTEL' ? 32 : 0) }).bindPopup(box).addTo(placeLayer);
  });
}
function focusKakao(p) {
  if (!wideScreen.value) searchOpen.value = false; // 아래 시트를 닫아 지도에 선택한 핀이 보이게 한다
  moveMap(() => searchMap?.flyTo([p.lat, p.lng], 16, { duration: 0.6 }));
}

/** 직접 고른 위치 담기 (카카오 결과·지도 찍기) — 지역 블록 고르기는 관광지와 같다 */
async function addCustom(r, kind) {
  if (allItems.value.length >= MAX_ITEMS) { toast.show('장소는 100개까지 담을 수 있어요', 'err'); return; }
  const item = withUid(itemFromPlace(r, kind));
  if (dayItems(state.days[state.curDay]).some((it) => samePlace(it, item))) { toast.show('이미 담긴 장소예요', 'err'); return; }
  const blk = await targetBlock(item);
  if (!blk) return;
  if (!dispatch({ type: 'ADD_ITEM', item, to: blk.to })) return;
  state.activeUid = blk.uid;
  toast.show(`Day ${state.curDay + 1} · ${blk.name} 에 ${item.place.kind === 'HOTEL' ? '숙소로 ' : ''}담았어요`, 'ok');
  nextTick(() => scrollToStop(blk.uid));
}

/** 지도 찍기 : 켜면 다음 클릭 한 번을 위치로 받는다 (Esc·다시 누르면 끔) */
const picking = ref(false);
const pickForm = ref(null);
const pickBusy = ref(false);
function onPickKey(e) { if (e.key === 'Escape') stopPick(); }
function stopPick() {
  if (!picking.value) return;
  pickTarget = null;
  picking.value = false;
  map.getMap().off('click', onPick);
  window.removeEventListener('keydown', onPickKey);
}
function togglePick() {
  if (!auth.isLoggedIn) { toast.show('로그인하면 지도에서 찍어 담을 수 있어요'); return; }
  if (picking.value) { stopPick(); return; }
  picking.value = true;
  map.getMap().on('click', onPick);
  window.addEventListener('keydown', onPickKey);
  toast.show('지도에서 담을 곳을 눌러 주세요 (Esc 로 취소)');
}
async function onPick(e) {
  stopPick();
  const { lat, lng } = e.latlng;
  placeLayer?.clearLayers();
  L.marker([lat, lng], { icon: pinIcon(0, true) }).addTo(placeLayer);
  pickBusy.value = true;
  const target = pickTarget;
  pickTarget = null;
  try {
    const r = await placesApi.reverse(lat, lng);
    if (target) { endpoint.value = { which: target, candidate: r }; placeLayer?.clearLayers(); } // 출발지·귀가지 고르기로 돌아간다
    else pickForm.value = r;
  } catch (err) {
    placeLayer?.clearLayers();
    toast.show(err.message || '이 위치는 넣을 수 없어요', 'err');
  } finally {
    pickBusy.value = false;
  }
}
function closePick() { pickForm.value = null; placeLayer?.clearLayers(); }
async function addPicked(p, kind) {
  pickForm.value = null;
  await addCustom(p, kind);
  placeLayer?.clearLayers();
}
onBeforeUnmount(stopPick);

// ---------------- 출발지·귀가지 (로그인만 — 카카오 검색·지도 찍기) ----------------
/** 고르기 창 { which: 'ORIGIN' | 'RETURN', candidate?: 지도에서 찍은 곳 } */
const endpoint = ref(null);
/** 지도 찍기를 출발지·귀가지 고르기로 쓰는 중이면 그 대상 */
let pickTarget = null;
function openEndpoint(which) {
  if (!auth.isLoggedIn) { toast.show('로그인하면 출발지·귀가지를 정할 수 있어요'); return; }
  endpoint.value = { which };
}
function pickEndpointOnMap() {
  const { which } = endpoint.value;
  endpoint.value = null;
  if (picking.value) stopPick();
  picking.value = true;
  pickTarget = which;
  map.getMap().on('click', onPick);
  window.addEventListener('keydown', onPickKey);
  toast.show(`지도에서 ${which === ORIGIN ? '출발지' : '귀가지'}를 눌러 주세요 (Esc 로 취소)`);
}
function saveEndpoint(place) {
  const { which } = endpoint.value;
  endpoint.value = null;
  const op = which === ORIGIN ? { type: 'SET_ENDPOINT', which, place } : { type: 'SET_ENDPOINT', which, mode: 'PLACE', place };
  if (!dispatch(op)) return;
  redraw(true); // 🏠 핀까지 보이게
  toast.show(`${which === ORIGIN ? '출발지' : '귀가지'}를 정했어요 · ${place.name}`, 'ok');
}
function clearOrigin() {
  endpoint.value = null;
  dispatch({ type: 'SET_ENDPOINT', which: ORIGIN, place: null });
}
/** 귀가 방식 바꾸기 — 다른 곳은 귀가지를 고른 뒤에 바뀐다 */
function setReturnMode(mode, el) {
  if (mode === 'PLACE' && !state.returnTo) {
    if (el) el.value = state.returnMode;
    openEndpoint(RETURN);
    return;
  }
  dispatch({ type: 'SET_ENDPOINT', which: RETURN, mode, place: mode === 'PLACE' ? state.returnTo : null });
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
  state.dayStarts = fitDayStarts(state.dayStarts, n);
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
  const target = state.days[toDay];
  if (!blk || !target) return;
  const afterBlockUid = afterOf(target, blk.uid, newIndex ?? target.length);
  if (dispatch({ type: 'MOVE_BLOCK', blockUid: blk.uid, dayNo: toDay + 1, afterBlockUid }) && fromDay !== toDay) {
    const index = state.days[toDay].findIndex((block) => block.uid === blk.uid);
    if (index >= 0) activate(toDay, index);
    else selectDay(toDay);
  }
}
function removeStop(d, b, i) {
  const blk = state.days[d]?.[b];
  const it = blk?.items[i];
  if (!it) return;
  const savedItem = { ...it, place: it.place ? { ...it.place } : it.place };
  const afterUid = i > 0 ? blk.items[i - 1].uid : null;
  const afterBlockUid = b > 0 ? state.days[d][b - 1].uid : null;
  const savedBlock = { uid: blk.uid, dayNo: d + 1, afterBlockUid, mode: blk.mode || null };
  const savedTransit = state.transits[blk.uid] ? { ...state.transits[blk.uid] } : null;

  if (!dispatch({ type: 'REMOVE_ITEM', uid: it.uid })) return; // 빈 블록 정리·이웃 같은 지역 합치기는 applyOp 가

  toast.show(`'${it.title}'을(를) 뺐어요`, '', {
    label: '실행 취소',
    ms: 5000,
    run: () => {
      const existing = findBlock(savedBlock.uid);
      let ok = false;
      if (existing) {
        const prevUid = afterUid && existing.items.some((x) => x.uid === afterUid) ? afterUid : null;
        ok = dispatch({ type: 'ADD_ITEM', item: savedItem, to: { blockUid: existing.uid, afterUid: prevUid } });
      } else {
        const targetDay = Math.min(d, state.days.length - 1);
        const dayBlocks = state.days[targetDay] || [];
        const prevBlkUid = savedBlock.afterBlockUid && dayBlocks.some((x) => x.uid === savedBlock.afterBlockUid)
          ? savedBlock.afterBlockUid : null;
        ok = dispatch({
          type: 'ADD_ITEM',
          item: savedItem,
          to: { newBlock: { uid: savedBlock.uid, dayNo: targetDay + 1, afterBlockUid: prevBlkUid, mode: savedBlock.mode } },
        });
        if (ok && savedTransit && findBlock(savedBlock.uid)) {
          dispatch({ type: 'SET_TRANSIT', toBlockUid: savedBlock.uid, transit: savedTransit }, { quiet: true });
        }
      }
      if (ok) toast.show(`'${savedItem.title}'을(를) 다시 넣었어요`, 'ok');
    },
  });
}

function addDay() {
  if (props.roomSnapshot) {
    dispatch({ type: 'ADD_DAY' });
    return;
  }
  if (state.days.length >= MAX_DAYS) {
    toast.show('여행 기간은 30일까지예요', 'err');
    return;
  }
  onDates('end', addDays(state.endDate, 1));
  selectDay(state.days.length - 1);
  toast.show(`Day ${state.days.length}을(를) 추가했어요`, 'ok');
}

async function removeDay() {
  if (props.roomSnapshot) {
    dispatch({ type: 'REMOVE_DAY', dayNo: state.curDay + 1 });
    return;
  }
  if (state.days.length <= 1) {
    toast.show('최소 하루는 남겨 두어야 해요', 'err');
    return;
  }
  const d = state.curDay;
  const count = dayItems(state.days[d] || []).length;
  if (count > 0) {
    const ok = await confirm.ask({
      title: `Day ${d + 1}을(를) 삭제할까요?`,
      message: `이 날에 담긴 장소 ${count}곳도 함께 빠져요.`,
      okText: '삭제',
      danger: true,
    });
    if (!ok) return;
  }
  const nextDays = state.days.filter((_, idx) => idx !== d);
  const nextStarts = state.dayStarts.filter((_, idx) => idx !== d);
  state.days = nextDays;
  state.dayStarts = fitDayStarts(nextStarts, nextDays.length);
  state.endDate = addDays(state.startDate, nextDays.length - 1);
  selectDay(Math.min(d, nextDays.length - 1));
  touch();
  redraw(false);
  toast.show(`Day ${d + 1}을(를) 삭제했어요`);
}
/** 연결 카드 → 교통편 고르기 (b = -1 이면 귀가) */
function openTransit(d, b) {
  const block = blockAt(d, b);
  const prev = linkAt(d, b)?.prev;
  if (!block || !prev) return;
  if (!prev.items.length || !block.items.length) { toast.show('장소가 담긴 블록 사이에서 고를 수 있어요', 'err'); return; }
  picker.value = {
    fromBlock: prev,
    toBlock: block,
    date: addDays(state.startDate, d),
    wantTime: wantTimeFor(d, prev),
    current: state.transits[block.uid] || null,
  };
}
/** 교통편 원하는 출발 시각 기본값 : 같은 날 앞 블록 마지막 장소 예상 출발 시각 → 그날 하루 시작 → 09:00 */
function wantTimeFor(d, prev) {
  const sameDay = prev && !prev.endpoint && aug.value[d]?.some((blk) => blk.uid === prev.uid);
  if (sameDay) {
    const last = prev.items[prev.items.length - 1];
    const depart = last ? schedule.value.items[last.uid]?.depart : null;
    if (Number.isFinite(depart)) {
      const m = ((Math.round(depart) % 1440) + 1440) % 1440;
      return `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
    }
  }
  return state.dayStarts[d] || state.dayStart || '09:00';
}
/** 좌표 없는 교통편의 역·공항 위치를 다시 찾는다 (찾으면 다음 저장 때 함께 저장) */
async function relocate(d, b, quiet = false) {
  const block = blockAt(d, b);
  if (!block) return;
  const t = state.transits[block.uid];
  const prev = linkAt(d, b)?.prev;
  if (!auth.isLoggedIn || !needsCoords(t) || !prev) return; // 비로그인은 역 위치를 서버에 묻지 않는다
  const next = await locateTransit(t, prev, block);
  if (needsCoords(next)) { if (!quiet) toast.show('위치를 아직 못 찾았어요. 잠시 뒤 다시 시도해 주세요', 'err'); return; }
  // 찾는 사이 교통편이 바뀌었으면(다시 고름·삭제) 덮어쓰지 않는다
  if (state.transits[block.uid] !== t) return;
  if (dispatch({ type: 'SET_TRANSIT', toBlockUid: block.uid, transit: next }, { quiet }) && !quiet) toast.show('역 위치를 찾아 가는 시간을 넣었어요', 'ok');
}
function relocateAll() {
  state.days.forEach((bs, d) => bs.forEach((blk, b) => { if (needsCoords(state.transits[blk.uid])) relocate(d, b, true); }));
  if (returnRow.value && needsCoords(state.transits[RETURN])) relocate(returnRow.value.d, -1, true);
}

/** 이동 방법 고르기 : target = { kind: 'inner', i } | { kind: 'in' | 'out' }, choice = null 이면 자동 */
function chooseRoute(d, b, target, choice) {
  const block = blockAt(d, b);
  if (!block) return;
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
/** 마지막 장소 → 귀가지(같은 지역) 이동 방법 : choice = null 이면 자동 */
function chooseReturnRoute(choice) {
  if (dispatch({ type: 'SET_RETURN_LEG', legMode: choice ? choice.mode : null, legChoice: choice }))
    toast.show(choice ? '돌아가는 길을 바꿨어요' : '가장 빠른 경로(자동)로 돌렸어요', 'ok');
}
/** 패널에서 마우스를 올린 후보 경로를 지도에 진하게 */
let previewLayer = null;
function previewRoute(path) {
  if (!previewLayer) return;
  previewLayer.clearLayers();
  if (path?.length > 1) {
    L.polyline(path, { color: '#102E59', weight: 8, opacity: 0.45 }).addTo(previewLayer);
    moveMap(() => map.fitTo(path, { padding: [80, 80], maxZoom: 15 }));
  }
}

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
function setLegMode(d, b, i, mode) {
  const it = state.days[d][b].items[i];
  const next = mode || null;
  const clearChoice = it.legChoice && (!next || it.legChoice.mode !== next);
  updateItem(it.uid, clearChoice ? { legMode: next, legChoice: null } : { legMode: next });
}
function togglePin(d, b, i) { const it = state.days[d][b].items[i]; updateItem(it.uid, { pinned: !it.pinned }, { redraw: false }); }
/** 목록 / 시간표 보기 — 이 기기에 기억 */
const VIEW_KEY = 'enjoytrip.plan.view';
const viewMode = ref((() => { try { return localStorage.getItem(VIEW_KEY) === 'timeline' ? 'timeline' : 'list'; } catch { return 'list'; } })());
/** 화면 비율 선택지 : fill = 아이콘에서 계획 칸 너비 (전체 18.5) */
const RATIO_OPTIONS = [
  { id: 'plan', fill: 13, title: '계획 크게 (Day 를 나란히)' },
  { id: 'half', fill: 9.25, title: '반반' },
  { id: 'map', fill: 3.5, title: '지도 크게 (계획 접기)' },
];
const VIEW_OPTIONS = [
  { id: 'list', icon: '☰', title: '목록 보기 (순서 바꾸기·교통편)' },
  { id: 'timeline', icon: '🕒', title: '시간표 보기 (끌어서 도착 시각·체류 시간)' },
];
function setView(v) {
  viewMode.value = v;
  if (sideEl.value) sideEl.value.scrollLeft = 0;
  try { localStorage.setItem(VIEW_KEY, v); } catch { /* 저장 못 해도 동작 */ }
}
/** 시간표에서 장소를 누르면 그 블록을 활성 블록으로 (검색해 담을 곳) */
function selectItem(uid) {
  state.days.forEach((bs, d) => bs.forEach((b) => { if (b.items.some((it) => it.uid === uid)) { state.curDay = d; state.activeUid = b.uid; } }));
}
/** Day 출발 시각 (비우면 계획의 하루 시작) */
function setDayStart(d, v) { dispatch({ type: 'SET_DAY_START', dayNo: d + 1, start: v || null }, { redraw: false }); }
/** 장소 칸 입력 (머무는 분·비용·메모·도착 고정) — 타이핑 중엔 지도를 다시 그리지 않는다 */
function setItem(uid, set) { updateItem(uid, set, { redraw: 'placeName' in set }); } // 이름을 바꾸면 지도 핀 이름도

const legsKey = (ls) => ls.map((l) => l.key).join('|');
/** 순서를 바꾸기 전후의 이동 시간 차이 문구 : 화면 합계와 같은 길찾기 값으로 (늦으면 추정값). 기다리는 사이 일정이 또 바뀌면 빈 문자열 */
async function moveChange(beforeLegs) {
  const afterLegs = legs.value;
  await routeLegs.settled(afterLegs.filter((l) => !l.choice));
  if (legsKey(legs.value) !== legsKey(afterLegs)) return '';
  return ` · ${moveChangeText(beforeLegs.map(legRes), afterLegs.map(legRes))}`;
}
/** 최적화 직후의 순서 그대로일 때만 되돌린다 (그 사이 다른 사람이 바꾼 순서를 덮지 않게) */
const sameOrder = (blockUid, order) => findBlock(blockUid)?.items.map((it) => it.uid).join('|') === order.join('|');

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
    const beforeLegs = legs.value;
    const after = r.order.map((i) => before[i]);
    if (!reorder(after, '계산하는 사이 장소가 바뀌었어요. 다시 눌러 주세요')) return;
    toast.show(`순서를 바꿨어요${await moveChange(beforeLegs)}`, 'ok', {
      label: '되돌리기',
      run: () => {
        if (!sameOrder(blockUid, after)) { toast.show('그 사이 장소가 바뀌어 되돌릴 수 없어요', 'err'); return; }
        reorder(before, '그 사이 장소가 바뀌어 되돌릴 수 없어요');
      },
    });
  } catch (e) {
    handleApiError(e);
  } finally {
    optimizingUid.value = null;
  }
}

/**
 * Day 전체 순서 최적화 : 그날 블록을 앞에서부터 차례로, 블록 앞뒤 위치(도착역·앞 블록 마지막 장소·전날 숙소 / 다음 출발역·다음 블록 첫 장소)를
 * 넣어 최적화한다. 앞 블록 결과가 다음 블록의 출발점이 된다. 블록 순서(지역 순서)와 교통편은 그대로 —
 * 지역 순서는 고른 교통편 시각과 묶여 있어 바꾸지 않는다. 결과는 블록마다 REORDER_BLOCK, 한꺼번에 반영·되돌리기
 */
const optimizingDay = ref(null);
/** Day 최적화의 여행 처음·끝 기준 : 출발지 · 귀가 교통편 출발역(모르면 null) 또는 귀가지 */
function optimizeEnds() {
  const ll = (p) => (p ? { lat: p.lat, lng: p.lng } : null);
  const out = { origin: ll(state.origin) };
  const ret = returnPlace(state);
  if (ret) {
    const rt = returnBlock.value ? state.transits[RETURN] : null;
    out.ret = rt ? (rt.fromLat != null ? { lat: rt.fromLat, lng: rt.fromLng } : null) : ll(ret);
  }
  return out;
}
async function optimizeDay(d) {
  if (!auth.isLoggedIn || optimizingDay.value != null) return;
  optimizingDay.value = d;
  const before = state.days[d].map((b) => ({ blockUid: b.uid, order: b.items.map((it) => it.uid) }));
  let work = { days: state.days, transits: state.transits }; // 앞 블록 결과를 반영해 가며 앞뒤 위치를 계산
  const ops = [];
  try {
    for (let b = 0; b < work.days[d].length; b++) {
      const blk = work.days[d][b];
      const anchors = blockAnchors(work.days, d, b, work.transits, optimizeEnds());
      if (blk.items.length < (anchors.start ? 2 : 3)) continue; // 옮길 수 있는 장소가 없다
      const r = await routesApi.optimize(blk, state, anchors);
      if (r.order.every((v, i) => v === i)) continue;
      const op = { type: 'REORDER_BLOCK', blockUid: blk.uid, order: r.order.map((i) => blk.items[i].uid) };
      work = applyOp(work, op, opContext());
      ops.push(op);
    }
    if (!ops.length) { toast.show(`Day ${d + 1} 은(는) 이미 가장 빠른 순서예요`, 'ok'); return; }
    const beforeLegs = legs.value;
    if (!dispatch(ops, { quiet: true })) { toast.show('계산하는 사이 장소가 바뀌었어요. 다시 눌러 주세요', 'err'); return; }
    const undo = before.filter((x) => ops.some((op) => op.blockUid === x.blockUid)).map((x) => ({ type: 'REORDER_BLOCK', ...x }));
    toast.show(`Day ${d + 1} 순서를 바꿨어요 (블록 ${ops.length}개)${await moveChange(beforeLegs)}`, 'ok', {
      label: '되돌리기',
      run: () => { if (!ops.every((op) => sameOrder(op.blockUid, op.order)) || !dispatch(undo, { quiet: true })) toast.show('그 사이 장소가 바뀌어 되돌릴 수 없어요', 'err'); },
    });
  } catch (e) {
    if (e instanceof OpError) toast.show('계산하는 사이 장소가 바뀌었어요. 다시 눌러 주세요', 'err');
    else handleApiError(e);
  } finally {
    optimizingDay.value = null;
  }
}
function activate(d, b) { if (b < 0) return; state.curDay = d; state.activeUid = state.days[d][b].uid; }
function selectDay(d) {
  state.curDay = d;
  const day = state.days[d] || [];
  state.activeUid = day.length ? day[day.length - 1].uid : null;
}
function goDay(d) {
  selectDay(d);
  // 시간표 모드에는 숨겨 둔 Day 목록도 있으므로 지금 보이는 칸을 고른다
  const selector = viewMode.value === 'timeline' ? '.tl-col' : '.day-block';
  const target = dayListEl.value?.querySelector(`${selector}[data-day-block="${d}"]`);
  if (!target || !sideEl.value || !dayTabsEl.value) return;
  const rect = target.getBoundingClientRect();
  if (viewMode.value === 'list' && getComputedStyle(dayListEl.value).display === 'grid') {
    dayListEl.value.scrollLeft += rect.left - dayListEl.value.getBoundingClientRect().left;
    return;
  }
  const side = sideEl.value;
  const tabs = dayTabsEl.value.getBoundingClientRect();
  const frame = side.getBoundingClientRect();
  const inset = parseFloat(getComputedStyle(dayTabsEl.value).top) || 0;
  side.scrollTop += rect.top - frame.top - tabs.height - inset;
  if (viewMode.value === 'timeline') side.scrollLeft += rect.left - frame.left - 50; // 왼쪽 시간 눈금 너비
}
function scrollToStop(uid) {
  if (viewMode.value !== 'list') return;
  const target = dayListEl.value?.querySelector(`[data-b-uid="${uid}"] .stops`)?.lastElementChild;
  if (!target || !sideEl.value || !dayTabsEl.value || !footEl.value) return;
  const rect = target.getBoundingClientRect();
  const column = getComputedStyle(dayListEl.value).display === 'grid' ? target.closest('.day-block') : null;
  const scroller = column || sideEl.value;
  const top = column ? column.getBoundingClientRect().top : dayTabsEl.value.getBoundingClientRect().bottom;
  const bottom = column ? column.getBoundingClientRect().bottom : footEl.value.getBoundingClientRect().top;
  if (rect.top < top) scroller.scrollTop += rect.top - top;
  else if (rect.bottom > bottom) scroller.scrollTop += rect.bottom - bottom;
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
  if (!props.roomSnapshot && state.days.flat().length >= MAX_REGIONS) { toast.show('지역 블록은 60개까지 만들 수 있어요', 'err'); return null; }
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
  nextTick(() => scrollToStop(blk.uid));
}

// ---------------- 여행방 : 방 찜에서 담기 ----------------
const addedNos = computed(() => new Set(allItems.value.map((it) => it.attractionNo).filter(Boolean)));
const addedKakaoIds = computed(() => new Set(allItems.value.map((it) => it.place?.kakaoId).filter(Boolean)));
/** 찜(관광지 또는 카카오 장소)을 검색 ＋ 와 같은 규칙으로 담는다 */
async function addWish(w) {
  try {
    if (w.attractionNo) {
      await addPlace(await attractionsApi.get(w.attractionNo));
      return;
    }
    if (w.kakaoPlaceId) {
      await addCustomFromSaved({
        kakaoId: w.kakaoPlaceId,
        name: w.title,
        addr: w.addr1,
        lat: w.latitude,
        lng: w.longitude,
        sidoCode: w.placeSido,
        gugunCode: w.placeGugun,
        kind: w.placeKind || 'PLACE',
      });
    }
  } catch (e) {
    toast.show(e.message, 'err');
  }
}
async function focusWish(w) {
  try {
    if (w.attractionNo) {
      focusPlace(await attractionsApi.get(w.attractionNo));
    } else if (w.latitude && w.longitude) {
      focusKakao({ lat: w.latitude, lng: w.longitude });
    }
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

/** F7: 개인 찜 폴더(관광지·핫플·카카오 장소)에서 계획에 바로 담기 */
async function addCustomFromSaved(p) {
  let sidoCode = p.sidoCode;
  let gugunCode = p.gugunCode ?? null;
  let addr = p.addr || '';
  if (!sidoCode && p.lat != null && p.lng != null) {
    const rev = await placesApi.reverse(p.lat, p.lng);
    sidoCode = rev.sidoCode;
    gugunCode = rev.gugunCode ?? null;
    if (!addr) addr = rev.addr || '';
  }
  if (!sidoCode || p.lat == null || p.lng == null) {
    toast.show('위치 정보가 부족해 일정에 담을 수 없어요.', 'err');
    return;
  }
  await addCustom({
    name: p.name,
    addr,
    lat: Number(p.lat),
    lng: Number(p.lng),
    sidoCode: Number(sidoCode),
    gugunCode: gugunCode != null ? Number(gugunCode) : null,
    kakaoId: p.kakaoId || null,
    kind: p.kind || 'PLACE',
  }, p.kind || 'PLACE');
}

async function addBookmark(bm) {
  try {
    if (bm.targetType === 'ATTRACTION' && bm.attractionNo) {
      await addPlace(await attractionsApi.get(bm.attractionNo));
    } else {
      await addCustomFromSaved({
        kakaoId: bm.kakaoPlaceId || null,
        name: bm.title,
        addr: bm.addr,
        lat: bm.lat,
        lng: bm.lng,
        sidoCode: bm.sidoCode,
        gugunCode: bm.gugunCode,
        kind: bm.placeKind || 'PLACE',
      });
    }
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

async function focusBookmark(bm) {
  try {
    if (bm.targetType === 'ATTRACTION' && bm.attractionNo) {
      focusPlace(await attractionsApi.get(bm.attractionNo));
    } else if (bm.lat && bm.lng) {
      focusKakao({ lat: Number(bm.lat), lng: Number(bm.lng) });
    }
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

// ---------------- 저장 ----------------
/**
 * 저장. auto = 자동 저장 (이미 저장된 계획만, 안내 없이 — 실패하면 한 번 알리고 상태에 표시).
 * 저장하는 사이 또 바뀌면(editSeq 가 달라지면) 바뀐 표시를 남겨 다음 자동 저장이 이어 받는다
 */
async function save({ auto = false } = {}) {
  if (props.roomSnapshot) return;
  if (!state.title.trim()) { if (!auto) { titleInvalid.value = true; toast.show('제목을 입력해 주세요', 'err'); } return; }
  if (!state.startDate || !state.endDate || toDate(state.endDate) < toDate(state.startDate)) {
    if (!auto) { dateInvalid.value = true; toast.show('날짜를 확인해 주세요', 'err'); }
    return;
  }
  if (auto && (!auth.isLoggedIn || !state.planId || saving.value)) return;
  autoSave.cancel();
  if (!auth.isLoggedIn) { // 로그인 전 : 작성 내용을 보관하고 로그인으로. 돌아오면 자동 저장
    guestSave.cancel();
    writeSnapshot(state);
    dirty.value = false;
    toast.show('저장하려면 로그인해 주세요. 작성한 내용은 그대로 있어요');
    router.push({ name: 'login', query: { redirect: '/plans/new?resume=1' } });
    return;
  }
  saving.value = true;
  const seq = editSeq;
  try {
    const extras = costExtras.value;
    const body = buildPlanBody(state, extras);
    if (state.planId) {
      await plansApi.update(state.planId, body);
      savedExtras = extras;
      saveError.value = false;
      savedAt.value = new Date();
      if (editSeq === seq) dirty.value = false;
      else autoSave(); // 저장하는 사이 바뀐 것
      if (!auto) toast.show('저장했어요', 'ok');
      return;
    } else {
      const res = await plansApi.create(body);
      savedExtras = extras;
      clearSnapshot();
      removeSessionDraft(PLAN_NEW_DRAFT_SCOPE);
      guestSave.cancel();
      state.planId = res.planId;
      dirty.value = false; // 주소만 바꾸므로 이탈 확인 없이
      router.replace(`/plans/${res.planId}/edit`);
    }
    dirty.value = false;
    savedAt.value = new Date();
    toast.show('저장했어요 · 이제 바꾸면 자동으로 저장돼요', 'ok');
  } catch (e) {
    if (auto) {
      if (!saveError.value) toast.show('자동 저장을 못 했어요. 잠시 뒤 다시 시도하거나 저장을 눌러 주세요', 'err');
      saveError.value = true;
    } else {
      handleApiError(e);
    }
  } finally {
    saving.value = false;
  }
}
/** 자동 저장 : 마지막으로 바꾸고 1.5초 뒤 (로그인 + 이미 저장된 계획) */
let editSeq = 0;
const savedAt = ref(null);
const { cheering: saveCheer, cheer: cheerSaved } = useCheer();
watch(savedAt, () => cheerSaved());
const saveError = ref(false);
const autoSave = useDebounce(() => save({ auto: true }), 1500);
/**
 * 목록 합계용 경비 값 (시내 교통비 · 주차비) — 길찾기·주차 결과는 열고 나서 늦게 도착하므로,
 * 서버에 있는 값과 달라지면 바뀐 내용이 없어도 자동 저장으로 맞춘다
 */
const costExtras = computed(() => ({ moveFare: legFares.value.all, moveFarePublic: legFares.value.open, parkingCost: parkingTotal.value.sum }));
const extrasKey = (e) => [e.moveFare, e.moveFarePublic, e.parkingCost].map((v) => v ?? '').join('|');
let savedExtras = null; // 서버에 있는 값 (불러온 뒤 · 저장한 뒤)
const syncCost = useDebounce(() => {
  if (!savedExtras || !auth.isLoggedIn || extrasKey(costExtras.value) === extrasKey(savedExtras)) return;
  if (props.roomSnapshot) { // 여행방 : op 가 아니라 경비 값만 따로 저장 (ProposalEditor → PUT …/cost)
    savedExtras = costExtras.value;
    emit('cost', savedExtras);
  } else if (state.planId && !dirty.value) save({ auto: true });
}, 3000);
watch(() => extrasKey(costExtras.value), () => { if (savedExtras) syncCost(); });
const saveLabel = computed(() => {
  if (!auth.isLoggedIn || !state.planId) return '';
  if (saving.value) return '저장 중…';
  if (saveError.value) return '⚠ 저장 안 됨';
  if (dirty.value) return '바뀐 내용 저장 대기';
  return savedAt.value ? `✓ 저장됨 ${String(savedAt.value.getHours()).padStart(2, '0')}:${String(savedAt.value.getMinutes()).padStart(2, '0')}` : '✓ 저장됨';
});

const PLAN_NEW_DRAFT_SCOPE = 'plan:new';
let unmounted = false;

const unregisterDraft = registerDraftCapturer(() => {
  if (props.roomSnapshot || state.planId || !dirty.value) return null;
  const snap = makeSnapshot(state);
  snap.origin = state.origin ? JSON.parse(JSON.stringify(state.origin)) : null;
  snap.returnMode = state.returnMode;
  snap.returnTo = state.returnTo ? JSON.parse(JSON.stringify(state.returnTo)) : null;
  snap.returnLegMode = state.returnLegMode;
  snap.returnLegChoice = state.returnLegChoice ? JSON.parse(JSON.stringify(state.returnLegChoice)) : null;
  if (state.transits?.[RETURN]) {
    snap.returnTransit = JSON.parse(JSON.stringify(state.transits[RETURN]));
  }
  return { scope: PLAN_NEW_DRAFT_SCOPE, data: snap };
});

async function restoreNewPlanDraft() {
  if (props.roomSnapshot || state.planId) return false;
  const draft = readSessionDraft(PLAN_NEW_DRAFT_SCOPE, auth.user?.userId);
  if (!draft) return false;
  const ok = await confirm.ask({
    title: '쓰던 내용을 불러올까요?',
    message: '로그인이 끝나기 전에 작성하던 새 계획이 남아 있어요.',
    okText: '불러오기',
  });
  removeSessionDraft(PLAN_NEW_DRAFT_SCOPE);
  if (!ok || unmounted) return false;
  const restored = restoreSnapshot(draft, withUid);
  if (draft.returnTransit) restored.transits[RETURN] = draft.returnTransit;
  restored.origin = draft.origin ?? null;
  restored.returnMode = draft.returnMode || 'SAME';
  restored.returnTo = draft.returnTo ?? null;
  restored.returnLegMode = draft.returnLegMode ?? null;
  restored.returnLegChoice = draft.returnLegChoice ?? null;
  applyState(restored);
  dirty.value = true;
  toast.show('쓰던 계획을 불러왔어요.', 'ok');
  return true;
}

onBeforeRouteLeave(async () => {
  if (isAuthReloading()) return true;
  // 자동 저장 대기 중이면 나가기 전에 바로 저장
  if (dirty.value && auth.isLoggedIn && state.planId && !saving.value) await save({ auto: true });
  if (!dirty.value) return true;
  return confirm.ask({ title: '저장하지 않고 나갈까요?', message: '바꾼 내용이 사라져요.', okText: '나가기', danger: true });
});
const beforeUnload = (e) => { if (isAuthReloading()) return; if (dirty.value) { e.preventDefault(); e.returnValue = ''; } };

// ---------------- 초기화 ----------------
onMounted(async () => {
  window.addEventListener('beforeunload', beforeUnload);
  map.whenReady(() => {
    searchLayer = L.layerGroup().addTo(map.getMap());
    placeLayer = L.layerGroup().addTo(map.getMap());
    parkingLayer = L.layerGroup().addTo(map.getMap());
    previewLayer = L.layerGroup().addTo(map.getMap());
    evLayer = L.layerGroup();
    searchMap = map.getMap();
    searchMap.on('dragstart zoomstart', markMapMoving);
    searchMap.on('moveend', onMapMoveEnd);
    if (prefillSido) showRegion(prefillSido);
    publishViewport();
  });

  if (props.roomSnapshot) {
    replaceRoomSnapshot(props.roomSnapshot);
  } else if (state.planId) {
    try {
      const res = await plansApi.get(state.planId, NO_VIEW);
      if (!res.mine) {
        toast.show('내 계획만 고칠 수 있어요', 'err');
        router.replace(`/plans/${state.planId}`);
        return;
      }
      const p = res.plan;
      savedExtras = { moveFare: p.moveFare ?? null, moveFarePublic: p.moveFarePublic ?? null, parkingCost: p.parkingCost ?? null };
      Object.assign(state, {
        title: p.title, startDate: String(p.startDate).slice(0, 10), endDate: String(p.endDate).slice(0, 10),
        budget: p.budget || 0, memo: p.memo || '', isPublic: !!p.isPublic,
        defaultMode: p.defaultMode || 'TRANSIT', autoWalk: p.autoWalk !== false,
        dayStart: p.dayStart ? String(p.dayStart).slice(0, 5) : '09:00',
        origin: p.origin || null, returnMode: p.returnMode || 'SAME', returnTo: p.returnTo || null,
        returnLegMode: p.returnLegMode || null, returnLegChoice: parseChoice(p.returnLegChoice),
      });
      state.days = daysFromDetail(res.regions || [], res.items, daysBetween(state.startDate, state.endDate),
        (it) => withUid({ ...it, visitTime: it.visitTime ? String(it.visitTime).slice(0, 5) : null, legChoice: parseChoice(it.legChoice) }));
      const parsed = (t) => ({ ...t, inChoice: parseChoice(t.inChoice), outChoice: parseChoice(t.outChoice) });
      state.transits = transitsByBlock(state.days, (res.transits || []).map(parsed));
      if (res.returnTransit) state.transits[RETURN] = parsed(res.returnTransit);
      state.dayStarts = fitDayStarts(p.dayStarts, state.days.length);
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
      const restoredDraft = await restoreNewPlanDraft();
      if (unmounted) return;
      if (!restoredDraft) {
        const pre = parsePrefill(route.query);
        if (pre.startDate) {
          Object.assign(state, { startDate: pre.startDate, endDate: pre.endDate });
          state.days = Array.from({ length: daysBetween(pre.startDate, pre.endDate) }, () => []);
          state.dayStarts = fitDayStarts([], state.days.length);
        }
      }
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
  const addHotId = Number(route.query.addHotplace);
  if (addHotId && !props.roomSnapshot) {
    try {
      const h = await hotplacesApi.get(addHotId);
      await addCustomFromSaved({
        name: h.title,
        addr: h.address,
        lat: h.latitude,
        lng: h.longitude,
        sidoCode: h.sidoCode,
        gugunCode: null,
        kind: 'PLACE',
      });
    } catch (e) {
      toast.show(e.message, 'err');
    }
  }
  if (!props.roomSnapshot) relocateAll(); // 예전에 좌표 없이 저장된 교통편 (카카오 검색 실패 등)
  routeLegs.refresh(autoLegs(), true);
  const framed = showRegion(activeBlock.value?.sidoCode ?? prefillSido, blockCenter.value);
  redraw(!framed);
  publishViewport();
  map.invalidate();
  ready = true;
  // 로그인하고 돌아왔으면 보관한 계획을 한 번 자동 저장
  if (!state.planId && resumeSnap && auth.isLoggedIn && route.query.resume === '1') await save();
});
onBeforeUnmount(() => {
  unmounted = true;
  unregisterDraft();
  publishAfterMove.cancel();
  searchMap?.off('dragstart zoomstart', markMapMoving);
  searchMap?.off('moveend', onMapMoveEnd);
  searchMap = null;
  window.removeEventListener('beforeunload', beforeUnload);
  autoSave.cancel();
  scheduleHoursFetch.cancel();
});

// ---------------- 비로그인 임시 보관 ----------------
let ready = false;
let resumeSnap = null;
const guestSave = useDebounce(() => { if (!auth.isLoggedIn && !state.planId) writeSnapshot(state); }, 600);
watch(state, () => { if (ready && !auth.isLoggedIn && !state.planId) guestSave(); }, { deep: true });

function applyState(r) {
  const { days, transits, curDay, ...rest } = r;
  Object.assign(state, rest, { curDay });
  state.days = days;
  state.dayStarts = fitDayStarts(r.dayStarts, days.length);
  state.transits = transits;
  state.activeUid = null;
  selectDay(curDay);
}
function resetBlank() {
  const start = iso(new Date(Date.now() + 7 * DAY_MS));
  Object.assign(state, {
    title: '새 여행', startDate: start, endDate: addDays(start, 1), budget: 0, memo: '', isPublic: false,
    defaultMode: 'TRANSIT', autoWalk: true, dayStart: '09:00', curDay: 0, activeUid: null, transits: {},
    origin: null, returnMode: 'SAME', returnTo: null, returnLegMode: null, returnLegChoice: null,
  });
  state.days = [[], []];
  state.dayStarts = [null, null];
}
/** 보관해 둔 계획을 버리고 빈 계획으로 */
async function startOver() {
  const ok = await confirm.ask({ title: '새로 시작할까요?', message: '지금 담아 둔 내용이 사라져요.', okText: '새로 시작', danger: true });
  if (!ok) return;
  guestSave.cancel();
  clearSnapshot();
  removeSessionDraft(PLAN_NEW_DRAFT_SCOPE);
  resumeSnap = null;
  resetBlank();
  selectDay(0);
  dirty.value = false;
  routeLegs.refresh(autoLegs(), true);
  redraw(true);
}
</script>

<template>
  <!-- 여행방 안에서는 바깥 RoomView 가 이미 main 이라 div 로 (main 안에 main 중첩 방지) -->
  <component :is="roomSnapshot ? 'div' : 'main'" id="editor" class="wrap">
    <EmptyBox v-if="loadError" em="🧭" title="계획을 불러오지 못했어요" :desc="loadError">
      <RouterLink class="btn btn-coral" to="/plans">목록으로</RouterLink>
    </EmptyBox>
    <div v-show="!loadError" ref="plannerEl" class="planner split plan-editor" :class="{ wide, 'map-full': collapsed, resizing: layout.dragging.value, 'sheet-open': sheetOpen }" :style="layout.style.value">
      <aside id="sheet" ref="sideEl" class="planner-side" :class="{ expanded: sheetOpen }">
        <button class="sheet-handle" type="button" :aria-expanded="sheetOpen" :aria-label="sheetOpen ? '목록 접기' : '목록 펼치기'" @click="toggleSheet"></button>
        <PlanHeader :plan="state" :room="!!roomSnapshot" :logged-in="auth.isLoggedIn" :title-invalid="titleInvalid"
                    :date-invalid="dateInvalid" :cost="cost" :unpriced-links="unpricedLinks"
                    @set-plan="setHeaderPlan" @dates="onDates" @public-change="setPublic"
                    @open-endpoint="openEndpoint" @return-mode="setReturnMode"
                    @add-day="addDay"
                    @remove-day="removeDay">
          <!-- 여행방 편집기는 단계 막대에 뭉치가 있어 뺀다 -->
          <template v-if="!roomSnapshot" #title-end>
            <span class="title-dog" aria-hidden="true">
              <MascotDog :pose="saving ? 'think' : saveCheer ? 'jump' : 'walk'" :size="40" />
            </span>
          </template>
        </PlanHeader>
        <div ref="dayTabsEl" class="day-tabs">
          <!-- Day 가 많으면 이 칸 안에서만 가로로 넘긴다 (오른쪽 보기·비율 버튼은 늘 보이게) -->
          <div class="day-tab-list">
            <button v-for="(_, d) in state.days" :key="d" type="button" :class="{ on: d === state.curDay }" :style="{ '--c': dayColor(d) }" @click="goDay(d)">Day {{ d + 1 }}</button>
          </div>
          <!-- 보기 전환 : 목록 · 시간표를 붙은 두 칸으로 (화면 비율 버튼과 같은 모양, 설명은 툴팁) -->
          <div class="layout-tools" role="group" aria-label="보기">
            <div class="ratio-seg">
              <button v-for="v in VIEW_OPTIONS" :key="v.id" type="button" :class="{ on: viewMode === v.id }"
                      :title="v.title" :aria-label="v.title" :aria-pressed="viewMode === v.id" @click="setView(v.id)">{{ v.icon }}</button>
            </div>
          </div>
          <!-- 화면 비율 : 한 덩어리 선택 버튼. 아이콘은 계획(채운 칸)과 지도(빈 칸)가 차지하는 비율 그림 -->
          <div class="layout-tools view-ratio" role="group" aria-label="화면 비율">
            <div class="ratio-seg">
              <button v-for="r in RATIO_OPTIONS" :key="r.id" type="button" :class="{ on: layout.mode.value === r.id }"
                      :title="r.title" :aria-label="r.title" :aria-pressed="layout.mode.value === r.id" @click="setLayout(r.id)">
                <svg class="ratio-icon" viewBox="0 0 20 14" aria-hidden="true">
                  <rect x="0.75" y="0.75" width="18.5" height="12.5" rx="2.5" fill="none" stroke="currentColor" stroke-width="1.5" />
                  <rect x="0.75" y="0.75" :width="r.fill" height="12.5" rx="2.5" fill="currentColor" />
                </svg>
              </button>
            </div>
          </div>
        </div>
        <div ref="dayListEl" class="day-list" :class="{ tl: viewMode === 'timeline' }">
          <PlanTimeline v-if="viewMode === 'timeline'" :days="aug" :schedule="schedule" :links="augLinks" :transits="state.transits"
                        :labels="aug.map((_, d) => dayLabel(d))" :day-starts="state.dayStarts" :default-start="state.dayStart"
                        :dates="state.startDate ? state.days.map((_, d) => addDays(state.startDate, d)) : []" :hours-by-no="hoursByNo"
                        @update="setItem" @day-start="setDayStart" @select="selectItem" />
          <PlanDayColumn v-for="(blocks, d) in state.days" v-show="viewMode === 'list'" :key="d" :d="d" :blocks="blocks" :links="links[d]" :label="dayLabel(d)" :date="addDays(state.startDate, d)"
                         :default-mode="state.defaultMode" :active-uid="state.activeUid"
                         :legs-by-block="legsByBlock" :optimizing-uid="optimizingUid" :optimizing-day="optimizingDay === d"
                         :day-start="state.dayStarts[d] || ''" :default-start="state.dayStart" :transits="state.transits"
                         :access-by-block="accessByBlock" :schedule="schedule"
                         :origin="originRow?.d === d ? originRow : null" :ret="returnRow?.d === d ? returnRow : null"
                         :hours-by-no="hoursByNo" :day-labels="state.days.map((_, day) => dayLabel(day))" :dragging-from="draggingFrom"
                         @moved="onMoved" @block-moved="onBlockMoved" @block-drag="draggingFrom = $event" @remove="removeStop" @update="setItem"
                         @activate="activate" @mode="setMode" @leg-mode="setLegMode" @pin="togglePin" @optimize="optimize" @optimize-day="optimizeDay" @day-start="setDayStart" @transit="openTransit" @relocate="relocate"
                         @choose="chooseRoute" @return-choose="chooseReturnRoute" @preview="previewRoute"
                         @parking-loaded="onParkingLoaded" @focus-parking="focusParking" />
        </div>
        <div ref="footEl" class="planner-foot">
          <!-- 항목마다 끊기지 않게 묶고, 줄이 모자라면 항목 사이에서만 바꾼다. 내역은 툴팁 -->
          <span class="foot-stats">
            <span class="foot-stat" :title="moveTitle">이동 <b>{{ moveTotal.estimated ? '약 ' : '' }}{{ fmtMinutes(moveTotal.minutes) }}</b></span>
            <span class="foot-stat" title="이동 구간의 직선거리 합계 (도시 간은 역·터미널·공항 사이)">직선 {{ moveTotal.km.toFixed(1) }}km</span>
            <span v-if="fareTotal" class="foot-stat" :title="`1인 기준 · 도시 간 ${won(transitFare)} + 시내 ${won(legFares.all)}`">교통비 {{ won(fareTotal) }}</span>
            <span v-if="parkingTotal.count" class="foot-stat" title="자동차로 도착하는 장소마다 가장 가까운 주차장의 예상 주차비를 더한 값이에요 (경비에 포함)">주차 약 {{ won(parkingTotal.sum) }}</span>
            <span class="foot-stat">장소 <b>{{ allItems.length }}</b>곳</span>
          </span>
          <button v-if="!roomSnapshot && !state.planId" class="linkish" type="button" style="margin-left:auto" @click="startOver">새로 시작</button>
          <small v-if="!roomSnapshot && saveLabel" class="save-state" :class="{ err: saveError }" aria-live="polite">{{ saveLabel }}</small>
          <button v-if="!roomSnapshot" class="btn btn-coral btn-sm" type="button" :disabled="saving" @click="save()">저장</button>
        </div>
      </aside>
      <!-- 목록·지도 경계 : 끌어서 비율 조절, 두 번 눌러 기본, 접혔을 때는 눌러서 펼치기 -->
      <div class="planner-split" role="separator" aria-orientation="vertical" aria-label="계획·지도 경계 (← → 로 조절)" tabindex="0"
           title="끌어서 넓이 조절 · 두 번 누르면 기본" @pointerdown="layout.startDrag" @dblclick="layout.reset" @keydown="layout.onKey">
        <button v-if="collapsed" type="button" class="split-open" @pointerdown.stop @click="layout.reset">계획 ▸</button>
      </div>
      <section class="planner-map" :class="{ picking }">
        <div ref="mapEl" class="map"></div>
        <SearchDock v-show="!sheetOpen" :peeking="!!peek && wideScreen">
          <AttractionSearchPanel v-model="searchOpen" :near="blockCenter" :viewport="viewport" :moving="mapMoving"
                                 :preferred-sido-code="curDayRegion.sidoCode"
                                 @results="onResults" @add="addPlace" @focus="focusPlace"
                                 @places="onPlaces" @add-place="addCustom" @focus-place="focusKakao"
                                 @add-bookmark="addBookmark" @focus-bookmark="focusBookmark">
            <template v-if="roomSnapshot" #top>
              <RoomWishStrip :wishes="wishes" :added-nos="addedNos" :added-kakao-ids="addedKakaoIds" :day="state.curDay + 1" @add="addWish" @focus="focusWish" />
            </template>
          </AttractionSearchPanel>
          <template #peek>
            <PlacePeek v-if="peek && wideScreen" :key="peek.no" docked :attraction="peek" @add="addPlace" @close="peek = null" />
          </template>
        </SearchDock>
        <PlacePeek v-if="peek && !wideScreen" :key="peek.no" :attraction="peek" @add="addPlace" @close="peek = null" />
        <div class="map-tools">
          <button class="btn btn-sm" :class="{ on: showRoute }" type="button" aria-label="경로" @click="toggleRoute">🧭 <span class="tool-lbl">경로</span></button>
          <button class="btn btn-sm" :class="{ on: evOn }" type="button" aria-label="충전소" @click="toggleEv">⚡ <span class="tool-lbl">충전소</span></button>
          <button class="btn btn-sm" :class="{ on: picking }" type="button" :disabled="pickBusy"
                  :title="auth.isLoggedIn ? '지도에서 눌러 관광지가 아닌 곳(숙소·친구 집 등)을 담기' : '로그인하면 쓸 수 있어요'" :aria-label="picking ? '찍기 취소' : '지도에서 찍기'" @click="togglePick">
            {{ pickBusy ? '⏳' : picking ? '✕' : '📍' }} <span class="tool-lbl">{{ pickBusy ? '찾는 중…' : picking ? '찍기 취소' : '지도에서 찍기' }}</span>
          </button>
        </div>
        <AiAssistPanel v-show="!sheetOpen" page="editor" title="AI 장소 추천" action-label="＋ 담기"
                       placeholder="예) 2일차 점심 먹을 곳, 비 오는 날 실내" :chips="aiChips"
                       :context="aiContext" :added-nos="excludeNos"
                       :days="state.days.map((_, idx) => `Day ${idx + 1}`)" :selected-day="state.curDay"
                       @select-day="selectDay"
                       @results="onAiResults" @action="addAiPlace" @focus="focusAiPlace" />
      </section>
    </div>
    <PlanGuide />
    <CustomPlaceForm v-if="pickForm" :place="pickForm" @add="addPicked" @close="closePick" />
    <EndpointPicker v-if="endpoint" :which="endpoint.which" :candidate="endpoint.candidate || null"
                    :current="endpoint.which === ORIGIN ? state.origin : state.returnTo" :near="blockCenter"
                    @save="saveEndpoint" @clear="clearOrigin" @pick-map="pickEndpointOnMap" @close="endpoint = null" />
    <TransitPicker v-if="picker" :from-block="picker.fromBlock" :to-block="picker.toBlock" :date="picker.date" :want-time="picker.wantTime" :current="picker.current"
                   @save="saveTransit" @remove="removeTransit" @close="picker = null" />
  </component>
</template>

<style scoped>
/* 제목 줄의 작은 뭉치 : 줄 높이를 키우지 않고, 좁은 화면에서는 뺀다 */
.title-dog { flex: none; width: 40px; height: 40px; margin: -6px 0; line-height: 0; pointer-events: none; }
@media (max-width: 640px) {
  .title-dog { display: none; }
}
</style>
