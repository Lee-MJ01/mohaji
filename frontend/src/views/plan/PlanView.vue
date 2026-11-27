<script setup>
import { computed, nextTick, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { plansApi } from '@/api/plans';
import { useEngagedView } from '@/composables/useEngagedView';
import { feedsApi } from '@/api/feeds';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { useLeafletMap } from '@/composables/useLeafletMap';
import { handleApiError } from '@/utils/apiError';
import { numIcon } from '@/utils/mapIcons';
import { WEATHER_EMOJI, dayColor } from '@/utils/constants';
import { fmtDate, fmtShort, won } from '@/utils/format';
import { WEEK, addDays, dayKm, daysBetween, toDate, iso } from '@/utils/plan';
import EmptyBox from '@/components/common/EmptyBox.vue';

// 계획 보기 (읽기 전용) : Day 목록 + 지도, 소유자에게만 수정·삭제, 공유 링크 복사
const route = useRoute();
const router = useRouter();
const confirm = useConfirmStore();
const toast = useToastStore();

const res = ref(null);
const error = ref(null);
const sheetOpen = ref(false);
const curDay = ref(0);
const weather = ref({}); // dayIndex -> { text, title }
const mapEl = ref(null);
const listEl = ref(null);
const map = useLeafletMap(mapEl);
const id = computed(() => Number(route.params.id));

const plan = computed(() => res.value.plan);
const n = computed(() => daysBetween(plan.value.startDate, plan.value.endDate));
const days = computed(() => {
  const out = Array.from({ length: n.value }, () => []);
  res.value.items.forEach((it) => out[it.dayNo - 1]?.push(it));
  return out;
});
const spent = computed(() => res.value.items.reduce((a, it) => a + (Number(it.cost) || 0), 0));
const ratio = computed(() => (plan.value.budget > 0 ? Math.min(100, (spent.value / plan.value.budget) * 100) : 0));
const over = computed(() => plan.value.budget > 0 && spent.value > plan.value.budget);
const totalKm = computed(() => days.value.reduce((a, d) => a + dayKm(d), 0));
const label = (d) => { const dt = toDate(addDays(String(plan.value.startDate).slice(0, 10), d)); return `${fmtShort(iso(dt))} (${WEEK[dt.getDay()]})`; };

function drawMap() {
  map.clear();
  const bounds = [];
  days.value.forEach((items, d) => {
    const pts = [];
    items.forEach((it, i) => {
      if (!it.latitude || !it.longitude) return;
      const pt = [it.latitude, it.longitude];
      pts.push(pt); bounds.push(pt);
      const tip = document.createElement('span');
      tip.textContent = it.title;
      map.addMarker(pt, numIcon(i + 1, dayColor(d)), { tooltip: tip });
    });
    map.addRoute(pts, dayColor(d));
  });
  map.fitTo(bounds, { padding: [60, 60], maxZoom: 14 });
  map.invalidate();
}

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

async function load() {
  res.value = null;
  error.value = null;
  try {
    res.value = await plansApi.get(id.value);
    document.title = `${plan.value.title} · EnjoyTrip`;
    await nextTick();
    map.whenReady(drawMap);
    loadWeather();
  } catch (e) {
    error.value = {
      em: e.status === 403 ? '🔒' : '🧭',
      title: e.status === 403 ? '비공개 계획이에요' : e.status === 404 ? '계획을 찾을 수 없어요' : '계획을 불러오지 못했어요',
      desc: e.status === 403 ? '글쓴이가 공개로 바꾸면 볼 수 있어요.' : e.message,
    };
  }
}
watch(id, () => { if (route.name === 'plan-view') load(); }, { immediate: true });
useEngagedView('plans', id, computed(() => res.value?.plan?.planId === id.value));

function selectDay(d) {
  curDay.value = d;
  listEl.value?.querySelector(`[data-day-block="${d}"]`)?.scrollIntoView({ block: 'start' });
}
function toggleSheet() { sheetOpen.value = !sheetOpen.value; map.invalidate(); }

async function share() {
  try {
    await navigator.clipboard.writeText(location.href);
    toast.show('링크를 복사했어요', 'ok');
  } catch {
    toast.show('링크를 복사하지 못했어요. 주소창의 주소를 직접 복사해 주세요.', 'err');
  }
}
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
      <div class="page-head">
        <div>
          <h1 class="title"><span class="hand">{{ res.mine ? '내 여행 계획' : `${plan.userName} 님의 여행` }}</span>{{ plan.title }}</h1>
          <p>{{ fmtDate(plan.startDate) }} ~ {{ fmtDate(plan.endDate) }} · {{ n }}일 · 👀 {{ (plan.hit ?? 0).toLocaleString() }}</p>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap">
          <button class="btn" type="button" @click="share">🔗 공유 링크 복사</button>
          <template v-if="res.mine">
            <RouterLink class="btn btn-coral" :to="`/plans/${id}/edit`">✎ 수정</RouterLink>
            <button class="btn btn-danger" type="button" @click="remove">삭제</button>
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
          </div>
          <div style="font-size:13px">경비 <b>{{ won(spent) }}</b> / 예산 <b>{{ plan.budget ? won(plan.budget) : '미정' }}</b></div>
          <div class="budget-bar" :class="{ over }"><i :style="{ width: ratio + '%' }"></i></div>
          <p class="muted" style="font-size:13px;white-space:pre-wrap">{{ plan.memo || '' }}</p>
        </div>
        <div v-if="res" class="day-tabs">
          <button v-for="(_, d) in days" :key="d" type="button" :class="{ on: d === curDay }" :style="{ '--c': dayColor(d) }" @click="selectDay(d)">Day {{ d + 1 }}</button>
        </div>
        <div v-if="res" ref="listEl" class="day-list">
          <div v-for="(items, d) in days" :key="d" class="day-block" :data-day-block="d" :style="{ '--c': dayColor(d) }">
            <h4>
              <i></i>Day {{ d + 1 }} · {{ label(d) }}<small>{{ items.length }}곳</small>
              <span v-if="weather[d]" :title="weather[d].title" style="font-size:13px;font-weight:600">{{ weather[d].text }}</span>
            </h4>
            <template v-if="items.length">
              <div v-for="(it, i) in items" :key="it.itemId" class="stop" :style="{ '--c': dayColor(d), cursor: 'default' }">
                <span class="n">{{ i + 1 }}</span>
                <img v-if="it.firstImage1" :src="it.firstImage1" alt="" @error="$event.target.style.visibility = 'hidden'">
                <img v-else alt="" style="visibility:hidden">
                <div>
                  <b><RouterLink :to="`/attractions/${it.attractionNo}`">{{ it.title }}</RouterLink></b>
                  <small>{{ it.visitTime ? String(it.visitTime).slice(0, 5) : '시간 미정' }}{{ it.cost ? ' · ' + won(it.cost) : '' }}</small>
                </div>
                <span></span>
                <div v-if="it.memo" class="stop-detail" style="grid-template-columns:1fr"><span class="muted" style="font-size:13px">📝 {{ it.memo }}</span></div>
              </div>
            </template>
            <p v-else class="muted" style="font-size:13px;padding:6px">담긴 장소가 없어요.</p>
          </div>
        </div>
        <div v-if="res" class="planner-foot"><span>이동 <b>{{ totalKm.toFixed(1) }}km</b> · 장소 <b>{{ res.items.length }}</b>곳</span></div>
      </aside>
      <section class="planner-map"><div ref="mapEl" class="map"></div></section>
    </div>
  </main>
</template>
