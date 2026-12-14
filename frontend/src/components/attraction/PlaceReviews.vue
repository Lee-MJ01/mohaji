<script setup>
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { attractionsApi } from '@/api/attractions';
import { requireLogin } from '@/utils/apiError';
import { fmtDate } from '@/utils/format';
import StarRating from '@/components/common/StarRating.vue';

// 관광지 상세의 "다녀온 사람들 후기" : 이 장소를 태그한 게시글을 평균 별점·분포·글 카드로 보여 준다
const props = defineProps({
  attraction: { type: Object, required: true },
});
const emit = defineEmits(['summary']);

const router = useRouter();
const section = ref(null);
const res = ref(null);
const failed = ref(false);
const loading = ref(true);
let seq = 0;

async function load() {
  const my = ++seq;
  loading.value = true;
  failed.value = false;
  try {
    const r = await attractionsApi.reviews(props.attraction.no, { page: 1, size: 5 });
    if (my === seq) {
      res.value = r;
      emit('summary', { no: props.attraction.no, count: r.count, avgRating: r.avgRating });
    }
  } catch {
    if (my === seq) {
      failed.value = true;
      res.value = null;
      emit('summary', { no: props.attraction.no, count: 0 });
    }
  } finally {
    if (my === seq) loading.value = false;
  }
}
watch(() => props.attraction.no, load, { immediate: true });

function jumpTo() {
  section.value?.focus({ preventScroll: true });
  section.value?.scrollIntoView({ block: 'start' });
}
defineExpose({ jumpTo });

const maxBar = computed(() => Math.max(1, ...Object.values(res.value?.distribution || {})));
const bars = computed(() => [5, 4, 3, 2, 1].map((n) => ({ n, c: res.value?.distribution?.[n] || 0 })));

function write() {
  const to = `/boards/new?place=${props.attraction.no}`;
  if (!requireLogin('후기를 쓰려면 로그인이 필요해요. 로그인 화면으로 이동할게요.', to)) return;
  router.push(to);
}
</script>

<template>
  <section id="reviews" ref="section" class="panel place-reviews" aria-labelledby="reviews-title" tabindex="-1">
    <div class="pr-head">
      <h2 id="reviews-title">다녀온 사람들 후기</h2>
      <button type="button" class="btn btn-coral btn-sm" @click="write">✎ 후기 쓰기</button>
    </div>

    <p v-if="loading" class="muted">후기를 불러오는 중이에요…</p>
    <p v-else-if="failed" class="muted">후기를 불러오지 못했어요. <button type="button" class="linkish" @click="load">다시 시도</button></p>
    <template v-else-if="res">
      <p v-if="!res.count" class="muted pr-empty">아직 후기가 없어요. 다녀오셨다면 첫 후기를 남겨 주세요!</p>
      <template v-else>
        <div class="pr-summary">
          <div class="pr-avg">
            <b v-if="res.avgRating != null">★ {{ res.avgRating.toFixed(1) }}</b>
            <b v-else>★ -</b>
            <small>후기 {{ res.count }}개<template v-if="res.ratedCount"> · 별점 {{ res.ratedCount }}명</template></small>
          </div>
          <ul v-if="res.ratedCount" class="pr-bars" aria-label="별점 분포">
            <li v-for="b in bars" :key="b.n">
              <span class="pr-n">{{ b.n }}점</span>
              <span class="pr-bar"><i :style="{ width: `${(b.c / maxBar) * 100}%` }"></i></span>
              <span class="pr-c">{{ b.c }}</span>
            </li>
          </ul>
        </div>
        <ul class="pr-list">
          <li v-for="r in res.items" :key="r.boardId">
            <RouterLink :to="`/boards/${r.boardId}`" class="pr-card">
              <div class="pr-card-top">
                <b>{{ r.title }}</b>
                <StarRating v-if="r.rating" :model-value="r.rating" readonly label="별점" />
              </div>
              <p>{{ r.excerpt }}</p>
              <small class="muted">{{ r.writerName }} · {{ fmtDate(r.createdAt) }}<template v-if="r.commentCount"> · 댓글 {{ r.commentCount }}</template></small>
            </RouterLink>
          </li>
        </ul>
        <RouterLink v-if="res.count > res.items.length" class="link-arrow" :to="{ path: '/boards', query: { attractionNo: String(attraction.no) } }">
          후기 더 보기 ({{ res.count }}개) →
        </RouterLink>
      </template>
    </template>
  </section>
</template>

<style scoped>
.place-reviews { margin-top: 24px; }
.pr-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.pr-head h2 { margin: 0; font-size: 20px; }
.pr-empty { margin: 4px 0 0; }
.pr-summary { display: flex; align-items: center; gap: 28px; flex-wrap: wrap; margin-bottom: 14px; }
.pr-avg { display: grid; gap: 2px; }
.pr-avg b { font-family: var(--disp); font-size: 30px; font-weight: 400; color: #e08a00; line-height: 1.1; }
.pr-avg small { color: var(--muted); font-size: 12.5px; }
.pr-bars { list-style: none; margin: 0; padding: 0; display: grid; gap: 3px; flex: 1; min-width: 200px; max-width: 360px; }
.pr-bars li { display: grid; grid-template-columns: 30px 1fr 24px; align-items: center; gap: 8px; font-size: 12px; }
.pr-bar { height: 8px; background: var(--paper); border: 1px solid var(--line); border-radius: 999px; overflow: hidden; }
.pr-bar i { display: block; height: 100%; background: #ff9f1c; }
.pr-c { color: var(--muted); text-align: right; }
.pr-list { list-style: none; margin: 0 0 12px; padding: 0; display: grid; gap: 10px; }
.pr-card { display: grid; gap: 4px; padding: 12px 14px; background: var(--white); border: var(--bd); border-radius: 12px; color: var(--ink); text-decoration: none; }
.pr-card:hover { background: var(--mustard-s); }
.pr-card-top { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.pr-card-top b { min-width: 0; overflow-wrap: anywhere; }
.pr-card p { margin: 0; font-size: 13.5px; line-height: 1.5; color: var(--ink); overflow-wrap: anywhere; }
</style>
