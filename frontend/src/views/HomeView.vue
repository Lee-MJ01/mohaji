<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { regionsApi } from '@/api/regions';
import { plansApi } from '@/api/plans';
import { useDragScroll } from '@/composables/useDragScroll';
import { fmtShort } from '@/utils/format';
import EmptyBox from '@/components/common/EmptyBox.vue';
import HeroB from '@/components/home/HeroB.vue';
import planBusanImg from '@/assets/home/carrier/plan-busan.svg';
import planJejuImg from '@/assets/home/carrier/plan-jeju.svg';
import planGyeongjuImg from '@/assets/home/carrier/plan-gyeongju.svg';

// 인기 지역 (시·도 코드는 관광공사 기준)
const POPULAR = [
  { sidoCode: 1, name: '서울' }, { sidoCode: 6, name: '부산' }, { sidoCode: 39, name: '제주' },
  { sidoCode: 32, name: '강릉' }, { sidoCode: 35, name: '경주' }, { sidoCode: 38, name: '여수' },
];
const PLAN_TABS = [
  { key: 'featured', label: '⭐ 운영자 추천' },
  { key: 'popular', label: '❤️ 좋아요 많은 계획' },
];
const FALLBACK_SCENES = [planBusanImg, planJejuImg, planGyeongjuImg];
// 대표 사진이 없을 때: 지역이 맞는 그림이 있으면 그것, 없으면 계획 번호로 고정 배정(탭을 바꿔도 같은 그림)
function fallbackScene(p) {
  const name = p.sidoName || '';
  if (name.includes('부산')) return planBusanImg;
  if (name.includes('제주')) return planJejuImg;
  if (name.includes('경북') || name.includes('경상북')) return planGyeongjuImg;
  return FALLBACK_SCENES[Math.abs(Number(p.planId) || 0) % FALLBACK_SCENES.length];
}
const DAY_MS = 86400000;

const sidos = ref([]);
const showcase = ref(null);
const recentPlans = ref(null);
const planTab = ref('featured');
const hasChangedPlanTab = ref(false);
const plans = computed(() => showcase.value ? showcase.value[planTab.value] : recentPlans.value);
const isPlanRail = computed(() => (plans.value?.length || 0) > 3);
const plansRail = ref(null);
const {
  canScroll: canScrollPlans,
  canPrev: canPrevPlans,
  canNext: canNextPlans,
  isDragging: isDraggingPlans,
  isCoasting: isCoastingPlans,
  update: updatePlansRail,
  scrollByStep: scrollPlansBy,
  resetScroll: resetPlansScroll,
} = useDragScroll(plansRail);
const popularRegions = ref(null);
const brokenImages = ref(new Set());

let revealObserver;
const vReveal = {
  mounted(el, { value }) {
    if (value === false || typeof IntersectionObserver === 'undefined') return;
    if (!window.matchMedia?.('(prefers-reduced-motion: no-preference)').matches) return;

    revealObserver ??= new IntersectionObserver((entries, observer) => {
      for (const { isIntersecting, intersectionRatio, target } of entries) {
        if (!isIntersecting || intersectionRatio < 0.15) continue;
        target.classList.add('is-revealed');
        observer.unobserve(target);
      }
    }, { threshold: 0.15, rootMargin: '0px 0px -24px 0px' });
    el.classList.add('is-reveal-armed');
    revealObserver.observe(el);
  },
  beforeUnmount(el) {
    revealObserver?.unobserve(el);
  },
};
onUnmounted(() => revealObserver?.disconnect());

const dayCount = (p) => Math.round((new Date(p.endDate) - new Date(p.startDate)) / DAY_MS) + 1;
const durationLabel = (p) => {
  const days = dayCount(p);
  return days <= 1 ? '당일' : `${days - 1}박 ${days}일`;
};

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
    const result = await plansApi.publicList({ page: 1, size: 12, sort: 'views' });
    recentPlans.value = result.items;
  } catch {
    recentPlans.value = [];
  }
}

function selectPlanTab(key) {
  if (key === planTab.value) return;
  hasChangedPlanTab.value = true;
  planTab.value = key;
  nextTick(() => resetPlansScroll());
}

watch(plans, () => {
  nextTick(() => updatePlansRail());
});

