<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { attractionsApi } from '@/api/attractions';
import { regionsApi } from '@/api/regions';
import { feedsApi } from '@/api/feeds';
import { usePopIn } from '@/composables/usePopIn';
import { fmtRelative, fmtShort } from '@/utils/format';
import RegionSelect from '@/components/common/RegionSelect.vue';
import PostcardCard from '@/components/common/PostcardCard.vue';
import SkeletonCards from '@/components/common/SkeletonCards.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import HomeNote from '@/components/home/HomeNote.vue';

const SHORT = { 8: '세종', 31: '경기', 32: '강원', 33: '충북', 34: '충남', 35: '경북', 36: '경남', 37: '전북', 38: '전남', 39: '제주' };
const CODE = { 1: 'SEL', 2: 'ICN', 3: 'TJN', 4: 'TAE', 5: 'KWJ', 6: 'PUS', 7: 'USN', 8: 'SJN', 31: 'GGI', 32: 'GWN', 33: 'CBK', 34: 'CNM', 35: 'GSB', 36: 'GSN', 37: 'JBK', 38: 'JNM', 39: 'CJU' };
const PASS_COLORS = ['#ffc93c', '#8ecae6', '#ff9f8f', '#95d5b2'];
const SEGMENTS = [
  { type: '', label: '전체' }, { type: '12', label: '🏞 관광지' }, { type: '14', label: '🏛 문화' }, { type: '15', label: '🎪 축제' },
  { type: '32', label: '🛏 숙박' }, { type: '39', label: '🍜 맛집' }, { type: '38', label: '🛍 쇼핑' },
];
const shortName = (s) => SHORT[s.sidoCode] || s.sidoName;

const router = useRouter();
const root = ref(null);
usePopIn(root);

const search = ref({ sidoCode: '', gugunCode: '', keyword: '', type: '' });
const sidos = ref([]);
const picks = ref(null);
const picksError = ref('');
const hot = ref(null);
const memos = ref(null);
const blank = 'data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEKAAEALAAAAAABAAEAAAICTAEAOw==';

const total = computed(() => sidos.value.reduce((a, s) => a + (s.attractionCount || 0), 0));
const polaroids = computed(() => (picks.value || []).filter((a) => a.firstImage1).slice(0, 3));

function submit() {
  const q = {};
  if (search.value.sidoCode) q.sidoCode = search.value.sidoCode;
  if (search.value.gugunCode) q.gugunCode = search.value.gugunCode;
  if (search.value.type) q.contentTypeId = search.value.type;
  if (search.value.keyword.trim()) q.keyword = search.value.keyword.trim();
  router.push({ path: '/attractions', query: q });
}

async function loadPicks() {
  picks.value = null;
  picksError.value = '';
  try {
    picks.value = await attractionsApi.random(6);
  } catch (e) {
    picksError.value = e.message;
  }
}

const memoRows = (items, toRow) => (items || []).map(toRow);

onMounted(() => {
  loadPicks();
  regionsApi.sidos().then((s) => { sidos.value = s; }).catch(() => {});
  feedsApi.hotplaces({ sort: 'popular', size: 4 }).then((r) => { hot.value = r.items; }).catch(() => { hot.value = []; });
  Promise.allSettled([feedsApi.notices({ size: 3 }), feedsApi.boards({ size: 3 }), feedsApi.news({ size: 3 })]).then(([nt, bd, nw]) => {
    const ok = (r) => (r.status === 'fulfilled' ? r.value.items : []);
    memos.value = [
      { title: '📢 공지사항', to: '/notices', rows: memoRows(ok(nt), (n) => ({ key: n.noticeId, to: `/notices/${n.noticeId}`, text: n.title, side: fmtShort(n.createdAt) })) },
      { title: '💬 자유게시판', to: '/boards', rows: memoRows(ok(bd), (b) => ({ key: b.boardId, to: `/boards/${b.boardId}`, text: b.title + (b.commentCount ? ` [${b.commentCount}]` : ''), side: String(b.hit) })) },
      { title: '📰 여행 뉴스', to: '/news', rows: memoRows(ok(nw), (n) => ({ key: n.link, href: n.link, text: n.title, side: n.publishedAt ? fmtRelative(n.publishedAt) : '' })) },
    ];
  });
});
</script>

