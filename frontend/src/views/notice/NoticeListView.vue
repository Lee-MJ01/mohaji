<script setup>
import { onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { noticesApi } from '@/api/community';
import { useAuthStore } from '@/stores/auth';
import { useListQuery } from '@/composables/useListQuery';
import { fmtShort } from '@/utils/format';
import CommunityTabs from '@/components/common/CommunityTabs.vue';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

const SIZE = 10;
const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const { query, apply } = useListQuery({ keyword: '', page: 1 });

const res = ref(null);
const error = ref('');
const keywordInput = ref(query.value.keyword);

async function load() {
  error.value = '';
  try {
    res.value = await noticesApi.list({ keyword: query.value.keyword || undefined, page: query.value.page, size: SIZE });
  } catch (e) {
    error.value = e.message;
  }
}
watch(query, () => {
  if (route.name !== 'notice') return;
  keywordInput.value = query.value.keyword;
  load();
});
onMounted(load);

// 상단 고정 공지는 번호 대신 "공지" 태그, 일반 글만 번호를 센다
const labels = () => {
  let seq = res.value.total - (res.value.page - 1) * res.value.size;
  return res.value.items.map((n) => (n.pinned ? null : seq--));
};
const search = () => apply({ keyword: keywordInput.value.trim(), page: 1 });
const move = (page) => { apply({ page }); window.scrollTo({ top: 0 }); };
</script>

<template>
  <main id="board" class="wrap">
    <div class="page-head">
      <div><h1 class="title"><span class="hand">놓치면 아쉬운 소식</span>공지사항</h1></div>
      <RouterLink v-if="auth.isAdmin" class="btn btn-coral" to="/notices/new">✎ 공지 쓰기</RouterLink>
    </div>
    <CommunityTabs />
    <div class="list-tools">
      <span class="muted">전체 <b style="color:var(--ink)">{{ (res?.total ?? 0).toLocaleString() }}</b>개</span>
      <form class="searchbar" @submit.prevent="search">
        <input v-model="keywordInput" placeholder="제목·내용 검색" maxlength="50" aria-label="검색어">
        <button class="btn btn-sm" type="submit">검색</button>
      </form>
    </div>
    <table class="board-table">
      <thead><tr><th class="num">번호</th><th>제목</th><th class="writer">작성자</th><th class="date">작성일</th><th class="hit">조회</th></tr></thead>
      <tbody>
        <template v-if="!res && !error"><tr v-for="n in 4" :key="n"><td colspan="5"><div class="skeleton sk-line"></div></td></tr></template>
        <tr v-else-if="error"><td colspan="5"><EmptyBox em="😢" title="목록을 불러오지 못했어요" :desc="error" /></td></tr>
        <tr v-else-if="!res.items.length">
          <td colspan="5"><EmptyBox em="📢" :title="query.keyword ? '검색 결과가 없어요' : '등록된 공지가 없어요'" :desc="query.keyword ? '다른 검색어로 찾아보세요.' : ''" /></td>
        </tr>
        <template v-else>
          <tr v-for="(n, i) in res.items" :key="n.noticeId" :class="{ pinned: n.pinned }" @click="router.push(`/notices/${n.noticeId}`)">
            <td class="num"><span v-if="n.pinned" class="tag coral">공지</span><template v-else>{{ labels()[i] }}</template></td>
            <td class="ttl"><RouterLink :to="`/notices/${n.noticeId}`" @click.stop>{{ n.title }}</RouterLink></td>
            <td class="writer">{{ n.userName }}</td>
            <td class="date">{{ fmtShort(n.createdAt) }}</td>
            <td class="hit">{{ n.hit }}</td>
          </tr>
        </template>
      </tbody>
    </table>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </main>
</template>
