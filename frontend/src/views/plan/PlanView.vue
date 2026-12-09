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
import { PLACE_KINDS, RETURN, WEEK, addDays, dayItems, dayKm, daysBetween, daysFromDetail, isCustom, kakaoPlaceUrl, linksByUid, modeOf, prevBlock, returnPlace, toDate, iso, withEndpoints } from '@/utils/plan';
import { planCopyPath, resumePlanCopy } from '@/utils/planCopy';
import { buildLegs, effectiveLeg, estimateMinutes, fmtMinutes, legKm, routeSummary } from '@/utils/route';
import { buildSchedule, fmtClock } from '@/utils/schedule';
import { checkHoursWarning } from '@/utils/hours';
import { useRouteLegs } from '@/composables/useRouteLegs';
import { transitFareTotal, transitLine, transitStaleReason, transitsByBlock } from '@/utils/transit';
import { isPlanCachedOffline } from '@/utils/pwa';
import EmptyBox from '@/components/common/EmptyBox.vue';
import ExternalMapLinks from '@/components/common/ExternalMapLinks.vue';
import PlanExportMenu from '@/components/plan/PlanExportMenu.vue';
import PlanChecklistPanel from '@/components/plan/PlanChecklistPanel.vue';

// 계획 보기 (읽기 전용) : Day 목록 + 지도, 소유자에게만 수정·삭제, 공유 링크 복사
const route = useRoute();
const router = useRouter();
const confirm = useConfirmStore();
const toast = useToastStore();
const auth = useAuthStore();

const res = ref(null);
const error = ref(null);
const sheetOpen = ref(false);
const curDay = ref(0);
const weather = ref({}); // dayIndex -> { text, title }
const hoursByNo = ref({}); // attractionNo -> AttractionHours (F4·D6)
const mapEl = ref(null);
const listEl = ref(null);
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
const startOf = (blocks, b) => blocks.slice(0, b).reduce((a, x) => a + x.items.length, 1);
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
const spent = computed(() => res.value.items.reduce((a, it) => a + (Number(it.cost) || 0), 0) + transitFare.value);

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
  gapMinutes: (uid) => {
    for (let d = 0; d < aug.value.length; d++) {
      const b = aug.value[d].findIndex((x) => x.uid === uid);
      if (b < 0) continue;
      const prev = augLinks.value[d][b]?.prev;
      const km = prev ? legKm(prev.items[prev.items.length - 1], aug.value[d][b].items[0]) : null;
      return km == null ? 0 : estimateMinutes(km, 'CAR');
    }
    return 0;
  },
}));
function stopTime(it) {
  const t = schedule.value.items[it.uid];
  if (!t) return '시간 미정';
  return [`${t.fixed ? '🔒' : ''}${fmtClock(t.arrive)} 도착`, t.night ? '숙박' : t.stay ? fmtMinutes(t.stay) : '잠깐',
    t.late ? `⚠ ${fmtMinutes(t.late)} 늦음` : ''].filter(Boolean).join(' · ');
}
/** 출발지·귀가지 시각 */
const endTime = (uid, key) => { const t = schedule.value.items[uid]; return t ? ` · ${fmtClock(t[key])}` : ''; };
const prevName = (p) => (p?.endpoint ? `🏠 ${p.items[0]?.title}` : p?.name || '');
const blockTime = (blk) => {
  const s = schedule.value.blocks[blk.uid];
  return s?.start != null ? `⏱ ${fmtClock(s.start)}–${fmtClock(s.end)} · ` : '';
};

const dayIso = (d) => addDays(String(plan.value.startDate).slice(0, 10), d);
const stopHoursWarn = (it, d) => checkHoursWarning(it?.attractionNo ? hoursByNo.value[it.attractionNo] : null, dayIso(d), schedule.value.items[it.uid]);
const staleText = (t, prev, blk, d) => ({ region: '⚠ 블록 순서가 바뀌었어요', date: '⚠ 교통편 날짜가 이 날과 맞지 않아요' })[transitStaleReason(t, prev, blk, dayIso(d))];

