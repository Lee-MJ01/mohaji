<script setup>
import { onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { boardsApi } from '@/api/community';
import { attractionsApi } from '@/api/attractions';
import { useAuthStore } from '@/stores/auth';
import { useListQuery } from '@/composables/useListQuery';
import { requireLogin } from '@/utils/apiError';
import { fmtShort } from '@/utils/format';
import CommunityTabs from '@/components/common/CommunityTabs.vue';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import MascotStroll from '@/components/common/MascotStroll.vue';

const SIZE = 10;
const FIELDS = ['TITLE', 'CONTENT', 'WRITER'];
const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const { query, apply } = useListQuery({ field: 'TITLE', keyword: '', sort: 'latest', mine: '', attractionNo: '', page: 1 });

const res = ref(null);
const error = ref('');
const fieldInput = ref(query.value.field);
const keywordInput = ref(query.value.keyword);
const placeName = ref(''); // 장소 후기만 볼 때 그 장소 이름

async function loadPlaceName() {
  placeName.value = '';
  if (!query.value.attractionNo) return;
  try { placeName.value = (await attractionsApi.get(query.value.attractionNo)).title; } catch { /* 이름은 없어도 된다 */ }
}

async function load() {
  error.value = '';
  const q = query.value;
  try {
    res.value = await boardsApi.list({
      field: FIELDS.includes(q.field) ? q.field : 'TITLE', keyword: q.keyword || undefined,
      sort: q.sort === 'views' ? 'views' : 'latest',
      mine: q.mine === '1' ? true : undefined,
      attractionNo: /^\d+$/.test(q.attractionNo) ? Number(q.attractionNo) : undefined,
      page: q.page, size: SIZE,
    });
  } catch (e) {
    error.value = e.message;
  }
}
watch(query, () => {
  if (route.name !== 'board') return;
  fieldInput.value = query.value.field;
  keywordInput.value = query.value.keyword;
  load();
  loadPlaceName();
});
onMounted(() => { load(); loadPlaceName(); });

const search = () => apply({ field: fieldInput.value, keyword: keywordInput.value.trim(), page: 1 });
const move = (page) => { apply({ page }); window.scrollTo({ top: 0 }); };
const number = (i) => res.value.total - (res.value.page - 1) * res.value.size - i;
function goWrite() {
  if (!requireLogin('글을 쓰려면 로그인이 필요해요. 로그인 화면으로 이동할게요.', '/boards/new')) return;
  router.push('/boards/new');
}
</script>

<template>
  <main id="board" class="wrap">
    <div class="page-head">
      <div><h1 class="title"><span class="hand">여행자들의 수다</span>자유게시판</h1></div>
      <MascotStroll page="boards" :lines="['무슨 얘기 하고 있어?', '멍! 후기 들려줘', '나도 할 말 있어!']" />
      <button class="btn btn-coral" type="button" @click="goWrite">✎ 글쓰기</button>
    </div>
    <CommunityTabs />
    <p v-if="query.attractionNo" class="place-filter" role="status">
      📍 <b>{{ placeName || '이 장소' }}</b>을(를) 태그한 후기만 보고 있어요
      <button type="button" class="linkish" @click="apply({ attractionNo: '', page: 1 })">전체 글 보기</button>
    </p>
    <div class="list-tools">
      <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
        <span class="muted">전체 <b style="color:var(--ink)">{{ (res?.total ?? 0).toLocaleString() }}</b>개</span>
        <button v-if="auth.isLoggedIn" type="button" class="sticker" :class="{ on: query.mine === '1' }"
                @click="apply({ mine: query.mine === '1' ? '' : '1', page: 1 })">내 글만</button>
      </div>
        <select class="select" aria-label="정렬" style="height:40px;width:auto" :value="query.sort" @change="apply({ sort: $event.target.value, page: 1 })">
          <option value="latest">최신순</option><option value="views">많이 본 순</option>
        </select>
      <form class="searchbar" @submit.prevent="search">
        <select v-model="fieldInput" aria-label="검색 대상">
          <option value="TITLE">제목</option><option value="CONTENT">내용</option><option value="WRITER">작성자</option>
        </select>
        <input v-model="keywordInput" placeholder="검색어" maxlength="50" aria-label="검색어">
        <button class="btn btn-sm" type="submit">검색</button>
      </form>
    </div>
    <table class="board-table">
      <thead><tr><th class="num">번호</th><th>제목</th><th class="writer">작성자</th><th class="date">작성일</th><th class="hit">조회</th></tr></thead>
      <tbody>
        <template v-if="!res && !error"><tr v-for="n in 5" :key="n"><td colspan="5"><div class="skeleton sk-line"></div></td></tr></template>
        <tr v-else-if="error"><td colspan="5"><EmptyBox em="😢" title="목록을 불러오지 못했어요" :desc="error" /></td></tr>
        <tr v-else-if="!res.items.length">
          <td colspan="5">
            <EmptyBox em="💬" :title="query.mine === '1' ? '내가 쓴 글이 아직 없어요' : query.keyword ? '검색 결과가 없어요' : '아직 글이 없어요'" :desc="query.keyword ? '다른 검색어로 찾아보세요.' : '첫 번째 이야기를 들려 주세요.'">
              <button class="btn btn-coral" type="button" @click="goWrite">✎ 글쓰기</button>
            </EmptyBox>
          </td>
        </tr>
        <template v-else>
          <tr v-for="(b, i) in res.items" :key="b.boardId" @click="router.push(`/boards/${b.boardId}`)">
            <td class="num">{{ number(i) }}</td>
            <td class="ttl"><RouterLink :to="`/boards/${b.boardId}`" @click.stop>{{ b.title }}</RouterLink><span v-if="b.commentCount" class="cmt">[{{ b.commentCount }}]</span><span v-if="b.rating" class="rate" :aria-label="`별점 ${b.rating}점`">★{{ b.rating }}</span><span v-else-if="b.placeCount" class="rate" aria-label="장소 후기">📍</span></td>
            <td class="writer">{{ b.userName }}</td>
            <td class="date">{{ fmtShort(b.createdAt) }}</td>
            <td class="hit">{{ b.hit }}</td>
          </tr>
        </template>
      </tbody>
    </table>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </main>
</template>

<style scoped>
.place-filter { margin: 0 0 12px; padding: 8px 12px; background: var(--mustard-s); border: var(--bd); border-radius: 12px; font-size: 13.5px; }
.rate { margin-left: 6px; font-size: 12.5px; font-weight: 700; color: #e08a00; }
</style>
