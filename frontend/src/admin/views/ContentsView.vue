<script setup>
import { computed, onMounted, ref } from 'vue';
import { adminApi } from '../api/adminApi';
import { handleAdminError, fmtDateTime } from '../utils';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

// 콘텐츠 관리 : 글은 찾아서 삭제하고, 공개 계획은 홈에 추천한다.
const SIZE = 10;
const TABS = [
  { type: 'board', label: '게시글', head: '제목' },
  { type: 'comment', label: '댓글', head: '내용' },
  { type: 'hotplace', label: '핫플레이스', head: '제목' },
  { type: 'qna', label: 'QnA 질문', head: '제목' },
  { type: 'plan', label: '공개 계획', head: '제목' },
];
const confirm = useConfirmStore();
const toast = useToastStore();

const type = ref('board');
const keyword = ref('');
const keywordInput = ref('');
const page = ref(1);
const res = ref(null);
const error = ref('');
const changingPlan = ref(null);
let loadVersion = 0;

const tab = computed(() => TABS.find((t) => t.type === type.value));
const isPlan = computed(() => type.value === 'plan');
const columns = computed(() => isPlan.value ? 6 : type.value === 'comment' ? 6 : 5);

async function load() {
  const version = ++loadVersion;
  error.value = '';
  try {
    const params = { keyword: keyword.value || undefined, page: page.value, size: SIZE };
    const result = isPlan.value ? await adminApi.plans(params) : await adminApi.contents({ type: type.value, ...params });
    if (version === loadVersion) res.value = result;
  } catch (e) {
    if (version !== loadVersion) return;
    if (e.status === 401) handleAdminError(e);
    else error.value = e.message;
  }
}
onMounted(load);

function pick(t) {
  if (t === type.value) return;
  type.value = t;
  keyword.value = '';
  keywordInput.value = '';
  page.value = 1;
  res.value = null;
  load();
}
const search = () => { keyword.value = keywordInput.value.trim(); page.value = 1; load(); };
const move = (p) => { page.value = p; load(); };

async function toggleFeatured(row) {
  if (changingPlan.value !== null) return;
  const featured = !row.featured;
  changingPlan.value = row.planId;
  try {
    let note;
    if (featured) {
      note = window.prompt('추천 한 줄을 남길까요? 비워도 돼요. (100자까지)', '');
      if (note === null) return;
      note = [...note.trim()].slice(0, 100).join('');
    } else if (!await confirm.ask({ title: '홈 추천을 해제할까요?', message: row.title, okText: '해제' })) {
      return;
    }
    const result = await adminApi.setFeatured(row.planId, featured, note);
    toast.show(result.message, 'ok');
    if (isPlan.value) await load();
  } catch (e) {
    handleAdminError(e);
  } finally {
    changingPlan.value = null;
  }
}

/** 사용자 화면에서 보는 주소 (새 탭, 일반 링크) — QnA 질문은 비밀글일 수 있어 관리자 화면에서 연다 */
const viewHref = (row) => {
  if (type.value === 'board') return `/boards/${row.id}`;
  if (type.value === 'comment') return `/boards/${row.parentId}`;
  if (type.value === 'hotplace') return `/hotplaces/${row.id}`;
  return null;
};

const REMOVE = {
  board: [(id) => adminApi.removeBoard(id), '게시글'],
  comment: [(id) => adminApi.removeComment(id), '댓글'],
  hotplace: [(id) => adminApi.removeHotplace(id), '핫플레이스'],
  qna: [(id) => adminApi.removeQna(id), 'QnA 질문'],
};

async function remove(row) {
  const [fn, name] = REMOVE[type.value];
  const extra = type.value === 'qna' ? ' 답변도 함께 지워져요.' : '';
  const ok = await confirm.ask({ title: `${name}을(를) 삭제할까요?`, message: `"${row.title}" — 삭제하면 되돌릴 수 없어요.${extra}`, okText: '삭제', danger: true });
  if (!ok) return;
  try {
    await fn(row.id);
    toast.show('삭제했어요', 'ok');
    if (res.value.items.length === 1 && page.value > 1) page.value -= 1;
    await load();
  } catch (e) {
    handleAdminError(e);
  }
}
</script>

