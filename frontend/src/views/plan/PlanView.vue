<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { plansApi } from '@/api/plans';
import { attractionsApi } from '@/api/attractions';
import { useEngagedView } from '@/composables/useEngagedView';
import { feedsApi } from '@/api/feeds';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { useAuthStore } from '@/stores/auth';
import { useLeafletMap } from '@/composables/useLeafletMap';
import { handleApiError } from '@/utils/apiError';
import { homeIcon, numIcon, stationIcon } from '@/utils/mapIcons';
import { WEATHER_EMOJI, dayColor } from '@/utils/constants';
import { fmtDate, fmtShort, won } from '@/utils/format';
import { RETURN, WEEK, addDays, daysBetween, daysFromDetail, isCustom, linksByUid, prevBlock, returnPlace, toDate, iso, withEndpoints } from '@/utils/plan';
import { planCopyPath, resumePlanCopy } from '@/utils/planCopy';
import { buildLegs, effectiveLeg, estimateMinutes, fmtMinutes, legKm } from '@/utils/route';
import { buildSchedule } from '@/utils/schedule';
import { moveTotals } from '@/utils/moveTotal';
import { useRouteLegs } from '@/composables/useRouteLegs';
import { transitFareTotal, transitsByBlock } from '@/utils/transit';
import { isPlanCachedOffline } from '@/utils/pwa';
import { costBreakdownText, costText, legFareTotals, planCost, unpricedLinkCount } from '@/utils/planCost';
import EmptyBox from '@/components/common/EmptyBox.vue';
import PlanExportMenu from '@/components/plan/PlanExportMenu.vue';
import PlanChecklistPanel from '@/components/plan/PlanChecklistPanel.vue';
import PlanDaySection from '@/components/plan/PlanDaySection.vue';
import MascotStroll from '@/components/common/MascotStroll.vue';

// 계획 보기 (읽기 전용) : Day 목록 + 지도, 소유자에게만 수정·삭제, 공유 링크 복사
const route = useRoute();
const router = useRouter();
const confirm = useConfirmStore();
const toast = useToastStore();
const auth = useAuthStore();

const res = ref(null);
const error = ref(null);
const curDay = ref(0); // 지금 화면에 보이는 날 (Day 바 강조 · 지도 강조)
const weather = ref({}); // dayIndex -> { text, title }
const hoursByNo = ref({}); // attractionNo -> AttractionHours (F4·D6)
const mapEl = ref(null);
const listEl = ref(null);
const markers = new Map(); // uid -> Leaflet 마커 (카드 hover 강조 · 마커 클릭 → 카드로 이동)
let lockUntil = 0; // Day 칩을 눌러 스크롤하는 동안은 스크롤 위치로 활성 날을 바꾸지 않는다
let observer = null;
const map = useLeafletMap(mapEl);
const id = computed(() => Number(route.params.id));
const liking = ref(false);
const copying = ref(false);
const online = ref(typeof navigator === 'undefined' ? true : navigator.onLine !== false);
const offlineCached = ref(false);
let loadVersion = 0;

function syncOnline() {
  online.value = typeof navigator === 'undefined' ? true : navigator.onLine !== false;
}
onMounted(() => {
  window.addEventListener('online', syncOnline);
  window.addEventListener('offline', syncOnline);
});
onBeforeUnmount(() => {
  window.removeEventListener('online', syncOnline);
  window.removeEventListener('offline', syncOnline);
});

const plan = computed(() => res.value.plan);
const planLabel = computed(() => res.value.mine ? '내 여행'
  : plan.value.featured ? '⭐ 운영자 추천 여행' : '다른 여행자의 공개 여행');
