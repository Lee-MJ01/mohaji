<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { regionsApi } from '@/api/regions';
import { plansApi } from '@/api/plans';
import { useToastStore } from '@/stores/toast';
import { fmtShort } from '@/utils/format';
import EmptyBox from '@/components/common/EmptyBox.vue';

// 인기 지역 (시·도 코드는 관광공사 기준)
const POPULAR = [
  { sidoCode: 1, name: '서울' }, { sidoCode: 6, name: '부산' }, { sidoCode: 39, name: '제주' },
  { sidoCode: 32, name: '강릉' }, { sidoCode: 35, name: '경주' }, { sidoCode: 38, name: '여수' },
];
const PLAN_TABS = [
  { key: 'featured', label: '⭐ 운영자 추천' },
  { key: 'popular', label: '❤️ 좋아요 많은 계획' },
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
const showcase = ref(null);
const recentPlans = ref(null);
const planTab = ref('featured');
const plans = computed(() => showcase.value ? showcase.value[planTab.value] : recentPlans.value);
const popularRegions = ref(null);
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

async function loadPlans() {
  try {
    const result = await plansApi.showcase();
    if (result.featured.length || result.popular.length) {
      planTab.value = result.featured.length ? 'featured' : 'popular';
      showcase.value = result;
      return;
    }
  } catch { /* 추천 목록을 받지 못하면 조회수순으로 보여 준다. */ }
  try {
    const result = await plansApi.publicList({ page: 1, size: 3, sort: 'views' });
    recentPlans.value = result.items;
  } catch {
    recentPlans.value = [];
  }
}

function moveTab(event) {
  const index = PLAN_TABS.findIndex(({ key }) => key === planTab.value);
  const nextIndex = { ArrowLeft: 1 - index, ArrowRight: 1 - index, Home: 0, End: 1 }[event.key];
  if (nextIndex === undefined) return;
  event.preventDefault();
  planTab.value = PLAN_TABS[nextIndex].key;
  document.getElementById(`showcase-${planTab.value}`)?.focus();
}

const flames = (score) => '🔥'.repeat(score >= 80 ? 3 : score >= 50 ? 2 : score >= 20 ? 1 : 0);
function interestText({ plan, ai, search, view }) {
  return [plan && `계획 ${plan}`, ai && `AI 문의 ${ai}`, (search + view) && `찾아봄 ${search + view}`]
    .filter(Boolean).join(' · ');
}

onMounted(() => {
  regionsApi.sidos().then((s) => { sidos.value = s || []; }).catch(() => {});
  loadPlans();
  regionsApi.popular({ limit: 6 }).then((items) => { popularRegions.value = items; }).catch(() => {
    popularRegions.value = POPULAR.map((r, i) => ({ ...r, rank: i + 1, sample: true }));
  });
});
</script>

<template>
  <main id="home">
    <!-- 1. 계획 시작 -->
    <section class="hero">
      <div class="wrap hero-grid">
        <div class="hero-left">
          <h1>어디로 가세요?</h1>
          <p class="lead">지역과 날짜만 고르면 계획 만들기가 시작돼요.</p>
          <form class="searchbar" @submit.prevent="startPlan">
            <select name="region" v-model="sido" aria-label="지역">
              <option value="">어느 지역? (나중에 골라도 돼요)</option>
              <option v-for="s in sidos" :key="s.sidoCode" :value="s.sidoCode">{{ s.sidoName }}</option>
            </select>
            <div class="date-range">
              <label class="date-field" for="home-start-date">
                <span>출발</span>
                <input id="home-start-date" name="start-date" v-model="start" type="date">
              </label>
              <span class="date-sep" aria-hidden="true">~</span>
              <label class="date-field" for="home-end-date">
                <span>도착</span>
                <input id="home-end-date" name="end-date" v-model="end" type="date" :min="start">
              </label>
            </div>
            <button class="btn btn-coral" type="submit">계획 시작</button>
          </form>
        </div>
        <aside class="pick-start" aria-labelledby="pick-title">
          <h2 id="pick-title" class="title"><span class="hand">아직 못 정했다면</span>어디로 갈지부터 정해 봐요</h2>
          <RouterLink class="pick-choice" to="/taste">
            <span aria-hidden="true">🎮</span>
            <span><b>취향 게임으로 찾기</b><small>12문제 밸런스 게임, 1분이면 끝나요</small></span>
            <span aria-hidden="true">→</span>
          </RouterLink>
          <RouterLink class="pick-choice" to="/ai?mode=form">
            <span aria-hidden="true">💬</span>
            <span><b>AI에게 물어보기</b><small>가는 곳과 기간을 고르면 코스를 짜 줘요</small></span>
            <span aria-hidden="true">→</span>
          </RouterLink>
          <RouterLink class="pick-choice" to="/rooms">
            <span aria-hidden="true">🤝</span>
            <span><b>친구와 여행방에서 함께 짜기</b><small>장소 찜·투표·공동 편집까지 한 방에서 끝내요</small></span>
            <span aria-hidden="true">→</span>
          </RouterLink>
        </aside>
      </div>
    </section>

    <!-- 2. 예시 계획 -->
    <section class="section">
      <div class="wrap">
        <div class="section-head"><h2 class="title"><span class="hand">다른 여행자들의 계획</span>이렇게 떠나 보세요</h2></div>
        <div v-if="showcase" class="stickers plan-tabs" role="tablist" aria-label="예시 계획" @keydown="moveTab">
          <button v-for="tab in PLAN_TABS" :id="`showcase-${tab.key}`" :key="tab.key" type="button" role="tab"
                  class="sticker" :class="{ on: planTab === tab.key }" :aria-selected="planTab === tab.key"
                  :aria-controls="`showcase-panel-${tab.key}`" :tabindex="planTab === tab.key ? 0 : -1"
                  @click="planTab = tab.key">{{ tab.label }}</button>
        </div>
        <h3 v-else-if="recentPlans?.length" class="recent-plans">최근 인기 계획</h3>
        <div v-if="!plans" class="tickets">
          <div v-for="n in 3" :key="n" class="sk-card skeleton" style="height:150px"></div>
        </div>
        <template v-else>
          <div v-if="showcase" :id="`showcase-panel-${planTab === 'featured' ? 'popular' : 'featured'}`" role="tabpanel"
               :aria-labelledby="`showcase-${planTab === 'featured' ? 'popular' : 'featured'}`" hidden></div>
          <div :id="showcase ? `showcase-panel-${planTab}` : undefined" :role="showcase ? 'tabpanel' : undefined"
               :aria-labelledby="showcase ? `showcase-${planTab}` : undefined" :tabindex="showcase && !plans.length ? 0 : undefined">
            <EmptyBox v-if="!plans.length" em="🧳" :title="showcase
              ? (planTab === 'featured' ? '아직 운영자 추천이 없어요' : '아직 좋아요를 받은 계획이 없어요') : '아직 공개된 계획이 없어요'">
              <RouterLink v-if="!showcase" class="link-arrow" to="/ai">AI 도우미로 만들어 보기</RouterLink>
            </EmptyBox>
            <div v-else class="tickets">
              <RouterLink v-for="p in plans" :key="p.planId" class="ticket" :to="`/plans/${p.planId}`">
                <div class="ph">
                  <img v-if="p.thumbnail && !brokenImages.has(p.thumbnail)" :src="p.thumbnail" alt=""
                       loading="lazy" width="140" height="100" @error="brokenImages.add(p.thumbnail)">
                  <div v-else class="noimg" aria-hidden="true">🧳</div>
                </div>
                <div class="bd">
                  <div class="ticket-head">
                    <b>{{ p.title }}</b>
                    <span v-if="showcase && planTab === 'featured'" class="tag">운영자 추천</span>
                    <span v-else-if="showcase" class="tag">❤️ {{ p.likeCount }}</span>
                  </div>
                  <div class="meta">
                    <span>📅 {{ fmtShort(p.startDate) }} – {{ fmtShort(p.endDate) }} ({{ dayCount(p) }}일)</span>
                    <span v-if="p.sidoName">📍 {{ p.sidoName }}</span>
                    <span v-else-if="p.itemCount != null">📍 {{ p.itemCount }}곳</span>
                  </div>
                  <p v-if="p.featuredNote" class="featured-note">“{{ p.featuredNote }}”</p>
                </div>
              </RouterLink>
            </div>
          </div>
        </template>
      </div>
    </section>

    <!-- 3. 인기 지역 -->
    <section class="section" style="padding-top:0">
      <div class="wrap">
        <div class="section-head"><h2 class="title"><span class="hand">요즘 많이 찾는 곳</span>인기 지역</h2>
          <RouterLink class="link-arrow" to="/attractions">전체 보기 →</RouterLink></div>
        <p class="muted region-intro">최근 30일 동안 계획에 담기고, AI에게 물어보고, 많이 찾아본 지역이에요.</p>
        <div v-if="!popularRegions" class="passes" aria-label="인기 지역을 불러오는 중" aria-busy="true">
          <div v-for="n in 6" :key="n" class="skeleton region-skeleton"></div>
        </div>
        <div v-else class="passes">
          <RouterLink v-for="r in popularRegions" :key="r.sidoCode" class="pass" :to="{ path: '/attractions', query: { sidoCode: r.sidoCode } }">
            <div class="l">
              <div class="region-head">
                <span class="rank" :class="{ top: r.rank <= 3 }" :aria-label="`${r.rank}위`">{{ r.rank }}</span>
                <b>{{ r.name }}</b>
                <span v-if="!r.sample" class="flames" aria-hidden="true">{{ flames(r.score) }}</span>
              </div>
              <small v-if="r.sample">데이터가 모이는 중이에요</small>
              <template v-else>
                <div class="meter" role="meter" aria-valuemin="0" aria-valuemax="100" :aria-valuenow="r.score" :aria-label="`인기도 ${r.score}점`">
                  <span :style="{ width: `${r.score}%` }"></span>
                </div>
                <small>{{ interestText(r.counts) }}</small>
              </template>
            </div>
            <div class="r" aria-hidden="true">→</div>
          </RouterLink>
        </div>
      </div>
    </section>
  </main>
</template>

<style scoped>
.hero .hero-grid { grid-template-columns: minmax(0, 1fr); gap: 28px; }
@media (min-width: 960px) {
  .hero .hero-grid { grid-template-columns: minmax(0, 1.25fr) minmax(320px, 1fr); align-items: stretch; }
  /* 왼쪽 검색 박스 밑면 = 오른쪽 시작 박스 밑면 */
  .hero .hero-left { display: flex; flex-direction: column; }
  .hero .hero-left .lead { margin-bottom: 26px; }
  .hero .hero-left .searchbar { margin-top: auto; }
  .hero .pick-start { align-content: center; }
}
.hero .searchbar { flex-wrap: wrap; align-items: center; }
.hero .searchbar select { max-width: 280px; }
.date-range { display: inline-flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.date-field { display: inline-flex; align-items: center; gap: 6px; padding: 0 8px 0 10px; border: var(--bd); border-radius: 10px; background: var(--white); height: 42px; }
.date-field span { font-size: 12.5px; font-weight: 800; color: var(--muted); white-space: nowrap; }
.date-field input[type="date"] { border: 0; background: transparent; height: 36px; padding: 0; min-width: 0; font-size: 14px; color: var(--ink); }
.date-sep { font-weight: 800; color: var(--muted); }
.pick-start { display: grid; gap: 12px; min-width: 0; padding: 20px; border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--sh); background: var(--white); }
.pick-start .title { font-size: clamp(22px, 3vw, 32px); }
.pick-choice { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; gap: 10px; align-items: center; padding: 10px 12px; border: var(--bd); border-radius: var(--r-sm); background: var(--cream); transition: transform var(--t), border-color var(--t); }
.pick-choice:hover, .pick-choice:focus-visible { transform: translateY(-2px); border-color: var(--coral); }
.pick-choice small { display: block; color: var(--muted); }
.plan-tabs, .recent-plans { margin: 0 0 16px; }
.ticket .bd { min-width: 0; }
.ticket-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 8px; }
.ticket-head b { min-width: 0; overflow-wrap: anywhere; }
.ticket-head .tag { flex: none; }
.featured-note { margin: 0; color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.region-intro { margin: 0 0 16px; }
.passes { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.region-skeleton { min-height: 94px; border-radius: 16px; }
.pass { grid-template-columns: minmax(0, 1fr) 36px; }
.pass .r { writing-mode: horizontal-tb; letter-spacing: 0; font-size: 16px; }
.region-head { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; }
.rank { font-weight: 800; color: var(--muted); }
.rank.top { color: var(--danger); }
.flames { margin-left: auto; font-size: 13px; }
.pass small { display: block; margin-top: 5px; letter-spacing: 0; }
.meter { height: 8px; margin-top: 8px; border: 1px solid var(--ink); border-radius: 999px; overflow: hidden; background: var(--cream); }
.meter span { display: block; height: 100%; background: var(--coral); }
@media (max-width: 640px) {
  .hero .searchbar select, .hero .searchbar .btn, .date-range { min-width: 0; max-width: none; width: 100%; }
  .date-field { flex: 1 1 0; }
  .date-field input[type="date"] { width: 100%; }
  .passes { grid-template-columns: minmax(0, 1fr); }
}
</style>