function moveTab(event) {
  const index = PLAN_TABS.findIndex(({ key }) => key === planTab.value);
  const nextIndex = { ArrowLeft: 1 - index, ArrowRight: 1 - index, Home: 0, End: 1 }[event.key];
  if (nextIndex === undefined) return;
  event.preventDefault();
  selectPlanTab(PLAN_TABS[nextIndex].key);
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
    <HeroB :sidos="sidos" />

    <!-- 2. 예시 계획 -->
    <section class="section home-plans-section">
      <div class="wrap home-case">
        <div class="section-head">
          <h2 v-reveal class="title">
            <span class="hand">
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <path d="M9 7V3h6v4M6 18v3m12-3v3" fill="none" stroke="var(--navy)" stroke-width="3" stroke-linecap="round"/>
                <rect x="1" y="5" width="22" height="15" rx="4" fill="currentColor"/>
                <path d="M6 5v15M18 5v15" stroke="var(--case-s)" stroke-width="2"/>
                <path d="m12 8 1 3 3 1-3 1-1 4-1-4-3-1 3-1z" fill="var(--go)"/>
              </svg>
              다른 여행자들의 계획
            </span>이렇게 떠나 보세요</h2>
        </div>
        <div v-if="!plans" class="tickets">
          <div v-for="n in 3" :key="n" class="sk-card skeleton bag-skeleton"></div>
        </div>
        <div v-else class="plans-board" :class="{ 'plans-board--rail': isPlanRail }">
          <div v-if="showcase" class="stickers plan-tabs" :class="{ 'has-tab-change': hasChangedPlanTab }"
               role="tablist" aria-label="예시 계획" @keydown="moveTab">
            <button v-for="tab in PLAN_TABS" :id="`showcase-${tab.key}`" :key="tab.key" type="button" role="tab"
                    class="sticker" :class="{ on: planTab === tab.key }" :aria-selected="planTab === tab.key"
                    :aria-controls="`showcase-panel-${tab.key}`" :tabindex="planTab === tab.key ? 0 : -1"
                    @click="selectPlanTab(tab.key)">{{ tab.label }}</button>
          </div>
          <h3 v-else-if="recentPlans?.length" class="recent-plans">최근 인기 계획</h3>
          <div v-if="showcase" :id="`showcase-panel-${planTab === 'featured' ? 'popular' : 'featured'}`" role="tabpanel"
               :aria-labelledby="`showcase-${planTab === 'featured' ? 'popular' : 'featured'}`" hidden></div>
          <div :key="planTab" :id="showcase ? `showcase-panel-${planTab}` : undefined"
               class="plans-panel" :class="{ 'plan-panel-swap': hasChangedPlanTab && !isPlanRail }"
               :role="showcase ? 'tabpanel' : undefined"
               :aria-labelledby="showcase ? `showcase-${planTab}` : undefined"
               :tabindex="showcase && !plans.length ? 0 : undefined">
            <div v-if="isPlanRail && canScrollPlans" class="rail-controls">
              <button type="button" class="rail-btn" aria-label="이전 여행 계획 보기"
                      :aria-disabled="!canPrevPlans" @click="scrollPlansBy(-1)">
                <span aria-hidden="true">←</span>
              </button>
              <button type="button" class="rail-btn" aria-label="다음 여행 계획 보기"
                      :aria-disabled="!canNextPlans" @click="scrollPlansBy(1)">
                <span aria-hidden="true">→</span>
              </button>
            </div>
            <EmptyBox v-if="!plans.length" em="🧳" :title="showcase
              ? (planTab === 'featured' ? '아직 운영자 추천이 없어요' : '아직 좋아요를 받은 계획이 없어요') : '아직 공개된 계획이 없어요'">
              <RouterLink v-if="!showcase" class="link-arrow" to="/ai">AI 도우미로 만들어 보기</RouterLink>
            </EmptyBox>
            <div v-else class="plans-panel-body" :class="{ 'plan-panel-swap': hasChangedPlanTab && isPlanRail }">
              <div ref="plansRail" v-reveal="isPlanRail && !hasChangedPlanTab" class="tickets"
                   :class="{
                     'tickets--rail': isPlanRail,
                     'is-scrollable': isPlanRail && canScrollPlans,
                     'is-dragging': isPlanRail && isDraggingPlans,
                     'is-coasting': isPlanRail && isCoastingPlans,
                   }">
                <RouterLink v-for="(p, index) in plans" :key="p.planId" v-reveal="!isPlanRail && !hasChangedPlanTab"
                            class="ticket bag-card"
                            :style="{ '--reveal-delay': `${isPlanRail ? (index < 4 ? index * 55 : 0) : Math.min(index, 5) * 55}ms` }"
                            :to="`/plans/${p.planId}`">
                  <div class="ph">
                    <img v-if="p.thumbnail && !brokenImages.has(p.thumbnail)" :src="p.thumbnail" alt=""
                         loading="lazy" width="360" height="162" @error="brokenImages.add(p.thumbnail)">
                    <div v-else class="noimg" aria-hidden="true">
                      <img :src="fallbackScene(p)" alt="" loading="lazy" width="360" height="162">
                    </div>
                  </div>
                  <div class="bd">
                    <div class="ticket-head">
                      <b>{{ p.title }}</b>
                      <div class="ticket-badges">
                        <span class="day-pill">{{ durationLabel(p) }}</span>
                        <span v-if="showcase && planTab === 'featured'" class="tag">운영자 추천</span>
                        <span v-else-if="showcase" class="tag">❤️ {{ p.likeCount }}</span>
                      </div>
                    </div>
                    <div class="meta">
                      <span v-if="p.sidoName">📍 {{ p.sidoName }}</span>
                      <span v-else-if="p.itemCount != null">📍 {{ p.itemCount }}곳</span>
                      <span>📅 {{ fmtShort(p.startDate) }} – {{ fmtShort(p.endDate) }} ({{ dayCount(p) }}일)</span>
                    </div>
                    <p v-if="p.featuredNote" class="featured-note">“{{ p.featuredNote }}”</p>
                  </div>
                </RouterLink>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 3. 인기 지역 -->
    <section class="section home-regions-section">
      <div class="wrap home-case regions-case">
        <div class="section-head">
          <h2 v-reveal class="title">
            <span class="hand">
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <ellipse cx="12" cy="21" rx="9" ry="2" fill="var(--case-s)"/>
                <path d="M12 22S3 15 3 10a9 9 0 1 1 18 0c0 5-9 12-9 12Z" fill="currentColor"/>
                <circle cx="12" cy="10" r="4" fill="var(--go)"/>
              </svg>
              요즘 많이 찾는 곳
            </span>인기 지역</h2>
          <RouterLink class="link-arrow" to="/attractions">전체 보기 →</RouterLink></div>
        <p class="muted region-intro">최근 30일 동안 계획에 담기고, AI에게 물어보고, 많이 찾아본 지역이에요.</p>
        <div v-if="!popularRegions" class="passes" aria-label="인기 지역을 불러오는 중" aria-busy="true">
          <div v-for="n in 6" :key="n" class="region-tag" aria-hidden="true">
            <div class="region-tag-face skeleton region-skeleton"></div>
          </div>
        </div>
        <div v-else class="passes">
          <RouterLink v-for="(r, index) in popularRegions" :key="r.sidoCode" v-reveal class="pass region-tag"
                      :style="{ '--reveal-delay': `${Math.min(index, 5) * 55}ms` }"
                      :to="{ path: '/attractions', query: { sidoCode: r.sidoCode } }">
            <div class="region-tag-face">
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
              <div class="r" aria-hidden="true"><span>→</span></div>
            </div>
          </RouterLink>
        </div>
      </div>
    </section>
  </main>
