<script setup>
import { onMounted, ref } from 'vue';
import { adminApi } from '../api/adminApi';
import { handleAdminError, fmtDateTime } from '../utils';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

const SIZE = 10;
const confirm = useConfirmStore();
const toast = useToastStore();

const res = ref(null);
const error = ref('');
const page = ref(1);
const keyword = ref('');
const keywordInput = ref('');

async function load() {
  error.value = '';
  try {
    res.value = await adminApi.notices({ keyword: keyword.value || undefined, page: page.value, size: SIZE });
  } catch (e) {
    if (e.status === 401) handleAdminError(e);
    else error.value = e.message;
  }
}
onMounted(load);

const search = () => { keyword.value = keywordInput.value.trim(); page.value = 1; load(); };
const move = (p) => { page.value = p; load(); };

async function remove(n) {
  const ok = await confirm.ask({ title: '공지를 삭제할까요?', message: `"${n.title}" 공지를 지워요. 삭제하면 되돌릴 수 없어요.`, okText: '삭제', danger: true });
  if (!ok) return;
  try {
    await adminApi.removeNotice(n.noticeId);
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
    <div class="page-head">
      <div><h1 class="title"><span class="hand">모두에게 알려요</span>공지 관리</h1></div>
      <RouterLink class="btn btn-coral" to="/notices/new">✎ 공지 쓰기</RouterLink>
    </div>
    <div class="list-tools">
      <span class="muted">전체 <b style="color:var(--ink)">{{ (res?.total ?? 0).toLocaleString() }}</b>개</span>
      <form class="searchbar" @submit.prevent="search">
        <input v-model="keywordInput" placeholder="제목·내용 검색" maxlength="50" aria-label="검색어">
        <button class="btn btn-sm" type="submit">검색</button>
      </form>
    </div>
    <table class="board-table adm-table">
      <thead><tr><th class="num">번호</th><th>제목</th><th class="writer">작성자</th><th class="date">작성일</th><th class="hit">조회</th><th></th></tr></thead>
      <tbody>
        <template v-if="!res && !error"><tr v-for="n in 4" :key="n"><td colspan="6"><div class="skeleton sk-line"></div></td></tr></template>
        <tr v-else-if="error"><td colspan="6"><EmptyBox em="😢" title="목록을 불러오지 못했어요" :desc="error" /></td></tr>
        <tr v-else-if="!res.items.length">
          <td colspan="6"><EmptyBox em="📢" :title="keyword ? '검색 결과가 없어요' : '등록된 공지가 없어요'" /></td>
        </tr>
        <template v-else>
          <tr v-for="n in res.items" :key="n.noticeId" :class="{ pinned: n.pinned }">
            <td class="num">{{ n.noticeId }}</td>
            <td class="ttl"><span v-if="n.pinned" class="tag coral" style="margin-right:6px">고정</span>{{ n.title }}</td>
            <td class="writer">{{ n.userName || n.userId }}</td>
            <td class="date">{{ fmtDateTime(n.createdAt) }}</td>
            <td class="hit">{{ n.hit }}</td>
            <td class="actions">
              <RouterLink class="btn btn-sm" :to="`/notices/${n.noticeId}/edit`">수정</RouterLink>
              <button class="btn btn-sm btn-danger" type="button" @click="remove(n)">삭제</button>
            </td>
          </tr>
        </template>
      </tbody>
    </table>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </div>
</template>
