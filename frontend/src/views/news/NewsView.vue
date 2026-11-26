<script setup>
import { onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { newsApi } from '@/api/community';
import { regionsApi } from '@/api/regions';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { useListQuery } from '@/composables/useListQuery';
import { usePopIn } from '@/composables/usePopIn';
import { handleApiError } from '@/utils/apiError';
import { fmtRelative } from '@/utils/format';
import CommunityTabs from '@/components/common/CommunityTabs.vue';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

const MAJOR = [[1, '서울'], [6, '부산'], [39, '제주'], [32, '강원'], [31, '경기'], [2, '인천']];
const route = useRoute();
const auth = useAuthStore();
const toast = useToastStore();
const { query, apply } = useListQuery({ sidoCode: '', keyword: '', page: 1 });

const root = ref(null);
usePopIn(root);
const res = ref(null);
const error = ref('');
const crawling = ref(false);
const sidos = ref([]);
const sidoInput = ref(query.value.sidoCode);
const keywordInput = ref(query.value.keyword);

async function load() {
  error.value = '';
  const q = query.value;
  try {
    res.value = await newsApi.list({ sidoCode: q.sidoCode || undefined, keyword: q.keyword || undefined, page: q.page, size: 12 });
  } catch (e) {
    error.value = e.message;
  }
}
watch(query, () => {
  if (route.name !== 'news') return;
  sidoInput.value = query.value.sidoCode;
  keywordInput.value = query.value.keyword;
  load();
});
onMounted(() => {
  load();
  regionsApi.sidos().then((s) => { sidos.value = s; }).catch((e) => toast.show(e.message, 'err'));
});

const meta = (n) => [n.source, n.publishedAt ? fmtRelative(n.publishedAt) : '', n.sidoName].filter(Boolean).join(' · ');
const cut = (s) => (s.length > 90 ? s.slice(0, 90) + '…' : s);
const search = () => apply({ sidoCode: sidoInput.value, keyword: keywordInput.value.trim(), page: 1 });
const move = (page) => { apply({ page }); window.scrollTo({ top: 0 }); };

async function crawl() {
  crawling.value = true;
  try {
    const r = await newsApi.crawl();
    toast.show(`새 기사 ${r.inserted}건을 담았어요`, 'ok');
    apply({ page: 1 });
    load();
  } catch (e) {
    handleApiError(e);
  } finally {
    crawling.value = false;
  }
}
</script>

<template>
  <main id="news" ref="root" class="wrap">
    <div class="page-head">
      <div><h1 class="title"><span class="hand">따끈한 여행 소식</span>여행 뉴스</h1><p>6시간마다 자동으로 모아요 · 기사 제목을 누르면 원문으로 이동해요</p></div>
      <button v-if="auth.isAdmin" class="btn btn-yellow" type="button" :disabled="crawling" @click="crawl">
        {{ crawling ? '수집 중… (1분쯤 걸려요)' : '↻ 지금 수집 (관리자)' }}
      </button>
    </div>
    <CommunityTabs />
    <div class="list-tools">
      <div class="stickers">
        <button type="button" class="sticker" :class="{ on: !query.sidoCode }" @click="apply({ sidoCode: '', page: 1 })">전체</button>
        <button v-for="[code, name] in MAJOR" :key="code" type="button" class="sticker"
                :class="{ on: query.sidoCode === String(code) }" @click="apply({ sidoCode: String(code), page: 1 })">{{ name }}</button>
      </div>
      <form class="searchbar" @submit.prevent="search">
        <select v-model="sidoInput" aria-label="지역">
          <option value="">전체 지역</option>
          <option v-for="s in sidos" :key="s.sidoCode" :value="String(s.sidoCode)">{{ s.sidoName }}</option>
        </select>
        <input v-model="keywordInput" placeholder="뉴스 검색" maxlength="50" aria-label="검색어">
        <button class="btn btn-sm" type="submit">검색</button>
      </form>
    </div>
    <p class="muted" style="margin-bottom:14px"><b style="color:var(--ink)">{{ (res?.total ?? 0).toLocaleString() }}</b>건</p>
    <div class="memos">
      <template v-if="!res && !error"><div v-for="n in 3" :key="n" class="memo skeleton" style="height:130px"></div></template>
      <div v-else-if="error" style="grid-column:1/-1"><EmptyBox em="😢" title="뉴스를 불러오지 못했어요" :desc="error" /></div>
      <div v-else-if="!res.items.length" style="grid-column:1/-1">
        <EmptyBox em="📰" title="아직 모은 기사가 없어요"
                  :desc="query.keyword || query.sidoCode ? '조건을 바꿔 다시 찾아보세요.' : '잠시 후 자동으로 모아 와요. 관리자는 위의 수집 버튼을 눌러 주세요.'" />
      </div>
      <template v-else>
        <div v-for="n in res.items" :key="n.link" class="memo" data-pop>
          <h3>
            <span style="min-width:0;overflow-wrap:anywhere">{{ n.title }}</span>
            <a :href="n.link" target="_blank" rel="noopener noreferrer" style="flex:none;margin-left:8px">원문 ↗</a>
          </h3>
          <p class="muted" style="font-size:13px">{{ meta(n) }}</p>
          <p v-if="n.summary" style="font-size:14px;margin-top:6px">{{ cut(n.summary) }}</p>
        </div>
      </template>
    </div>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </main>
</template>
