<script setup>
import { onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { qnaApi } from '@/api/qna';
import { useAuthStore } from '@/stores/auth';
import { useListQuery } from '@/composables/useListQuery';
import { requireLogin } from '@/utils/apiError';
import { fmtShort } from '@/utils/format';
import CommunityTabs from '@/components/common/CommunityTabs.vue';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

const SIZE = 10;
const KEYS = ['title', 'content', 'writer'];
const STATUS_TABS = [
  { value: '', label: '전체' },
  { value: 'WAITING', label: '답변 대기' },
  { value: 'ANSWERED', label: '답변 완료' },
];

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const { query, apply } = useListQuery({ key: 'title', word: '', status: '', sort: 'latest', page: 1 });

const res = ref(null);
const error = ref('');
const loading = ref(false);
// 검색 입력창은 "검색" 을 누를 때만 주소에 반영한다
const keyInput = ref(query.value.key);
const wordInput = ref(query.value.word);

async function load() {
  loading.value = true;
  error.value = '';
  const q = query.value;
  try {
    res.value = await qnaApi.list({
      key: KEYS.includes(q.key) ? q.key : 'title', word: q.word || undefined,
      status: q.status || undefined, sort: q.sort === 'views' ? 'views' : 'latest', page: q.page, size: SIZE,
    });
  } catch (e) {
    error.value = e.message;
  } finally {
    loading.value = false;
  }
}

// 주소가 바뀌면 다시 불러온다 (뒤로가기 포함). 다른 화면으로 떠나는 중이면 무시
watch(query, () => {
  if (route.name !== 'qna') return;
  keyInput.value = query.value.key;
  wordInput.value = query.value.word;
  load();
});
onMounted(load);

const search = () => apply({ key: keyInput.value, word: wordInput.value.trim(), page: 1 });
const setStatus = (status) => apply({ status, page: 1 });
const move = (page) => { apply({ page }); window.scrollTo({ top: 0 }); };
const open = (id) => router.push(`/qna/${id}`);
const number = (i) => res.value.total - (res.value.page - 1) * res.value.size - i;
function goWrite() {
  if (!requireLogin('질문을 남기려면 로그인이 필요해요. 로그인 화면으로 이동할게요.', '/qna/new')) return;
  router.push('/qna/new');
}
</script>

<template>
  <main id="board" class="wrap">
    <div class="page-head">
      <div><h1 class="title"><span class="hand">궁금한 건 물어보세요</span>QnA</h1></div>
      <button class="btn btn-coral" type="button" @click="goWrite">✎ 질문하기</button>
    </div>
    <CommunityTabs />

    <div class="stickers" role="tablist" aria-label="답변 상태" style="margin-bottom:14px">
      <button v-for="t in STATUS_TABS" :key="t.value" type="button" role="tab" class="sticker"
              :class="{ on: query.status === t.value }" :aria-selected="query.status === t.value" @click="setStatus(t.value)">
        {{ t.label }}
      </button>
    </div>

    <div class="list-tools">
      <span class="muted">전체 <b style="color:var(--ink)">{{ (res?.total ?? 0).toLocaleString() }}</b>개</span>
        <select class="select" aria-label="정렬" style="height:40px;width:auto" :value="query.sort" @change="apply({ sort: $event.target.value, page: 1 })">
          <option value="latest">최신순</option><option value="views">많이 본 순</option>
        </select>
      <form class="searchbar" @submit.prevent="search">
        <select v-model="keyInput" aria-label="검색 대상">
          <option value="title">제목</option><option value="content">내용</option><option value="writer">작성자</option>
        </select>
        <input v-model="wordInput" placeholder="검색어" maxlength="50" aria-label="검색어">
        <button class="btn btn-sm" type="submit">검색</button>
      </form>
    </div>

    <table class="board-table qna-table">
      <thead><tr><th class="num">번호</th><th class="status">상태</th><th>제목</th><th class="writer">작성자</th><th class="date">작성일</th><th class="hit">조회</th></tr></thead>
      <tbody>
        <template v-if="loading && !res">
          <tr v-for="n in 5" :key="n"><td colspan="6"><div class="skeleton sk-line"></div></td></tr>
        </template>
        <tr v-else-if="error"><td colspan="6"><EmptyBox em="😢" title="목록을 불러오지 못했어요" :desc="error" /></td></tr>
        <tr v-else-if="!res?.items.length">
          <td colspan="6">
            <EmptyBox em="❓" :title="query.word || query.status ? '검색 결과가 없어요' : '아직 질문이 없어요'"
                      :desc="query.word || query.status ? '다른 조건으로 찾아보세요.' : '궁금한 점을 첫 번째로 남겨 보세요.'">
              <button class="btn btn-coral" type="button" @click="goWrite">✎ 질문하기</button>
            </EmptyBox>
          </td>
        </tr>
        <template v-else>
          <tr v-for="(q, i) in res.items" :key="q.qnaId" @click="open(q.qnaId)">
            <td class="num">{{ number(i) }}</td>
            <td class="status">
              <span class="tag" :class="q.status === 'ANSWERED' ? 'forest' : 'coral'">{{ q.status === 'ANSWERED' ? '답변 완료' : '답변 대기' }}</span>
            </td>
            <td class="ttl">
              <span v-if="q.isSecret" aria-label="비밀 질문">🔒 </span>
              <RouterLink :to="`/qna/${q.qnaId}`" @click.stop>{{ q.title }}</RouterLink>
              <span v-if="q.answerCount" class="cmt">[{{ q.answerCount }}]</span>
            </td>
            <td class="writer">{{ q.userName }}</td>
            <td class="date">{{ fmtShort(q.createdAt) }}</td>
            <td class="hit">{{ q.hit }}</td>
          </tr>
        </template>
      </tbody>
    </table>

    <!-- 모바일(≤640px) 카드형 목록 -->
    <div class="qna-cards" aria-label="QnA 목록">
      <template v-if="loading && !res">
        <div v-for="n in 4" :key="n" class="skeleton qna-card" style="height:82px"></div>
      </template>
      <EmptyBox v-else-if="error" em="😢" title="목록을 불러오지 못했어요" :desc="error" />
      <EmptyBox v-else-if="!res?.items.length" em="❓" :title="query.word || query.status ? '검색 결과가 없어요' : '아직 질문이 없어요'"
                :desc="query.word || query.status ? '다른 조건으로 찾아보세요.' : '궁금한 점을 첫 번째로 남겨 보세요.'">
        <button class="btn btn-coral" type="button" @click="goWrite">✎ 질문하기</button>
      </EmptyBox>
      <RouterLink v-for="q in res?.items || []" v-else :key="q.qnaId" class="qna-card" :to="`/qna/${q.qnaId}`">
        <div class="qna-card-top">
          <span class="tag" :class="q.status === 'ANSWERED' ? 'forest' : 'coral'">{{ q.status === 'ANSWERED' ? '답변 완료' : '답변 대기' }}</span>
          <span v-if="q.isSecret" aria-label="비밀 질문">🔒</span>
          <span class="qna-card-meta">{{ q.userName }} · {{ fmtShort(q.createdAt) }} · 조회 {{ q.hit }}</span>
        </div>
        <b class="qna-card-title">{{ q.title }}<span v-if="q.answerCount" class="cmt"> [{{ q.answerCount }}]</span></b>
      </RouterLink>
    </div>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </main>
</template>

<style scoped>
.board-table .status { width: 1%; white-space: nowrap; text-align: center; }
.qna-cards { display: none; gap: 10px; }
.qna-card { display: grid; gap: 8px; padding: 14px; background: var(--white); border: var(--bd); border-radius: var(--r); box-shadow: var(--sh-sm); color: var(--ink); }
.qna-card-top { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.qna-card-meta { margin-left: auto; font-size: 12.5px; color: var(--muted); }
.qna-card-title { font-size: 15px; line-height: 1.45; overflow-wrap: anywhere; }
.qna-card-title .cmt { color: var(--coral); font-weight: 800; }
@media (max-width: 640px) {
  .qna-table { display: none; }
  .qna-cards { display: grid; }
}
</style>
