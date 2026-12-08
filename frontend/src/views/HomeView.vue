<script setup>
import { onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { regionsApi } from '@/api/regions';
import { plansApi } from '@/api/plans';
import { useToastStore } from '@/stores/toast';
import { fmtShort } from '@/utils/format';
import EmptyBox from '@/components/common/EmptyBox.vue';

// 인기 지역 (시·도 코드는 관광공사 기준)
const POPULAR = [
  { sidoCode: 1, name: '서울', sub: '서울' }, { sidoCode: 6, name: '부산', sub: '부산' }, { sidoCode: 39, name: '제주', sub: '제주' },
  { sidoCode: 32, name: '강릉', sub: '강원' }, { sidoCode: 35, name: '경주', sub: '경북' }, { sidoCode: 38, name: '여수', sub: '전남' },
];
const DAY_MS = 86400000;

const ymd = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
const addDays = (d, n) => { const c = new Date(d); c.setDate(c.getDate() + n); return c; };
const today = new Date();

const router = useRouter();
const toast = useToastStore();

const sidos = ref([]);
const sido = ref('');
const start = ref(ymd(addDays(today, 7)));
const end = ref(ymd(addDays(today, 9)));
const plans = ref(null);
const brokenImages = ref(new Set());

function startPlan() {
  if (!start.value || !end.value) { toast.show('여행 날짜를 골라 주세요.', 'err'); return; }
  if (end.value < start.value) { toast.show('도착일은 출발일보다 빠를 수 없어요.', 'err'); return; }
  const query = {};
  if (sido.value) query.sido = sido.value;
  query.start = start.value;
  query.end = end.value;
  router.push({ name: 'plan-new', query });
}

const dayCount = (p) => Math.round((new Date(p.endDate) - new Date(p.startDate)) / DAY_MS) + 1;

onMounted(() => {
  regionsApi.sidos().then((s) => { sidos.value = s || []; }).catch(() => {});
  plansApi.publicList({ page: 1, size: 3, sort: 'views' })
    .then((r) => { plans.value = (r?.items || []).slice(0, 3); })
    .catch(() => { plans.value = []; });
});
</script>

<template>
  <main id="home">
    <!-- 1. 계획 시작 -->
    <section class="hero">
      <div class="wrap">
        <h1>어디로 가세요?</h1>
        <p class="lead">지역과 날짜만 고르면 계획 만들기가 시작돼요.</p>
        <form class="searchbar" @submit.prevent="startPlan">
          <select name="region" v-model="sido" aria-label="지역">
            <option value="">어느 지역? (나중에 골라도 돼요)</option>
            <option v-for="s in sidos" :key="s.sidoCode" :value="s.sidoCode">{{ s.sidoName }}</option>
          </select>
          <input name="start-date" v-model="start" type="date" aria-label="출발일">
          <input name="end-date" v-model="end" type="date" :min="start" aria-label="도착일">
          <button class="btn btn-coral" type="submit">계획 시작</button>
        </form>
        <p style="margin-top:14px"><RouterLink class="link-arrow" to="/ai">AI에게 맡기기 →</RouterLink></p>
      </div>
    </section>

    <!-- 2. 예시 계획 -->
    <section class="section">
      <div class="wrap">
        <div class="section-head"><h2 class="title"><span class="hand">다른 여행자들의 계획</span>이렇게 계획해 보세요</h2></div>
        <div v-if="!plans" class="tickets">
          <div v-for="n in 3" :key="n" class="sk-card skeleton" style="height:150px"></div>
        </div>
        <EmptyBox v-else-if="!plans.length" em="🧳" title="아직 공개된 계획이 없어요">
          <RouterLink class="link-arrow" to="/ai">AI 도우미로 만들어 보기</RouterLink>
        </EmptyBox>
        <div v-else class="tickets">
          <RouterLink v-for="p in plans" :key="p.planId" class="ticket" :to="`/plans/${p.planId}`">
            <div class="ph">
              <img v-if="p.thumbnail && !brokenImages.has(p.thumbnail)" :src="p.thumbnail" :alt="p.title"
                   loading="lazy" width="140" height="100" @error="brokenImages.add(p.thumbnail)">
              <div v-else class="noimg">NO IMAGE</div>
            </div>
            <div class="bd">
              <b>{{ p.title }}</b>
              <div class="meta">
                <span>📅 {{ fmtShort(p.startDate) }} – {{ fmtShort(p.endDate) }} ({{ dayCount(p) }}일)</span>
                <span v-if="p.sidoName">📍 {{ p.sidoName }}</span>
                <span v-else-if="p.itemCount != null">📍 {{ p.itemCount }}곳</span>
              </div>
            </div>
          </RouterLink>
        </div>
      </div>
    </section>

    <!-- 3. 인기 지역 -->
    <section class="section" style="padding-top:0">
      <div class="wrap">
        <div class="section-head"><h2 class="title"><span class="hand">많이 찾는 곳</span>인기 지역</h2>
          <RouterLink class="link-arrow" to="/attractions">전체 보기 →</RouterLink></div>
        <div class="passes">
          <RouterLink v-for="r in POPULAR" :key="r.name" class="pass" :to="{ path: '/attractions', query: { sidoCode: r.sidoCode } }">
            <div class="l"><small>{{ r.sub }}</small><b>{{ r.name }}</b></div>
            <div class="r">GO</div>
          </RouterLink>
        </div>
      </div>
    </section>
  </main>
</template>

<style scoped>
.hero .searchbar { flex-wrap: wrap; }
.hero .searchbar select { max-width: 280px; }
@media (max-width: 640px) {
  .hero .searchbar select, .hero .searchbar input, .hero .searchbar .btn { max-width: none; width: 100%; }
}
</style>
