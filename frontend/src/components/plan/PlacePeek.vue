<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { attractionsApi } from '@/api/attractions';
import { areaText } from '@/utils/format';
import { typeName } from '@/utils/constants';
import { loadReviewSummary, reviewLabel } from '@/utils/reviewSummary';
import PhotoGallery from '@/components/attraction/PhotoGallery.vue';
import WeatherWidget from '@/components/attraction/WeatherWidget.vue';
import SunWidget from '@/components/attraction/SunWidget.vue';
import NearbyTabs from '@/components/attraction/NearbyTabs.vue';

// 에디터 안에서 장소 정보를 훑어보는 패널 : 검색 결과를 눌렀을 때 상세 화면으로 나가지 않고 읽는다
const props = defineProps({
  /** 검색 결과 한 건 (AttractionSearchPanel 이 focus/add 로 내보내는 것과 같은 객체) */
  attraction: { type: Object, required: true },
  /** 검색 서랍 안 검색 창 자리에 겹쳐 띄운다 (넓은 화면). 좁은 화면은 그대로 아래 시트 */
  docked: { type: Boolean, default: false },
});
const emit = defineEmits(['add', 'close']);

const detail = ref(null);
const hours = ref(null);
const loading = ref(true);
const failed = ref(false);
const expanded = ref(false);
const review = ref(null); // { count, avg } 장소 후기 요약
let seq = 0;

async function load() {
  const my = ++seq;
  detail.value = null;
  hours.value = null;
  review.value = null;
  failed.value = false;
  loading.value = true;
  expanded.value = false;
  loadReviewSummary([props.attraction.no]).then((m) => { if (my === seq) review.value = m[props.attraction.no] || null; });
  try {
    const res = await attractionsApi.get(props.attraction.no);
    if (my === seq) {
      detail.value = res;
      Promise.resolve(attractionsApi.hours?.(props.attraction.no))
        .then((h) => { if (my === seq && h?.available) hours.value = h; })
        .catch(() => { /* 조용히 생략 */ });
    }
  } catch {
    if (my === seq) failed.value = true;
  } finally {
    if (my === seq) loading.value = false;
  }
}
watch(() => props.attraction.no, load, { immediate: true });

const a = computed(() => detail.value || props.attraction);
const hasPos = computed(() => !!(detail.value?.latitude && detail.value?.longitude));
const address = computed(() => [a.value.addr1, a.value.addr2].filter(Boolean).join(' ') || areaText(a.value));
// 소개의 HTML 은 DOMParser 로 텍스트만 뽑아 쓴다 (HTML 직접 삽입 금지)
const overview = computed(() => {
  const html = (detail.value?.overview || '').replace(/<br\s*\/?>/gi, '\n');
  return new DOMParser().parseFromString(html, 'text/html').body.textContent.trim();
});
const longText = computed(() => overview.value.length > 110 || overview.value.includes('\n'));

/** 후기는 편집 중인 계획을 떠나지 않게 새 탭의 장소 상세(후기 칸)로 연다 */
const openReviews = () => window.open(`/attractions/${props.attraction.no}#reviews`, '_blank', 'noopener');

const onKey = (e) => { if (e.key === 'Escape') emit('close'); };
onMounted(() => window.addEventListener('keydown', onKey));
onBeforeUnmount(() => window.removeEventListener('keydown', onKey));
</script>

<template>
  <aside class="place-peek" :class="{ docked }" role="dialog" aria-label="장소 정보">
    <button v-if="docked" class="pp-back" type="button" @click="emit('close')">← 검색 결과</button>
    <header class="pp-head">
      <div class="pp-title">
        <span class="tag" :data-type="a.contentTypeId">{{ typeName(a.contentTypeId) }}</span>
        <h3>{{ a.title }}</h3>
        <p class="muted">{{ address }}</p>
        <a v-if="review" class="pp-review" :href="`/attractions/${attraction.no}#reviews`" @click.prevent="openReviews">{{ reviewLabel(review) }}</a>
      </div>
      <button class="pp-close" type="button" aria-label="닫기" @click="emit('close')">×</button>
    </header>

    <div class="pp-body">
      <div v-if="loading" class="pp-skel" aria-busy="true">
        <div class="skeleton sk-line" style="height:140px"></div>
        <div class="skeleton sk-line" style="height:14px;margin-top:10px"></div>
        <div class="skeleton sk-line" style="height:14px;margin-top:6px;width:70%"></div>
      </div>
      <p v-else-if="failed" class="muted pp-error">
        정보를 불러오지 못했어요
        <button class="linkish" type="button" @click="load">다시 시도</button>
      </p>
      <template v-else-if="detail">
        <PhotoGallery :key="detail.no" :attraction="detail" />
        <div v-if="hours?.available" class="pp-hours">
          <small v-if="hours.openHours">🕒 {{ hours.openHours }}</small>
          <small v-if="hours.restDate">🗓 휴무 · {{ hours.restDate }}</small>
          <small v-if="hours.breakTime && !(hours.openHours || '').includes(hours.breakTime)">☕ 브레이크타임 · {{ hours.breakTime }}</small>
        </div>
        <div v-if="overview" class="pp-overview">
          <p :class="{ clamp: longText && !expanded }">{{ overview }}</p>
          <button v-if="longText" class="linkish" type="button" @click="expanded = !expanded">{{ expanded ? '접기' : '더 보기' }}</button>
        </div>
        <template v-if="hasPos">
          <WeatherWidget :key="`w${detail.no}`" :lat="detail.latitude" :lng="detail.longitude" />
          <SunWidget :key="`s${detail.no}`" :lat="detail.latitude" :lng="detail.longitude" />
        </template>
        <NearbyTabs :key="`n${detail.no}`" :attraction="detail" />
      </template>
    </div>

    <footer class="pp-foot">
      <button class="btn btn-sm btn-yellow" type="button" @click="emit('add', attraction)">＋ 담기</button>
      <a class="link-arrow" :href="`/attractions/${attraction.no}`" target="_blank" rel="noopener">자세히 보기 ↗</a>
    </footer>
  </aside>
