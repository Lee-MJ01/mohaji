<script setup>
import { computed, onMounted, ref } from 'vue';
import { plansApi } from '@/api/plans';
import { NO_VIEW } from '@/api/views';
import { feedsApi } from '@/api/feeds';
import { useAuthStore } from '@/stores/auth';
import { useLeafletMap } from '@/composables/useLeafletMap';
import { numIcon } from '@/utils/mapIcons';
import { haversineKm } from '@/utils/geo';
import { WEATHER_EMOJI, WEEK_KR, dayColor } from '@/utils/constants';
import { won } from '@/utils/format';
import EmptyBox from '@/components/common/EmptyBox.vue';

// 여행 노트 미리보기 : 로그인하면 가장 가까운 내 계획, 아니면 최신 공개 계획
const auth = useAuthStore();

const sub = ref('로그인하면 내 계획이 나와요');
const detail = ref(null);
const emptyDesc = ref('');
const loaded = ref(false);
const day = ref(0);
const wx = ref(null);
const mapEl = ref(null);
const map = useLeafletMap(mapEl);

const plan = computed(() => detail.value?.plan);
const days = computed(() => {
  const p = plan.value;
  const n = Math.round((new Date(String(p.endDate).slice(0, 10)) - new Date(String(p.startDate).slice(0, 10))) / 86400000) + 1;
  const out = Array.from({ length: Math.max(n, 1) }, () => []);
  detail.value.items.forEach((it) => { if (out[it.dayNo - 1]) out[it.dayNo - 1].push(it); });
  return out;
});
const spent = computed(() => detail.value.items.reduce((a, it) => a + (Number(it.cost) || 0), 0));
const km = computed(() => {
  let sum = 0;
  days.value.forEach((items) => {
    for (let i = 1; i < items.length; i++) {
      const a = items[i - 1]; const b = items[i];
      if (a.latitude && b.latitude) sum += haversineKm([a.latitude, a.longitude], [b.latitude, b.longitude]);
    }
  });
  return sum;
});

async function pickPlan() {
  let p = null;
  if (auth.isLoggedIn) {
    const mine = await plansApi.mine();
    const today = new Date().toISOString().slice(0, 10);
    const upcoming = mine.filter((x) => String(x.endDate) >= today).sort((a, b) => String(a.startDate).localeCompare(String(b.startDate)));
    p = upcoming[0] || mine[0] || null;
    sub.value = p ? '내 계획 중 가장 가까운 일정이에요' : '';
  }
  if (!p) {
    const pub = await plansApi.publicList({ size: 1 });
    p = pub.items[0] || null;
    sub.value = p ? '다른 여행자가 공개한 최신 계획이에요' : '';
  }
  return p;
}

function drawMap() {
  map.clear();
  const pts = [];
  days.value.forEach((items, d) => {
    const line = [];
    items.forEach((it, i) => {
      if (!it.latitude || !it.longitude) return;
      const pt = [it.latitude, it.longitude];
      pts.push(pt); line.push(pt);
      const tip = document.createElement('span');
      tip.textContent = it.title;
      map.addMarker(pt, numIcon(i + 1, dayColor(d)), { tooltip: tip });
    });
    map.addRoute(line, dayColor(d));
  });
  map.fitTo(pts, { padding: [50, 50], maxZoom: 13 });
  map.invalidate();
}

async function loadWeather() {
  const first = detail.value.items.find((it) => it.latitude && it.longitude);
  if (!first) return;
  const q = { lat: first.latitude, lng: first.longitude };
  const [w, s] = await Promise.allSettled([feedsApi.weather(q), feedsApi.sun(q)]);
  wx.value = {
    area: first.sidoName || '여행지',
    days: w.status === 'fulfilled' && w.value.available ? w.value.days.slice(0, 2) : null,
    sun: s.status === 'fulfilled' ? s.value : null,
  };
}

onMounted(async () => {
  try {
    const p = await pickPlan();
    if (!p) { emptyDesc.value = '관광지를 담아 나만의 일정을 만들어 보세요.'; return; }
    detail.value = await plansApi.get(p.planId, NO_VIEW); // 홈 미리보기는 조회로 세지 않는다
    map.whenReady(drawMap);
    loadWeather();
  } catch (e) {
    emptyDesc.value = e.message;
  } finally {
    loaded.value = true;
  }
});
</script>

<template>
  <section id="plan" class="section" style="padding-top:20px">
    <div class="wrap">
      <div class="section-head" data-pop>
        <h2 class="title"><span class="hand">순서는 손으로 쓱쓱</span>나의 여행 노트</h2>
        <span class="muted">{{ sub }}</span>
      </div>
      <EmptyBox v-if="loaded && !detail" em="🧳" title="아직 보여 드릴 계획이 없어요" :desc="emptyDesc">
        <RouterLink class="btn btn-coral" to="/plans/new">+ 첫 계획 만들기</RouterLink>
      </EmptyBox>
      <div v-show="detail" class="note" data-pop>
        <div v-if="detail" class="page">
          <h3>{{ plan.title }} ☀</h3>
          <div class="dayt">
            <button v-for="(_, d) in days.slice(0, 5)" :key="d" type="button" :class="{ on: d === day }" :style="{ '--c': dayColor(d) }" @click="day = d">Day {{ d + 1 }}</button>
          </div>
          <div class="todo">
            <template v-if="days[day].length">
              <div v-for="(it, i) in days[day]" :key="it.itemId" class="it" :style="{ '--c': dayColor(day) }">
                <span class="n">{{ i + 1 }}</span>
                <div><b>{{ it.title }}</b><small>{{ it.visitTime ? String(it.visitTime).slice(0, 5) : '시간 미정' }}</small></div>
                <span v-if="it.cost" class="cost">{{ won(it.cost) }}</span>
              </div>
            </template>
            <p v-else class="muted" style="padding:6px 0">이 날은 아직 비어 있어요.</p>
          </div>
          <div class="total">총 경비 <u>{{ won(spent) }}</u> · 이동 <u>{{ km.toFixed(1) }}km</u></div>
          <div class="note-actions">
            <RouterLink class="btn btn-coral btn-sm" :to="`/plans/${plan.planId}`">플래너 열기</RouterLink>
            <RouterLink v-if="detail.mine" class="btn btn-sm" :to="`/plans/${plan.planId}/edit`">✎ 수정</RouterLink>
          </div>
        </div>
        <div class="map-side">
          <div ref="mapEl" class="map"></div>
          <div v-if="wx" class="wx-card">
            <b>{{ wx.area }} 날씨</b><br>
            <template v-if="wx.days">
              {{ wx.days.map((d) => `${WEEK_KR[new Date(d.date + 'T00:00:00').getDay()]} ${WEATHER_EMOJI[String(d.icon).slice(0, 2)] || ''} ${d.max}°`).join(' · ') }}<br>
            </template>
            <template v-else><span class="muted">날씨는 키 설정 후 볼 수 있어요</span><br></template>
            <template v-if="wx.sun">🌅 {{ wx.sun.sunrise }} 🌇 {{ wx.sun.sunset }}</template>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>