const transitMeta = (t) => [t.minutes != null ? fmtMinutes(t.minutes) : '', t.fare ? won(t.fare) : ''].filter(Boolean).join(' · ');
const ratio = computed(() => (plan.value.budget > 0 ? Math.min(100, (spent.value / plan.value.budget) * 100) : 0));
const over = computed(() => plan.value.budget > 0 && spent.value > plan.value.budget);
const totalKm = computed(() => days.value.reduce((a, d) => a + dayKm(dayItems(d)), 0));
const moveTotal = computed(() => {
  const vals = Object.values(legRes.value.inner);
  return {
    min: vals.reduce((a, r) => a + (r?.minutes || 0), 0),
    estimated: vals.some((r) => r?.estimated),
    count: vals.length,
  };
});
function legLine(r) {
  if (!r) return '';
  const m = modeOf(r.mode);
  const how = r.chosen ? routeSummary(r) : '';
  const head = how ? (how.startsWith('🚇') || how.startsWith('🚌') ? how : `${m.em} ${how}`) : `${m.em} ${m.name}`;
  const km = r.meters != null ? ` · ${(r.meters / 1000).toFixed(1)}km` : '';
  const fare = r.fare ? ` · ${won(r.fare)}` : '';
  return `${head} · ${r.estimated ? '약 ' : ''}${fmtMinutes(r.minutes)}${km}${fare}`;
}
const label = (d) => { const dt = toDate(addDays(String(plan.value.startDate).slice(0, 10), d)); return `${fmtShort(iso(dt))} (${WEEK[dt.getDay()]})`; };

// 받아 온 길찾기 경로가 있으면 실선, 아직 없거나 추정이면 점선 직선 (편집기와 같은 규칙)
function drawLeg(r, color, extra = {}) {
  if (!r?.path || r.path.length < 2) return false;
  map.addRoute(r.path, color, r.estimated ? extra : { dashArray: null, opacity: 0.85, ...extra });
  return true;
}