const n = computed(() => daysBetween(plan.value.startDate, plan.value.endDate));
/** days[d] = 지역 블록 배열 */
const days = computed(() => daysFromDetail(res.value.regions || [], res.value.items, n.value, (it) => ({ ...it, uid: it.uid || String(it.itemId) })));
/** 출발지·귀가지를 붙인 Day (내 계획만 — 남의 계획은 서버가 빼고 준다). 연결·구간·일정은 이걸로 */
const aug = computed(() => withEndpoints(days.value, plan.value));
const augLinks = computed(() => aug.value.map((bs, d) => bs.map((_, b) => prevBlock(aug.value, d, b))));
const linkMap = computed(() => linksByUid(aug.value));
const links = computed(() => days.value.map((bs) => bs.map((b) => linkMap.value[b.uid] || { prev: null, same: false })));
const transits = computed(() => {
  const out = transitsByBlock(days.value, res.value.transits || []);
  if (res.value.returnTransit) out[RETURN] = res.value.returnTransit;
  return out;
});
const transitFare = computed(() => transitFareTotal(transits.value, augLinks.value, aug.value));
/** 출발·귀가 줄이 들어갈 Day · 귀가 가짜 블록 (다른 지역일 때) */
const dayOf = (uid) => aug.value.findIndex((bs) => bs.some((b) => b.items.some((it) => it.uid === uid)));
const originDay = computed(() => (plan.value.origin ? dayOf('@origin') : -1));
const returnDay = computed(() => (returnPlace(plan.value) ? dayOf('@return') : -1));
const returnBlock = computed(() => aug.value.flat().find((b) => b.uid === RETURN) || null);

/** 교통편을 안 고른 지역 사이 : 앞 블록 마지막 → 첫 장소 직선거리로 자동차 추정 (편집 화면과 같은 규칙) */
function gapMinutes(uid) {
  for (let d = 0; d < aug.value.length; d++) {
    const b = aug.value[d].findIndex((x) => x.uid === uid);
    if (b < 0) continue;
    const prev = augLinks.value[d][b]?.prev;
    const km = prev ? legKm(prev.items[prev.items.length - 1], aug.value[d][b].items[0]) : null;
    return km == null ? 0 : estimateMinutes(km, 'CAR');
  }
  return 0;
}

// 일정 : 구간 이동 시간(로그인하지 않았으면 직선거리 추정) → 장소별 도착 시각
const routeLegs = useRouteLegs();
const legs = computed(() => buildLegs(aug.value, {
  defaultMode: plan.value.defaultMode, autoWalk: plan.value.autoWalk, transits: transits.value,
}));
const legRes = computed(() => {
  const out = { inner: {}, access: {} };
  legs.value.forEach((l) => {
    const r = effectiveLeg(l, routeLegs); // 고른 경로가 있으면 그 값
    if (l.kind === 'inner') out.inner[l.toUid] = r; else (out.access[l.blockUid] ||= {})[l.kind] = r;
  });
  return out;
});
const schedule = computed(() => buildSchedule(aug.value, {
  dayStart: plan.value.dayStart ? String(plan.value.dayStart).slice(0, 5) : '09:00',
  dayStarts: plan.value.dayStarts || [],
  links: augLinks.value, transits: transits.value,
  dates: days.value.map((_, d) => dayIso(d)),
  legMinutes: (uid) => legRes.value.inner[uid]?.minutes ?? null,
  access: (uid) => ({ in: legRes.value.access[uid]?.in?.minutes ?? null, out: legRes.value.access[uid]?.out?.minutes ?? null }),
  gapMinutes,
}));
const dayIso = (d) => addDays(String(plan.value.startDate).slice(0, 10), d);
/** 시내 이동 요금 (이 화면에서 받은 길찾기 결과) — 남의 계획은 출발지·귀가지 구간이 이미 빠져 있다 */
const liveFare = computed(() => legFareTotals(legs.value, (l) => effectiveLeg(l, routeLegs)).all);
/**
 * 경비 (1인 기준, 편집 화면과 같은 규칙 utils/planCost). 시내 교통비·주차비는 편집 화면이 저장한 값을 쓴다
 * (로그인하지 않으면 길찾기·주차 조회를 못 해 목록 합계와 달라지므로). 저장 값이 없는 예전 계획만 이 화면에서 계산
 */