<template>
  <div class="adm-body">
    <div class="page-head"><div><h1 class="title"><span class="hand">운영 정리</span>콘텐츠 관리</h1><p>{{ isPlan ? '홈에 보여 줄 공개 계획을 추천할 수 있어요.' : '규칙에 어긋나는 글을 찾아 지울 수 있어요.' }}</p></div></div>
    <div class="stickers adm-tabs">
      <button v-for="t in TABS" :key="t.type" type="button" class="sticker" :class="{ on: type === t.type }" @click="pick(t.type)">{{ t.label }}</button>
    </div>
    <div class="list-tools">
      <span class="muted">전체 <b style="color:var(--ink)">{{ (res?.total ?? 0).toLocaleString() }}</b>개</span>
      <form class="searchbar" @submit.prevent="search">
        <input v-model="keywordInput" name="keyword" :placeholder="`${tab.head}·작성자 검색`" maxlength="50" aria-label="검색어">
        <button class="btn btn-sm" type="submit">검색</button>
      </form>
    </div>
    <table class="board-table adm-table">
      <thead><tr>
        <template v-if="isPlan">
          <th>제목</th><th class="writer">작성자</th><th class="num">좋아요</th><th class="num">조회</th><th>추천 여부</th><th>관리</th>
        </template>
        <template v-else>
          <th class="num">번호</th><th>{{ tab.head }}</th><th v-if="type === 'comment'" class="num">글 번호</th><th class="writer">작성자</th><th class="date">작성일</th><th></th>
        </template>
      </tr></thead>
      <tbody>
        <template v-if="!res && !error"><tr v-for="n in 4" :key="n"><td :colspan="columns"><div class="skeleton sk-line"></div></td></tr></template>
        <tr v-else-if="error"><td :colspan="columns"><EmptyBox em="😢" title="목록을 불러오지 못했어요" :desc="error" /></td></tr>
        <tr v-else-if="!res.items.length"><td :colspan="columns"><EmptyBox em="🗂" :title="keyword ? '검색 결과가 없어요' : isPlan ? '아직 공개 계획이 없어요' : '아직 글이 없어요'" /></td></tr>
        <template v-else-if="isPlan">
          <tr v-for="row in res.items" :key="row.planId">
            <td class="ttl"><a :href="`/plans/${row.planId}`" target="_blank" rel="noopener">{{ row.title }}</a></td>
            <td class="writer">{{ row.userName }}</td>
            <td class="num">{{ row.likeCount }}</td>
            <td class="num">{{ row.hit }}</td>
            <td><span v-if="row.featured" class="tag forest">추천 중</span><span v-else class="muted">미추천</span></td>
            <td class="actions">
              <button class="btn btn-sm" type="button" :disabled="changingPlan !== null" @click="toggleFeatured(row)">{{ row.featured ? '추천 해제' : '추천' }}</button>
            </td>
          </tr>
        </template>
        <template v-else>
          <tr v-for="row in res.items" :key="row.id">
            <td class="num">{{ row.id }}</td>
            <td class="ttl">{{ row.title }}</td>
            <td v-if="type === 'comment'" class="num">{{ row.parentId }}</td>
            <td class="writer">{{ row.userId }}</td>
            <td class="date">{{ fmtDateTime(row.createdAt) }}</td>
            <td class="actions">
              <a v-if="viewHref(row)" class="btn btn-sm" :href="viewHref(row)" target="_blank" rel="noopener">보기</a>
              <RouterLink v-else class="btn btn-sm" :to="`/qna/${row.id}`">보기</RouterLink>
              <button class="btn btn-sm btn-danger" type="button" @click="remove(row)">삭제</button>
            </td>
          </tr>
        </template>
      </tbody>
    </table>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </div>
</template>