function drawMap(fit = true) {
  map.clear();
  const bounds = [];
  aug.value.forEach((blocks, d) => {
    let n = 0;
    const color = dayColor(d);
    const mark = (pt, icon, text) => {
      const tip = document.createElement('span');
      tip.textContent = text || '';
      map.addMarker(pt, icon, { tooltip: tip });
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
        else mark([it.latitude, it.longitude], numIcon(n, dayColor(d), isCustom(it)), it.title);
      });
    });
    // 역·터미널까지 가는 길 (앞 장소 → 출발역, 도착역 → 첫 장소)
    blocks.forEach((blk) => Object.values(legRes.value.access[blk.uid] || {}).forEach((r) => drawLeg(r, color, { weight: 3 })));
    // 블록 안 : 장소 사이 경로선 · 블록 사이(도시 간 이동) : 역·공항 또는 장소끼리 점선 직선
    let prev = null;
    blocks.forEach((blk) => blk.items.forEach((it, i) => {
      if (!it.latitude || !it.longitude) return;
      const here = [it.latitude, it.longitude];
      const drawn = i > 0 && drawLeg(legRes.value.inner[it.uid], color);
      if (!drawn && prev) {
        const t = i === 0 ? transits.value[blk.uid] : null;
        const hop = t?.fromLat != null && t?.toLat != null ? [[t.fromLat, t.fromLng], [t.toLat, t.toLng]] : [prev, here];
        map.addRoute(hop, color, { weight: 3, opacity: 0.6 });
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
  hoursByNo.value = {};
  try {
    const detail = await plansApi.get(id.value);
    if (version !== loadVersion || !isCurrentPlan(detail.plan.planId)) return;
    res.value = detail;
    document.title = `${plan.value.title} · EnjoyTrip`;
    offlineCached.value = detail.mine ? await isPlanCachedOffline(detail.plan.planId) : false;
    await nextTick();
    map.whenReady(drawMap);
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

function selectDay(d) {
  curDay.value = d;
  listEl.value?.querySelector(`[data-day-block="${d}"]`)?.scrollIntoView({ block: 'start' });
}
function toggleSheet() { sheetOpen.value = !sheetOpen.value; map.invalidate(); }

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
        <div class="plan-head-acts no-print" style="display:flex;gap:8px;flex-wrap:wrap">
          <PlanExportMenu :plan="plan" :days="days" :schedule="schedule" :spent="spent" :total-items="res.items.length" />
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

    <div v-show="res" class="planner">
      <aside id="sheet" class="planner-side" :class="{ expanded: sheetOpen }">
        <button class="sheet-handle" type="button" aria-label="목록 펼치기" @click="toggleSheet"></button>
        <div v-if="res" class="planner-head">
          <div style="display:flex;gap:6px;flex-wrap:wrap">
            <span v-if="plan.isPublic" class="tag forest">공개</span><span v-else class="tag plain">비공개</span>
            <span class="tag sky">{{ n }}일</span>
            <span v-if="res.mine && offlineCached" class="tag plain no-print" title="오프라인에서도 이 일정을 다시 열 수 있어요">📡 오프라인 보기 가능</span>
          </div>
          <div style="font-size:13px">경비 <b>{{ won(spent) }}</b> / 예산 <b>{{ plan.budget ? won(plan.budget) : '미정' }}</b>
            <small v-if="transitFare" class="muted"> (도시 간 교통비 {{ won(transitFare) }} 포함)</small></div>
          <div class="budget-bar" :class="{ over }"><i :style="{ width: ratio + '%' }"></i></div>
          <p class="muted" style="font-size:13px;white-space:pre-wrap">{{ plan.memo || '' }}</p>
        </div>
        <div v-if="res" class="day-tabs">
          <button v-for="(_, d) in days" :key="d" type="button" :class="{ on: d === curDay }" :style="{ '--c': dayColor(d) }" @click="selectDay(d)">Day {{ d + 1 }}</button>
        </div>
        <div v-if="res" ref="listEl" class="day-list">
          <div v-for="(blocks, d) in days" :key="d" class="day-block" :data-day-block="d" :style="{ '--c': dayColor(d) }">
            <h4>
              <i></i>Day {{ d + 1 }} · {{ label(d) }}<small>{{ dayItems(blocks).length }}곳</small>
              <span v-if="weather[d]" :title="weather[d].title" style="font-size:13px;font-weight:600">{{ weather[d].text }}</span>
            </h4>
            <p v-if="originDay === d" class="endpoint-stop" :title="plan.origin.addr || ''">
              <span class="ep-ic" aria-hidden="true">🏠</span><b>{{ plan.origin.name }}</b> 출발<small>{{ endTime('@origin', 'depart') }}</small>
            </p>
            <div v-for="(blk, b) in blocks" :key="blk.uid" class="region-block" :style="{ '--c': dayColor(d) }">
              <div v-if="links[d][b].prev && !links[d][b].same" class="region-link" :class="{ empty: !transits[blk.uid] }">
                <template v-if="transits[blk.uid]">
                  <span>{{ transitLine(transits[blk.uid]) }}</span>
                  <small>{{ staleText(transits[blk.uid], links[d][b].prev, blk, d) || transitMeta(transits[blk.uid]) }}</small>
                  <small v-if="schedule.blocks[blk.uid]?.leaveBy != null && !staleText(transits[blk.uid], links[d][b].prev, blk, d)" class="access">
                    ↳ {{ fmtClock(schedule.blocks[blk.uid].leaveBy) }}까지 {{ transits[blk.uid].fromName || '출발지' }}로 출발{{ legRes.access[blk.uid]?.in ? ` (${fmtMinutes(legRes.access[blk.uid].in.minutes)})` : '' }}
                  </small>
                  <small v-if="legRes.access[blk.uid]?.out && !staleText(transits[blk.uid], links[d][b].prev, blk, d)" class="access">
                    ↳ {{ transits[blk.uid].toName || '도착지' }} → {{ blk.items[0]?.title || blk.name }} · {{ legLine(legRes.access[blk.uid].out) }}
                  </small>
                </template>
                <span v-else>🧭 {{ prevName(links[d][b].prev) }} → {{ blk.name }}</span>
              </div>
              <div class="block-head" style="cursor:default">
                <b>📍 {{ blk.name }}<small v-if="b === 0 && links[d][b].same"> (이어서)</small></b>
                <small class="meta"><b class="block-time">{{ blockTime(blk) }}</b>{{ blk.items.length }}곳 · {{ modeOf(blk.mode || plan.defaultMode).em }} {{ modeOf(blk.mode || plan.defaultMode).name }}</small>
              </div>
              <template v-for="(it, i) in blk.items" :key="it.itemId">
                <div v-if="i > 0 && legRes.inner[it.uid]" class="leg readonly-leg" :class="{ est: legRes.inner[it.uid].estimated }">
                  <span>{{ legLine(legRes.inner[it.uid]) }}</span>
                  <ExternalMapLinks class="no-print" :to="it" :from="blk.items[i - 1]" :mode="legRes.inner[it.uid].mode" label="" compact />
                </div>
                <div class="stop" :style="{ '--c': dayColor(d), cursor: 'default' }">
                  <span class="n">{{ startOf(blocks, b) + i }}</span>
                  <img v-if="it.firstImage1" :src="it.firstImage1" alt="" @error="$event.target.style.visibility = 'hidden'">
                  <span v-else-if="isCustom(it)" class="stop-kind">{{ PLACE_KINDS[it.place.kind]?.em || '📍' }}</span>
                  <img v-else alt="" style="visibility:hidden">
                  <div>
                    <b v-if="isCustom(it)"><a v-if="kakaoPlaceUrl(it)" :href="kakaoPlaceUrl(it)" target="_blank" rel="noopener noreferrer">{{ it.title }}</a><template v-else>{{ it.title }}</template><em class="custom-badge">직접</em></b>
                    <b v-else><RouterLink :to="`/attractions/${it.attractionNo}`">{{ it.title }}</RouterLink></b>
                    <small>{{ stopTime(it) }}{{ it.cost ? ' · ' + won(it.cost) : '' }}</small>
                    <small v-if="stopHoursWarn(it, d).closedWarning" class="hours-warn" :title="stopHoursWarn(it, d).restDate || '휴무일 안내'">
                      ⚠ {{ stopHoursWarn(it, d).closedWarning }}<template v-if="stopHoursWarn(it, d).restDate"> ({{ stopHoursWarn(it, d).restDate }})</template>
                    </small>
                    <small v-if="stopHoursWarn(it, d).breakWarning" class="hours-warn break" :title="stopHoursWarn(it, d).openHours || '브레이크타임 안내'">
                      ⏰ {{ stopHoursWarn(it, d).breakWarning }}
                    </small>
                  </div>
                  <span></span>
                  <div v-if="it.memo" class="stop-detail" style="grid-template-columns:1fr"><span class="muted" style="font-size:13px">📝 {{ it.memo }}</span></div>
                  <div class="stop-ext-row no-print">
                    <ExternalMapLinks :to="it" :from="i > 0 ? blk.items[i - 1] : null" :mode="legRes.inner[it.uid]?.mode || blk.mode || plan.defaultMode" label="🧭 길찾기" compact />
                  </div>
                </div>
              </template>
            </div>
            <template v-if="returnDay === d">
              <div v-if="returnBlock" class="region-link" :class="{ empty: !transits.RETURN }">
                <template v-if="transits.RETURN"><span>{{ transitLine(transits.RETURN) }}</span><small>{{ transitMeta(transits.RETURN) }}</small></template>
                <span v-else>🧭 {{ blocks[blocks.length - 1]?.name }} → 🏠 {{ returnPlace(plan).name }}</span>
              </div>
              <div v-else-if="legRes.inner['@return']" class="leg readonly-leg" :class="{ est: legRes.inner['@return'].estimated }">
                <span>{{ legLine(legRes.inner['@return']) }}</span>
              </div>
              <p class="endpoint-stop" :title="returnPlace(plan).addr || ''">
                <span class="ep-ic" aria-hidden="true">🏁</span><b>{{ returnPlace(plan).name }}</b> 도착<small>{{ endTime('@return', 'arrive') }}</small>
              </p>
            </template>
            <p v-if="!blocks.length" class="muted" style="font-size:13px;padding:6px">담긴 장소가 없어요.</p>
          </div>
        </div>
        <div v-if="res" class="planner-foot">
          <span>이동 <template v-if="moveTotal.count"><b>{{ moveTotal.estimated ? '약 ' : '' }}{{ fmtMinutes(moveTotal.min) }}</b> · </template>직선 <b>{{ totalKm.toFixed(1) }}km</b> · 장소 <b>{{ res.items.length }}</b>곳</span>
          <small v-if="routeLegs.live.value === false" class="muted">길찾기 정보를 받지 못해 직선거리로 어림잡았어요.</small>
        </div>
      </aside>
      <section class="planner-map no-print"><div ref="mapEl" class="map"></div></section>
    </div>

    <PlanChecklistPanel
      v-if="res && res.mine"
      :plan-id="plan.planId"
      :start-date="String(plan.startDate || '').slice(0, 10)"
      :default-mode="plan.defaultMode || 'TRANSIT'"
      :offline="!online"
    />
  </main>
</template>

<style scoped>
.readonly-leg { cursor: default; justify-content: space-between; gap: 6px; flex-wrap: wrap; }
.stop-ext-row { grid-column: 1 / -1; padding-top: 4px; border-top: 1px dashed var(--line); }
.offline-banner {
  margin-bottom: 12px; padding: 10px 14px; border: var(--bd); border-radius: var(--r);
  background: var(--yellow); font-size: 13.5px; font-weight: 700;
}
</style>