const cost = computed(() => planCost({
  places: res.value.items.reduce((a, it) => a + (Number(it.cost) || 0), 0),
  intercity: transitFare.value,
  local: plan.value.moveFare ?? liveFare.value,
  parking: plan.value.parkingCost ?? 0,
}));
const unpricedLinks = computed(() => unpricedLinkCount(transits.value, augLinks.value, aug.value));
const ratio = computed(() => (plan.value.budget > 0 ? Math.min(100, (cost.value.total / plan.value.budget) * 100) : 0));
const over = computed(() => plan.value.budget > 0 && cost.value.total > plan.value.budget);
/** 이동 합계 : 시내 구간 + 도시 간 교통편 탑승 시간, 직선 km 도 같은 구간 (편집 화면과 같은 utils/moveTotal) */
const moveTotal = computed(() => moveTotals({
  legs: legs.value, resOf: (l) => effectiveLeg(l, routeLegs), days: aug.value, links: augLinks.value, transits: transits.value, gapMinutes,
}));
const label = (d) => { const dt = toDate(addDays(String(plan.value.startDate).slice(0, 10), d)); return `${fmtShort(iso(dt))} (${WEEK[dt.getDay()]})`; };

// 받아 온 길찾기 경로가 있으면 실선, 아직 없거나 추정이면 점선 직선 (편집기와 같은 규칙)
// dim : 지금 보는 날이 아닌 날의 경로는 흐리게
function drawLeg(r, color, extra = {}, dim = false) {
  if (!r?.path || r.path.length < 2) return false;
  const o = r.estimated ? { ...extra } : { dashArray: null, opacity: 0.85, ...extra };
  if (dim) o.opacity = 0.22;
  map.addRoute(r.path, color, o);
  return true;
}

function drawMap(fit = true) {
  map.clear();
  markers.clear();
  const bounds = [];
  aug.value.forEach((blocks, d) => {
    let n = 0;
    const color = dayColor(d);
    const dim = aug.value.length > 1 && d !== curDay.value;
    const mark = (pt, icon, text, uid) => {
      const tip = document.createElement('span');
      tip.textContent = text || '';
      const handlers = uid ? { click: () => focusStop(uid) } : {};
      const m = map.addMarker(pt, icon, { tooltip: tip, handlers });
      if (m && dim) m.setOpacity(0.4);
      if (m && uid) markers.set(uid, m);
      bounds.push(pt);
    };
    blocks.forEach((blk) => {
      // 교통편이 있으면 출발역 → 도착역을 거쳐 이 블록으로 (동선이 역·공항을 지나도록)
      const t = transits.value[blk.uid];
      if (t?.fromLat != null) mark([t.fromLat, t.fromLng], stationIcon(t.mode, dayColor(d)), t.fromName);
      if (t?.toLat != null) mark([t.toLat, t.toLng], stationIcon(t.mode, dayColor(d)), t.toName);
      blk.items.forEach((it) => {
        if (!it.endpoint) n += 1;
        if (!it.latitude || !it.longitude) return;
        if (it.endpoint) mark([it.latitude, it.longitude], homeIcon(dayColor(d)), `${it.endpoint === 'ORIGIN' ? '출발' : '귀가'} · ${it.title}`);
        else mark([it.latitude, it.longitude], numIcon(n, dayColor(d), isCustom(it)), it.title, it.uid);
      });
    });
    // 역·터미널까지 가는 길 (앞 장소 → 출발역, 도착역 → 첫 장소)
    blocks.forEach((blk) => Object.values(legRes.value.access[blk.uid] || {}).forEach((r) => drawLeg(r, color, { weight: 3 }, dim)));
    // 블록 안 : 장소 사이 경로선 · 블록 사이(도시 간 이동) : 역·공항 또는 장소끼리 점선 직선
    let prev = null;
    blocks.forEach((blk) => blk.items.forEach((it, i) => {
      if (!it.latitude || !it.longitude) return;
      const here = [it.latitude, it.longitude];
      const drawn = i > 0 && drawLeg(legRes.value.inner[it.uid], color, {}, dim);
      if (!drawn && prev) {
        const t = i === 0 ? transits.value[blk.uid] : null;
        const hop = t?.fromLat != null && t?.toLat != null ? [[t.fromLat, t.fromLng], [t.toLat, t.toLng]] : [prev, here];
        map.addRoute(hop, color, { weight: 3, opacity: dim ? 0.2 : 0.6 });
      }
      prev = here;
    }));
  });
  if (fit) map.fitTo(bounds, { padding: [60, 60], maxZoom: 14 });
  map.invalidate();
}
// 길찾기 결과가 도착하면 경로선만 다시 그린다 (화면 위치는 그대로)
watch(() => (res.value ? legRes.value : null), (r) => { if (r) map.whenReady(() => drawMap(false)); });