</template>

<style scoped>
.place-peek { position: absolute; z-index: 650; top: 14px; left: 408px; right: 100px; max-width: 380px; max-height: calc(100% - 28px); display: flex; flex-direction: column; background: var(--lining); border: var(--bd); border-radius: var(--r-xl); box-shadow: var(--sh-case); overflow: hidden; }
.pp-head { display: flex; gap: 8px; align-items: flex-start; padding: 12px 12px 10px 14px; background: var(--white); border-bottom: 1.5px dashed var(--line); }
.pp-title { flex: 1; min-width: 0; }
.pp-title h3 { font-family: var(--disp); font-weight: 400; font-size: 19px; line-height: 1.25; margin: 6px 0 2px; color: var(--navy); word-break: keep-all; }
.pp-title p { font-size: 12.5px; }
.pp-review { display: inline-block; margin-top: 4px; font-size: 12.5px; font-weight: 700; color: var(--case); text-decoration: underline; }
.pp-close { flex: none; width: 32px; height: 32px; border: 1.5px solid var(--line); border-radius: 50%; background: var(--white); color: var(--navy); font-size: 20px; line-height: 1; cursor: pointer; transition: background-color var(--t-fast), color var(--t-fast), border-color var(--t-fast); }
.pp-close:hover { background: var(--case-s); border-color: var(--case); color: var(--case); }
/* 칸 폭을 패널 폭에 묶는다 : 기본(auto) 이면 사진·날씨 위젯의 최소 폭만큼 넓어져 오른쪽이 잘리고 가로 스크롤이 생긴다 */
.pp-body { flex: 1; overflow-y: auto; overflow-x: hidden; padding: 12px 14px; display: grid; grid-template-columns: minmax(0, 1fr); gap: 12px; align-content: start; min-height: 0; }
.pp-body > * { min-width: 0; max-width: 100%; }
.pp-body :deep(img) { max-width: 100%; }
.pp-error { font-size: 13px; }
.pp-hours { display: grid; gap: 4px; padding: 8px 10px; background: var(--white); border: 1.5px dashed var(--line); border-radius: 12px; font-size: 12.5px; color: var(--navy); }
.pp-overview p { font-size: 13.5px; line-height: 1.6; white-space: pre-line; }
.pp-overview p.clamp { display: -webkit-box; -webkit-line-clamp: 4; line-clamp: 4; -webkit-box-orient: vertical; overflow: hidden; }
.pp-foot { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 10px 14px; background: var(--white); border-top: 1.5px dashed var(--line); }
/* 상세 화면용 위젯을 좁은 패널에 맞춘다 */
.pp-body :deep(.panel) { padding: 14px; box-shadow: var(--sh-sm); }
.pp-body :deep(.panel + .panel) { margin-top: 0; }
.pp-body :deep(.tabs) { margin: 4px 0 10px; }
.pp-body :deep(.tabs button) { padding: 6px 10px; font-size: 13px; }
.pp-body :deep(.scrap) { columns: 2 120px !important; }
.pp-body :deep(.pc-grid) { grid-template-columns: 1fr; }
/* 검색 서랍 안 (넓은 화면) : 검색 창과 같은 자리·크기로 겹친다 — 서랍 높이를 다 쓴다 */
.pp-back { display: none; }
@media (min-width: 1101px) {
  .place-peek.docked { position: relative; top: auto; left: auto; right: auto; width: 100%; max-width: none; height: 100%; max-height: 100%; }
  .place-peek.docked .pp-back { display: block; flex: none; text-align: left; border: 0; border-bottom: 1.5px dashed var(--line); background: var(--case-s); color: var(--case-d); padding: 9px 14px; font-size: 13px; font-weight: 800; cursor: pointer; transition: background-color var(--t-fast), color var(--t-fast); }
  .place-peek.docked .pp-back:hover { background: var(--case); color: var(--white); }
}
/* 1100px 이하는 편집 패널이 지도 아래로 겹쳐 올라오므로 화면 아래 시트로 띄운다 */
@media (max-width: 1100px) {
  .place-peek { position: fixed; z-index: 1100; left: 0; right: 0; bottom: 0; top: auto; width: auto; max-width: none; max-height: 70vh; border-radius: 20px 20px 0 0; border-bottom: 0; }
}
@media (min-width: 761px) and (max-width: 1100px) { .place-peek { left: auto; right: 16px; width: 400px; bottom: 16px; border-bottom: var(--bd); border-radius: var(--r-xl); } }
</style>
