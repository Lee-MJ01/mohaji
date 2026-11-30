<script setup>
import { onMounted, ref } from 'vue';
import { adminApi } from '../api/adminApi';
import { actionLabel, fmtDateTime } from '../utils';
import EmptyBox from '@/components/common/EmptyBox.vue';

const stats = ref(null);
const logs = ref(null);
const error = ref('');

const cells = () => [['회원', stats.value.members], ['여행 계획', stats.value.plans], ['핫플레이스', stats.value.hotplaces], ['게시글', stats.value.boards], ['뉴스', stats.value.news]];

onMounted(async () => {
  try {
    [stats.value, logs.value] = await Promise.all([adminApi.stats(), adminApi.logs(10)]);
  } catch (e) {
    error.value = e.message;
  }
});
</script>

<template>
  <div class="adm-body">
    <div class="page-head">
      <div><h1 class="title"><span class="hand">관리실</span>대시보드</h1></div>
      <div style="display:flex;gap:8px;flex-wrap:wrap">
        <RouterLink class="btn btn-coral" to="/attractions/new">+ 관광지 등록</RouterLink>
        <RouterLink class="btn" to="/notices/new">+ 공지 쓰기</RouterLink>
      </div>
    </div>
    <p class="adm-notice">처음 받은 계정이라면 첫 로그인 후 비밀번호를 바꿔 주세요. <RouterLink to="/accounts">비밀번호 바꾸러 가기</RouterLink></p>

    <EmptyBox v-if="error" em="😢" title="정보를 불러오지 못했어요" :desc="error" />
    <template v-else>
      <div class="stat-grid" style="grid-template-columns:repeat(auto-fit,minmax(150px,1fr))">
        <template v-if="stats">
          <div v-for="[k, v] in cells()" :key="k" class="stat"><b>{{ Number(v).toLocaleString() }}</b><span>{{ k }}</span></div>
        </template>
      </div>
      <section class="panel" style="margin-top:22px">
        <div class="panel-head"><h3>최근 관리 기록</h3><span class="muted">최근 10건</span></div>
        <p v-if="!logs" class="muted">불러오는 중…</p>
        <p v-else-if="!logs.length" class="muted">아직 관리 기록이 없어요.</p>
        <table v-else class="board-table adm-table">
          <thead><tr><th class="date">시각</th><th class="writer">관리자</th><th class="writer">작업</th><th>내용</th></tr></thead>
          <tbody>
            <tr v-for="l in logs" :key="l.logId">
              <td class="date">{{ fmtDateTime(l.createdAt) }}</td>
              <td class="writer">{{ l.adminId }}</td>
              <td class="writer"><span class="tag">{{ actionLabel(l.action) }}</span></td>
              <td class="ttl">{{ l.summary }}</td>
            </tr>
          </tbody>
        </table>
      </section>
    </template>
  </div>
</template>