async function loadWeather() {
  const first = res.value.items.find((it) => it.latitude && it.longitude);
  if (!first) return;
  try {
    const w = await feedsApi.weather({ lat: first.latitude, lng: first.longitude });
    if (!w.available) return;
    const start = String(plan.value.startDate).slice(0, 10);
    const out = {};
    w.days.forEach((wd) => {
      const d = daysBetween(start, wd.date) - 1;
      if (d >= 0 && d < n.value) out[d] = { title: wd.description, text: `${WEATHER_EMOJI[String(wd.icon).slice(0, 2)] || ''} ${wd.max}°/${wd.min}°` };
    });
    weather.value = out;
  } catch { /* 키가 없거나 실패하면 조용히 생략 */ }
}

async function loadHours() {
  if (!online.value || typeof attractionsApi.hoursBatch !== 'function') return;
  const nos = [...new Set((res.value?.items || []).map((it) => Number(it.attractionNo)).filter((n) => n > 0))];
  if (!nos.length) return;
  try {
    const data = await attractionsApi.hoursBatch(nos);
    hoursByNo.value = data?.items || {};
  } catch { /* 키 없음·실패 시 조용히 생략 */ }
}

async function load() {
  const version = ++loadVersion;
  res.value = null;
  error.value = null;
  curDay.value = 0;
  hoursByNo.value = {};
  try {
    const detail = await plansApi.get(id.value);
    if (version !== loadVersion || !isCurrentPlan(detail.plan.planId)) return;
    res.value = detail;
    document.title = `${plan.value.title} · 뭐하지`;
    offlineCached.value = detail.mine ? await isPlanCachedOffline(detail.plan.planId) : false;
    await nextTick();
    map.whenReady(drawMap);
    watchDays();
    loadWeather();
    loadHours();
    routeLegs.refresh(legs.value.filter((l) => !l.choice), true);
  } catch (e) {
    if (version !== loadVersion || route.name !== 'plan-view') return;
    error.value = {
      em: e.status === 403 ? '🔒' : !online.value ? '📡' : '🧭',
      title: e.status === 403 ? '비공개 계획이에요' : !online.value ? '오프라인이라 이 계획을 열 수 없어요' : e.status === 404 ? '계획을 찾을 수 없어요' : '계획을 불러오지 못했어요',
      desc: e.status === 403 ? '글쓴이가 공개로 바꾸면 볼 수 있어요.' : !online.value ? '인터넷이 연결된 상태에서 한 번 열어 둔 내 계획만 오프라인에서 볼 수 있어요.' : e.message,
    };
  }
}
watch(id, () => { if (route.name === 'plan-view') load(); }, { immediate: true });
useEngagedView('plans', id, computed(() => res.value?.plan?.planId === id.value));

function isCurrentPlan(planId) {
  return route.name === 'plan-view' && id.value === planId;
}

async function toggleLike() {
  if (liking.value || res.value.mine) return;
  if (!auth.isLoggedIn) {
    await router.push({ name: 'login', query: { redirect: route.fullPath } });
    return;
  }
  const current = plan.value;
  const oldCount = current.likeCount ?? 0;
  const wasLiked = Boolean(current.likedByMe);
  liking.value = true;
  current.likedByMe = !wasLiked;
  current.likeCount = Math.max(0, oldCount + (wasLiked ? -1 : 1));
  try {
    const result = await (wasLiked ? plansApi.unlike(current.planId) : plansApi.like(current.planId));
    current.likedByMe = result.liked;
    current.likeCount = result.likeCount;
  } catch (e) {
    current.likedByMe = wasLiked;
    current.likeCount = oldCount;
    toast.show(e.message || '좋아요를 바꾸지 못했어요.', 'err');
  } finally {
    liking.value = false;
  }
}

async function copyPlan(planId = id.value) {
  if (copying.value || !isCurrentPlan(planId) || res.value?.mine) return;
  if (!auth.isLoggedIn) {
    await router.push({ name: 'login', query: { redirect: planCopyPath(planId) } });
    return;
  }
  copying.value = true;
  try {
    const ok = await confirm.ask({
      title: '이 계획을 내 계획으로 복사할까요?',
      message: '복사한 뒤 날짜와 장소를 내 마음대로 바꿀 수 있어요.',
      okText: '복사하기',
    });
    if (!ok || !isCurrentPlan(planId)) return;
    const created = await plansApi.copy(planId);
    toast.show('내 계획으로 만들었어요! 날짜부터 맞춰 볼까요? ✈️', 'ok');
    if (isCurrentPlan(planId)) await router.push(`/plans/${created.planId}/edit`);
  } catch (e) {
    handleApiError(e);
  } finally {
    copying.value = false;
  }
}

