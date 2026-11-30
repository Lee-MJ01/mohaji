<script setup>
import { onMounted, ref } from 'vue';
import { adminApi } from '../api/adminApi';
import { handleAdminError, fmtDateTime } from '../utils';
import { useToastStore } from '@/stores/toast';

const toast = useToastStore();
const stats = ref(null);
const error = ref('');
const crawling = ref(false);

async function load() {
  try {
    stats.value = await adminApi.stats();
  } catch (e) {
    if (e.status === 401) handleAdminError(e);
    else error.value = e.message;
  }
}
onMounted(load);

const info = () => (stats.value.lastCrawledAt
  ? `마지막 수집 : ${fmtDateTime(stats.value.lastCrawledAt)} · 저장된 기사 ${Number(stats.value.news).toLocaleString()}건`
  : '아직 수집한 기사가 없어요.');

async function crawl() {
  crawling.value = true;
  try {
    const r = await adminApi.crawlNews();
    toast.show(`새 기사 ${r.inserted}건을 담았어요`, 'ok');
    await load();
  } catch (e) {
    handleAdminError(e);
  } finally {
    crawling.value = false;
  }
}
</script>

<template>
  <div class="adm-body">
    <div class="page-head"><div><h1 class="title"><span class="hand">따끈한 소식</span>뉴스 수집</h1><p>뉴스는 6시간마다 자동으로 모아요. 바로 새로 받고 싶을 때만 눌러 주세요.</p></div></div>
    <section class="panel">
      <div class="panel-head">
        <h3>수집 현황</h3>
        <button class="btn btn-yellow btn-sm" type="button" :disabled="crawling" @click="crawl">{{ crawling ? '수집 중… (1분쯤 걸려요)' : '↻ 지금 수집' }}</button>
      </div>
      <p v-if="error" class="hint err">{{ error }}</p>
      <p v-else class="muted">{{ stats ? info() : '불러오는 중…' }}</p>
    </section>
  </div>
</template>