</template>

<style scoped>
.plan-tabs {
  margin: 0 0 30px;
  gap: 12px;
}
.recent-plans {
  margin: 0 0 18px;
  font-size: 16px;
  font-weight: 800;
  color: var(--navy-2);
}
.bag-skeleton {
  height: 280px;
  border-radius: var(--r-hinge);
}
.ticket .bd {
  min-width: 0;
}
.ticket-head {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.ticket-head b {
  word-break: keep-all;
  overflow-wrap: anywhere;
}
.ticket-badges {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.day-pill {
  background: var(--case-s);
  border-radius: 10px;
  color: var(--case-d);
  padding: 5px 10px;
  font-size: 13px;
  font-weight: 800;
  line-height: 1.2;
  white-space: nowrap;
}
.featured-note {
  margin: 4px 0 0;
  color: var(--navy-2);
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.region-intro {
  margin: -10px 0 24px;
  font-size: 15px;
  color: var(--navy-2);
}
.region-head {
  display: flex;
  flex-wrap: nowrap;
  gap: 8px;
  align-items: center;
}
.rank, .flames {
  flex: none;
}
.rank {
  display: inline-grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border: 2px double currentColor;
  border-radius: 50%;
  background: var(--case-s);
  color: var(--case);
  font-size: 13px;
  font-weight: 800;
}
.rank.top {
  background: var(--go);
  color: var(--navy);
}
.flames {
  margin-left: auto;
  font-size: 13px;
}
.meter {
  height: 10px;
  margin-top: 10px;
  border: 1px solid var(--line);
  border-radius: 999px;
  overflow: hidden;
  background: var(--case-s);
}
.meter span {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: repeating-linear-gradient(120deg, var(--case) 0 5px, var(--case-d) 5px 8px);
}
</style>