watch(() => auth.isLoggedIn && route.query.copy === '1' && res.value?.plan.planId === id.value, async (pending) => {
  if (!pending || route.name !== 'plan-view') return;
  const planId = id.value;
  await resumePlanCopy(route, (location) => router.replace(location), () => copyPlan(planId));
});

/** Day 칩 : 그 날 구간으로 부드럽게 이동 */
function selectDay(d) {
  curDay.value = d;
  lockUntil = Date.now() + 900;
  listEl.value?.querySelector(`[data-day-block="${d}"]`)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
}
/** 스크롤하면서 화면 위쪽에 걸린 날을 활성으로 */
function watchDays() {
  observer?.disconnect();
  observer = null;
  const els = listEl.value?.querySelectorAll('[data-day-block]');
  if (!els?.length || typeof IntersectionObserver === 'undefined') return;
  const visible = new Set();
  observer = new IntersectionObserver((entries) => {
    entries.forEach((e) => {
      const d = Number(e.target.dataset.dayBlock);
      if (e.isIntersecting) visible.add(d); else visible.delete(d);
    });
    if (Date.now() < lockUntil || !visible.size) return;
    const first = Math.min(...visible);
    if (first !== curDay.value) curDay.value = first;
  }, { rootMargin: '-164px 0px -55% 0px' });
  els.forEach((el) => observer.observe(el));
}
watch(curDay, () => { if (res.value) map.whenReady(() => drawMap(false)); });

/** 카드에 마우스를 올리면 지도 마커를 키운다 */
let hotUid = null;
function hoverStop(uid) {
  const prev = markers.get(hotUid);
  prev?.getElement()?.classList.remove('hot');
  prev?.setZIndexOffset(0);
  hotUid = uid;
  const m = markers.get(uid);
  m?.getElement()?.classList.add('hot');
  m?.setZIndexOffset(1000);
}
/** 마커를 누르면 그 장소 카드로 */
function focusStop(uid) {
  const card = listEl.value?.querySelector(`[data-uid="${CSS.escape(uid)}"]`);
  if (!card) return;
  card.scrollIntoView({ behavior: 'smooth', block: 'center' });
  card.classList.add('flash');
  setTimeout(() => card.classList.remove('flash'), 1400);
}
onBeforeUnmount(() => observer?.disconnect());

