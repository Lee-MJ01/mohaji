<script setup>
import { onMounted, ref } from 'vue';
import { adminApi } from '@/api/admin';
import { useToastStore } from '@/stores/toast';
import { usePopIn } from '@/composables/usePopIn';
import { handleApiError } from '@/utils/apiError';
import { fmtDate } from '@/utils/format';
import EmptyBox from '@/components/common/EmptyBox.vue';

const toast = useToastStore();
const root = ref(null);
usePopIn(root);

const stats = ref(null);
const error = ref('');
const crawling = ref(false);

const cells = () => [['회원', stats.value.members], ['여행 계획', stats.value.plans], ['핫플레이스', stats.value.hotplaces], ['게시글', stats.value.boards], ['뉴스', stats.value.news]];
const info = () => (stats.value.lastCrawledAt
  ? `마지막 수집 : ${fmtDate(stats.value.lastCrawledAt)} ${String(stats.value.lastCrawledAt).slice(11, 16)} · 저장된 기사 ${Number(stats.value.news).toLocaleString()}건`
  : '아직 수집한 기사가 없어요.');

async function load() {
  try {
    stats.value = await adminApi.stats();
  } catch (e) {
    error.value = e.message;
  }
}
onMounted(load);

async function crawl() {
  crawling.value = true;
  try {
    const r = await adminApi.crawlNews();
    toast.show(`새 기사 ${r.inserted}건을 담았어요`, 'ok');
    await load();
  } catch (e) {
    handleApiError(e);
  } finally {
    crawling.value = false;
  }
}
</script>

<template>
  <main id="admin" ref="root" class="wrap">
    <div class="page-head">
      <div><h1 class="title"><span class="hand">관리실</span>관리자 대시보드</h1></div>
      <div style="display:flex;gap:8px;flex-wrap:wrap">
        <RouterLink class="btn btn-coral" to="/admin/attractions/new">+ 관광지 등록</RouterLink>
        <RouterLink class="btn" to="/notices/new">+ 공지 쓰기</RouterLink>
      </div>
    </div>
    <EmptyBox v-if="error" em="😢" title="통계를 불러오지 못했어요" :desc="error" />
    <div v-else class="stat-grid" style="grid-template-columns:repeat(auto-fit,minmax(170px,1fr))">
      <template v-if="stats">
        <div v-for="[k, v] in cells()" :key="k" class="stat" data-pop><b>{{ Number(v).toLocaleString() }}</b><span>{{ k }}</span></div>
      </template>
    </div>
    <div class="panel" style="margin-top:22px">
      <div class="panel-head">
        <h3>뉴스 수집</h3>
        <button class="btn btn-yellow btn-sm" type="button" :disabled="crawling" @click="crawl">{{ crawling ? '수집 중… (1분쯤 걸려요)' : '↻ 지금 수집' }}</button>
      </div>
      <p class="muted">{{ stats ? info() : '불러오는 중…' }}</p>
    </div>
  </main>
</template>
