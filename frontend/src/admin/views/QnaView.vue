<script setup>
import { onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { adminApi } from '../api/adminApi';
import { handleAdminError, fmtDateTime } from '../utils';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

const SIZE = 10;
const router = useRouter();

const FILTERS = [['', '전체'], ['false', '답변 대기'], ['true', '답변 완료']];
const res = ref(null);
const error = ref('');
const page = ref(1);
const answered = ref('false'); // 기본은 미답변만 — 답변할 것부터 보여 준다
const key = ref('title');
const word = ref('');
const wordInput = ref('');

async function load() {
  error.value = '';
  try {
    res.value = await adminApi.qnaList({
      answered: answered.value === '' ? undefined : answered.value, key: key.value, word: word.value || undefined, page: page.value, size: SIZE,
    });
  } catch (e) {
    if (e.status === 401) handleAdminError(e);
    else error.value = e.message;
  }
}
onMounted(load);

const pick = (v) => { answered.value = v; page.value = 1; load(); };
const search = () => { word.value = wordInput.value.trim(); page.value = 1; load(); };
const move = (p) => { page.value = p; load(); };
</script>

<template>
  <div class="adm-body">
    <div class="page-head"><div><h1 class="title"><span class="hand">궁금증 해결</span>QnA 답변</h1><p>답변 대기 질문부터 보여 줘요. 비밀 질문도 볼 수 있어요.</p></div></div>
    <div class="list-tools">
      <div class="stickers">
        <button v-for="[v, label] in FILTERS" :key="v" type="button" class="sticker" :class="{ on: answered === v }" @click="pick(v)">{{ label }}</button>
      </div>
      <form class="searchbar" @submit.prevent="search">
        <select v-model="key" aria-label="검색 기준">
          <option value="title">제목</option>
          <option value="content">내용</option>
          <option value="writer">작성자</option>
        </select>
        <input v-model="wordInput" placeholder="검색어" maxlength="50" aria-label="검색어">
        <button class="btn btn-sm" type="submit">검색</button>
      </form>
    </div>
    <table class="board-table adm-table">
      <thead><tr><th class="num">번호</th><th>제목</th><th class="writer">작성자</th><th class="writer">상태</th><th class="date">작성일</th></tr></thead>
      <tbody>
        <template v-if="!res && !error"><tr v-for="n in 4" :key="n"><td colspan="5"><div class="skeleton sk-line"></div></td></tr></template>
        <tr v-else-if="error"><td colspan="5"><EmptyBox em="😢" title="목록을 불러오지 못했어요" :desc="error" /></td></tr>
        <tr v-else-if="!res.items.length"><td colspan="5"><EmptyBox em="❓" title="해당하는 질문이 없어요" /></td></tr>
        <template v-else>
          <tr v-for="q in res.items" :key="q.qnaId" class="clickable" @click="router.push(`/qna/${q.qnaId}`)">
            <td class="num">{{ q.qnaId }}</td>
            <td class="ttl"><span v-if="q.isSecret">🔒 </span>{{ q.title }}</td>
            <td class="writer">{{ q.userName || q.userId }}</td>
            <td class="writer"><span class="tag" :class="q.status === 'ANSWERED' ? 'forest' : 'coral'">{{ q.status === 'ANSWERED' ? '답변 완료' : '답변 대기' }}</span></td>
            <td class="date">{{ fmtDateTime(q.createdAt) }}</td>
          </tr>
        </template>
      </tbody>
    </table>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </div>
</template>