async function remove() {
  const ok = await confirm.ask({ title: '계획을 삭제할까요?', message: '담아 둔 장소도 함께 사라지고 되돌릴 수 없어요.', okText: '삭제', danger: true });
  if (!ok) return;
  try {
    await plansApi.remove(id.value);
    toast.show('삭제했어요', 'ok');
    router.replace('/plans');
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <main id="plan-view" class="wrap">
    <EmptyBox v-if="error" :em="error.em" :title="error.title" :desc="error.desc">
      <RouterLink class="btn btn-coral" to="/plans">계획 목록으로</RouterLink>
    </EmptyBox>

    <template v-if="res">
      <div v-if="!online" class="offline-banner no-print" role="status">
        📡 지금 오프라인 상태예요. 이 기기에 저장해 둔 내 여행 일정을 보고 있어요.
      </div>
      <div class="page-head">
        <div>
          <h1 class="title"><span class="hand">{{ planLabel }}</span>{{ plan.title }}</h1>
          <p v-if="plan.featured && plan.featuredNote">“{{ plan.featuredNote }}”</p>
          <p>{{ fmtDate(plan.startDate) }} ~ {{ fmtDate(plan.endDate) }} · {{ n }}일 · 👀 {{ (plan.hit ?? 0).toLocaleString() }}
            <small v-if="!res.mine && plan.userName"> · 작성 {{ plan.userName }}</small>
            <span v-if="res.mine"> · ❤️ {{ (plan.likeCount ?? 0).toLocaleString() }}</span>
          </p>
        </div>
        <MascotStroll class="no-print" page="plan-view" :lines="['좋은 일정이다!', '멍! 나도 데려가', '첫날이 제일 설레']" />
        <div class="plan-head-acts no-print" style="display:flex;gap:8px;flex-wrap:wrap">
          <PlanExportMenu :plan="plan" :days="days" :schedule="schedule" :spent="cost.total" :spent-about="cost.about" :total-items="res.items.length" />
          <template v-if="res.mine">
            <RouterLink v-if="online" class="btn btn-coral" :to="`/plans/${id}/edit`">✎ 수정</RouterLink>
            <button v-if="online" class="btn btn-danger" type="button" @click="remove">삭제</button>
          </template>
          <template v-else>
            <button class="btn" type="button" :aria-pressed="Boolean(plan.likedByMe)" :disabled="liking" @click="toggleLike">
              {{ plan.likedByMe ? '❤️' : '🤍' }} 좋아요 {{ (plan.likeCount ?? 0).toLocaleString() }}
            </button>
            <button class="btn btn-coral" type="button" :disabled="copying" @click="copyPlan()">내 계획으로 만들기</button>
          </template>
        </div>
      </div>
    </template>

    <div v-show="res" class="plan-read">
      <div class="plan-main">
        <template v-if="res">
          <section class="plan-summary" aria-label="계획 요약">
            <div class="sum-tags">
              <span v-if="plan.isPublic" class="tag forest">공개</span><span v-else class="tag plain">비공개</span>
              <span class="tag sky">{{ n }}일</span>
              <span v-if="res.mine && offlineCached" class="tag plain no-print" title="오프라인에서도 이 일정을 다시 열 수 있어요">📡 오프라인 보기 가능</span>
            </div>
            <div class="sum-cost">경비 <b>{{ costText(cost) }}</b> / 1인 예산 <b>{{ plan.budget ? won(plan.budget) : '미정' }}</b>
              <small class="muted plan-cost-note">1인 기준<template v-if="costBreakdownText(cost)"> · {{ costBreakdownText(cost) }}</template><template v-if="cost.parking || cost.local"> (통행료·주차비는 차 1대 기준)</template></small>
              <small v-if="unpricedLinks" class="cost-warn">요금을 모르는 지역 간 이동 {{ unpricedLinks }}곳은 경비에 빠져 있어요.</small></div>
            <div class="budget-bar" :class="{ over }"><i :style="{ width: ratio + '%' }"></i></div>
            <p v-if="plan.memo" class="muted sum-memo">{{ plan.memo }}</p>
            <p class="sum-stats">이동 <template v-if="moveTotal.minutes"><b :title="`시내 ${fmtMinutes(moveTotal.localMinutes)} + 도시 간 ${fmtMinutes(moveTotal.intercityMinutes)} (탑승 시간)`">{{ moveTotal.estimated ? '약 ' : '' }}{{ fmtMinutes(moveTotal.minutes) }}</b> · </template>직선 <b>{{ moveTotal.km.toFixed(1) }}km</b><template v-if="cost.intercity + cost.local"> · 교통비 <b>{{ won(cost.intercity + cost.local) }}</b></template> · 장소 <b>{{ res.items.length }}</b>곳
              <small v-if="routeLegs.live.value === false" class="muted"> · 길찾기 정보를 받지 못해 직선거리로 어림잡았어요.</small></p>
            <details v-if="res.mine" class="sum-check no-print">
              <summary>🧳 준비물 체크리스트 보기</summary>
              <PlanChecklistPanel
                :plan-id="plan.planId"
                :start-date="String(plan.startDate || '').slice(0, 10)"
                :default-mode="plan.defaultMode || 'TRANSIT'"
                :offline="!online"
              />
            </details>
          </section>

          <nav class="day-bar no-print" aria-label="날짜로 이동">
            <button v-for="(_, d) in days" :key="d" type="button" :class="{ on: d === curDay }" :style="{ '--c': dayColor(d) }"
                    :aria-current="d === curDay ? 'true' : undefined" @click="selectDay(d)">
              Day {{ d + 1 }} <small>{{ label(d) }}</small>
            </button>
          </nav>
        </template>

        <div v-if="res" ref="listEl" class="plan-days">
          <PlanDaySection
            v-for="(blocks, d) in days" :key="d"
            :d="d" :blocks="blocks" :color="dayColor(d)" :date-label="label(d)" :date-iso="dayIso(d)"
            :plan="plan" :links="links[d]" :transits="transits" :schedule="schedule" :leg-res="legRes"
            :hours-by-no="hoursByNo" :weather="weather[d] || null"
            :origin-day="originDay" :return-day="returnDay" :return-block="returnBlock"
            :active="d === curDay" @hover-stop="hoverStop"
          />
        </div>
      </div>
      <section class="plan-map-col no-print"><div class="plan-map"><div ref="mapEl" class="map"></div></div></section>
    </div>
  </main>
</template>

<style scoped>
/* 계획 보기 : 왼쪽 긴 일정 + 오른쪽 따라오는 지도. 페이지 자체가 스크롤된다 */
.plan-read { display: grid; grid-template-columns: clamp(560px, 55%, 820px) minmax(0, 1fr); gap: 24px; align-items: start; margin-top: 16px; }
.plan-main { min-width: 0; }
.plan-map-col { position: sticky; top: calc(var(--header-h) + 16px); }
.plan-map { position: relative; height: calc(100vh - var(--header-h) - 32px); min-height: 420px; border: var(--bd); border-radius: var(--r-xl); overflow: hidden; box-shadow: var(--ledge), 0 12px 22px rgb(22 73 152 / 12%); background: var(--sky-s); }
.plan-map > .map { position: absolute; inset: 0; }
.plan-summary { display: grid; gap: 8px; padding: 18px 20px; background: var(--lining); border: var(--bd); border-radius: var(--r-xl); box-shadow: var(--ledge); }
.sum-tags { display: flex; gap: 6px; flex-wrap: wrap; }
.sum-cost { font-size: 14px; color: var(--navy); }
.sum-memo { margin: 0; font-size: 13.5px; white-space: pre-wrap; }
.sum-stats { margin: 0; font-size: 13px; color: var(--navy-2); }
.sum-check summary { cursor: pointer; font-weight: 800; font-size: 14px; color: var(--case-d); padding: 4px 0; }
.sum-check :deep(.plan-checklist) { margin-top: 8px; }
.day-bar { position: sticky; top: calc(var(--header-h) + 8px); z-index: 20; display: flex; gap: 6px; flex-wrap: nowrap; overflow-x: auto; scrollbar-width: thin; margin: 14px 0 0; padding: 8px 10px; background: rgb(248 251 255 / 95%); backdrop-filter: blur(6px); border: var(--bd); border-radius: 16px; box-shadow: 0 4px 0 #c3d7f1, 0 8px 16px rgb(22 73 152 / 10%); }
.day-bar button { flex: none; white-space: nowrap; display: inline-flex; align-items: center; gap: 6px; padding: 6px 12px; border: 1.5px solid transparent; border-radius: var(--r-btn); background: transparent; color: var(--navy); font: inherit; font-size: 13.5px; font-weight: 800; cursor: pointer; transition: background-color var(--t-fast), color var(--t-fast), border-color var(--t-fast); }
.day-bar button::before { content: ""; width: 8px; height: 8px; border-radius: 50%; background: var(--c, var(--case)); flex: none; }
.day-bar button small { font-size: 12px; font-weight: 600; opacity: .78; }
.day-bar button:hover { background: var(--case-s); color: var(--case); }
.day-bar button.on { background: var(--case); border-color: var(--case); color: var(--white); box-shadow: 0 3px 0 var(--case-d); }
.day-bar button.on::before { box-shadow: 0 0 0 1.5px var(--white); }
.plan-days { padding: 0 4px 40px; }
.plan-days :deep(.stop-row.flash .stop-card) { animation: stopFlash 1.4s ease; }
@keyframes stopFlash { 0%, 60% { background: var(--mustard-s); box-shadow: 0 0 0 3px var(--go); } 100% { background: var(--white); } }
@media (max-width: 1024px) {
  .plan-read { display: block; }
  .plan-map-col { position: relative; top: 0; margin-top: 16px; }
  .plan-map { height: 360px; }
}
.offline-banner {
  margin-bottom: 12px; padding: 10px 14px; border: 1.5px solid var(--go-d); border-radius: var(--r);
  background: var(--mustard-s); color: var(--navy); font-size: 13.5px; font-weight: 700;
}
</style>
