<script setup>
import { onMounted, ref } from 'vue';
import { attractionsApi } from '@/api/attractions';
import { handleAdminError } from '../utils';
import { areaText } from '@/utils/format';
import { CONTENT_TYPES, typeName } from '@/utils/constants';
import RegionSelect from '@/components/common/RegionSelect.vue';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

// 관광지 관리 목록 : 사용자 화면과 같은 검색 API(/api/attractions)를 쓴다 — 이 API 는 공개 API 라 관리자 권한이 필요 없다
const SIZE = 10;

const res = ref(null);
const error = ref('');
const page = ref(1);
const form = ref({ sido: '', gugun: '', contentTypeId: '', keyword: '' });
let applied = { ...form.value };

async function load() {
  error.value = '';
  try {
    res.value = await attractionsApi.list({
      sidoCode: applied.sido || undefined, gugunCode: applied.gugun || undefined,
      contentTypeId: applied.contentTypeId || undefined, keyword: applied.keyword || undefined, page: page.value, size: SIZE,
    });
  } catch (e) {
    if (e.status === 401) handleAdminError(e);
    else error.value = e.message;
  }
}
onMounted(load);

function search() {
  applied = { ...form.value, keyword: form.value.keyword.trim() };
  page.value = 1;
  load();
}
const move = (p) => { page.value = p; load(); };
</script>

<template>
  <div class="adm-body">
    <div class="page-head">
      <div><h1 class="title"><span class="hand">여행지 가꾸기</span>관광지 관리</h1></div>
      <RouterLink class="btn btn-coral" to="/attractions/new">+ 관광지 등록</RouterLink>
    </div>
    <form class="panel" style="margin-bottom:18px;display:grid;gap:12px" @submit.prevent="search">
      <div class="row" style="flex-wrap:wrap">
        <RegionSelect v-model:sido="form.sido" v-model:gugun="form.gugun" />
        <select v-model="form.contentTypeId" class="select" style="width:auto" aria-label="유형">
          <option value="">전체 유형</option>
          <option v-for="t in CONTENT_TYPES" :key="t.id" :value="String(t.id)">{{ t.name }}</option>
        </select>
        <input v-model="form.keyword" class="input" style="flex:1;min-width:180px;width:auto" placeholder="관광지 이름 검색" maxlength="50" aria-label="검색어">
        <button class="btn btn-sm" type="submit">검색</button>
      </div>
    </form>
    <div class="list-tools"><span class="muted">전체 <b style="color:var(--ink)">{{ (res?.total ?? 0).toLocaleString() }}</b>곳</span></div>
    <table class="board-table adm-table">
      <thead><tr><th class="num">번호</th><th>이름</th><th class="writer">유형</th><th class="writer">지역</th><th></th></tr></thead>
      <tbody>
        <template v-if="!res && !error"><tr v-for="n in 4" :key="n"><td colspan="5"><div class="skeleton sk-line"></div></td></tr></template>
        <tr v-else-if="error"><td colspan="5"><EmptyBox em="😢" title="목록을 불러오지 못했어요" :desc="error" /></td></tr>
        <tr v-else-if="!res.items.length"><td colspan="5"><EmptyBox em="🗺" title="검색 결과가 없어요" desc="다른 조건으로 찾아보세요." /></td></tr>
        <template v-else>
          <tr v-for="a in res.items" :key="a.no">
            <td class="num">{{ a.no }}</td>
            <td class="ttl">{{ a.title }}</td>
            <td class="writer">{{ typeName(a.contentTypeId) }}</td>
            <td class="writer">{{ areaText(a) }}</td>
            <td class="actions">
              <a class="btn btn-sm" :href="`/attractions/${a.no}`" target="_blank" rel="noopener">보기</a>
              <RouterLink class="btn btn-sm btn-coral" :to="`/attractions/${a.no}/edit`">수정</RouterLink>
            </td>
          </tr>
        </template>
      </tbody>
    </table>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </div>
</template>