<template>
  <main id="home" ref="root">
    <!-- 1. 히어로 -->
    <section class="hero">
      <div class="wrap hero-grid">
        <div>
          <span class="stamp">✈ 우리 동네부터 제주까지 · <b>{{ total ? total.toLocaleString() : '5만여' }}</b>곳</span>
          <h1>가고 싶은 곳,<br><span class="mark">엽서처럼</span> 모아요 <span class="wave">👋</span></h1>
          <p class="lead">지역과 테마로 찾고, 마음에 드는 곳은 여행 계획에 쏙. <span class="hand">다녀온 곳은 핫플로 자랑하기!</span></p>
          <form class="searchbar" @submit.prevent="submit">
            <RegionSelect v-model:sido="search.sidoCode" v-model:gugun="search.gugunCode" sido-placeholder="어느 지역?" gugun-placeholder="구·군" />
            <input v-model="search.keyword" placeholder="장소 이름" maxlength="50" aria-label="장소 이름">
            <button class="btn btn-coral" type="submit">찾기 →</button>
          </form>
          <div class="stickers">
            <button v-for="s in SEGMENTS" :key="s.type" type="button" class="sticker" :class="{ on: search.type === s.type }" @click="search.type = s.type">{{ s.label }}</button>
          </div>
        </div>
        <div class="stack">
          <figure v-for="(cls, i) in ['p1', 'p2', 'p3']" :key="cls" class="polaroid" :class="cls"
                  :style="polaroids[i] ? 'cursor:pointer' : ''" @click="polaroids[i] && router.push(`/attractions/${polaroids[i].no}`)">
            <span class="tape"></span>
            <img :alt="polaroids[i]?.title || ''" :src="polaroids[i]?.firstImage1 || blank">
            <figcaption>{{ polaroids[i] ? (polaroids[i].title.length > 10 ? polaroids[i].title.slice(0, 10) + '…' : polaroids[i].title) : ' ' }}</figcaption>
          </figure>
          <div class="badge-circle"><div><b>{{ sidos.length || 17 }}</b>개 시·도<br>여행 중</div></div>
        </div>
      </div>
    </section>

    <!-- 2. 흐르는 띠 (2번 반복해야 끊김 없이 흐른다) -->
    <div class="marquee" aria-hidden="true">
      <div class="track"><span v-for="(s, i) in [...sidos, ...sidos]" :key="i">{{ shortName(s) }}</span></div>
    </div>

    <!-- 3. 오늘 도착한 엽서 -->
    <section id="cards" class="section">
      <div class="wrap">
        <div class="section-head" data-pop><h2 class="title"><span class="hand">오늘 도착한 엽서</span>이런 곳은 어때요?</h2>
          <button class="btn btn-yellow" type="button" @click="loadPicks">🎲 다른 엽서 뽑기</button></div>
        <div class="pc-grid">
          <SkeletonCards v-if="!picks && !picksError" :count="6" />
          <EmptyBox v-else-if="picksError" em="😢" title="추천을 불러오지 못했어요" :desc="picksError" />
          <EmptyBox v-else-if="!picks.length" title="추천할 장소가 없어요" desc="잠시 후 다시 확인해 주세요." />
          <PostcardCard v-for="a in picks || []" v-else :key="a.no" :a="a" addable />
        </div>
      </div>
    </section>

    <!-- 4. 지역별 탑승권 -->
    <section class="section" style="padding-top:0">
      <div class="wrap">
        <div class="section-head" data-pop><h2 class="title"><span class="hand">티켓 한 장 끊어 볼까요?</span>지역별 여행</h2>
          <RouterLink class="link-arrow" to="/attractions">전체 보기 →</RouterLink></div>
        <div class="passes">
          <RouterLink v-for="(s, i) in sidos" :key="s.sidoCode" class="pass" :to="{ path: '/attractions', query: { sidoCode: s.sidoCode } }" data-pop>
            <div class="l"><small>{{ CODE[s.sidoCode] || 'KOR' }} · 관광지 {{ (s.attractionCount ?? 0).toLocaleString() }}</small><b>{{ shortName(s) }}</b></div>
            <div class="r" :style="{ '--c': PASS_COLORS[i % 4] }">BOARDING</div>
          </RouterLink>
        </div>
      </div>
    </section>

    <!-- 5. 여행 노트 미리보기 -->
    <HomeNote />

    <!-- 6. 핫플 스크랩북 -->
    <section id="hot" class="section">
      <div class="wrap">
        <div class="section-head" data-pop><h2 class="title"><span class="hand">회원들이 붙여 둔 사진들</span>핫플레이스 스크랩북</h2>
          <RouterLink class="btn btn-coral" to="/hotplaces/new">📷 내 핫플 붙이기</RouterLink></div>
        <div v-if="hot && hot.length" class="scrap" style="columns:4 220px">
          <RouterLink v-for="h in hot" :key="h.hotplaceId" class="sc" :to="`/hotplaces/${h.hotplaceId}`" data-pop>
            <img :src="h.imagePath" :alt="h.title" loading="lazy">
            <div class="cap"><div><b>{{ h.title }}</b></div><span class="heart on">♥ {{ h.likeCount }}</span></div>
          </RouterLink>
        </div>
        <EmptyBox v-else-if="hot" em="📷" title="아직 붙여 둔 사진이 없어요" desc="첫 번째 핫플을 붙여 보세요." />
      </div>
    </section>

    <!-- 7. 커뮤니티 메모 -->
    <section id="board" class="section" style="padding-top:40px">
      <div class="wrap">
        <div class="section-head" data-pop><h2 class="title"><span class="hand">게시판에 꽂힌 메모</span>여행자 커뮤니티</h2></div>
        <div class="memos">
          <div v-for="m in memos || []" :key="m.title" class="memo" data-pop>
            <h3>{{ m.title }} <RouterLink :to="m.to">더 보기</RouterLink></h3>
            <ul>
              <li v-for="r in m.rows" :key="r.key">
                <a v-if="r.href" :href="r.href" target="_blank" rel="noopener noreferrer"><span>{{ r.text }}</span><span class="muted">{{ r.side }}</span></a>
                <RouterLink v-else :to="r.to"><span>{{ r.text }}</span><span class="muted">{{ r.side }}</span></RouterLink>
              </li>
              <li v-if="!m.rows.length"><span class="muted">아직 없어요</span></li>
            </ul>
          </div>
        </div>
      </div>
    </section>
  </main>
</template>
