<script setup>
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { attractionsApi } from '@/api/attractions';
import { useAuthStore } from '@/stores/auth';
import { useBookmarksStore } from '@/stores/bookmarks';
import { usePlanPickerStore } from '@/stores/planPicker';
import { useToastStore } from '@/stores/toast';
import { areaText } from '@/utils/format';
import { typeName } from '@/utils/constants';
import PhotoGallery from '@/components/attraction/PhotoGallery.vue';
import WeatherWidget from '@/components/attraction/WeatherWidget.vue';
import SunWidget from '@/components/attraction/SunWidget.vue';
import NearbyTabs from '@/components/attraction/NearbyTabs.vue';
import MiniMap from '@/components/attraction/MiniMap.vue';
import PlaceReviews from '@/components/attraction/PlaceReviews.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import ExternalMapLinks from '@/components/common/ExternalMapLinks.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const bookmarks = useBookmarksStore();
const picker = usePlanPickerStore();
const toast = useToastStore();

const a = ref(null);
const hours = ref(null);
const error = ref(null);
const tabsRef = ref(null);
const reviewsRef = ref(null);
const reviewSummary = ref(null);
const no = computed(() => route.params.no);
const hasPos = computed(() => !!(a.value?.latitude && a.value?.longitude));
const bookmarked = computed(() => (a.value ? bookmarks.isBookmarked({ attractionNo: a.value.no }) : false));
function updateReviewSummary(summary) {
  if (String(summary.no) === String(no.value)) reviewSummary.value = summary;
}
function openBookmark() {
  if (!a.value) return;
  bookmarks.openPicker({ targetType: 'ATTRACTION', attractionNo: a.value.no, title: a.value.title });
}

// 홈페이지 필드는 HTML 일 수 있어 DOMParser 로 링크·텍스트만 뽑는다 (HTML 직접 삽입 금지)
const homepage = computed(() => {
  const raw = a.value?.homepage;
  if (!raw) return null;
  const doc = new DOMParser().parseFromString(raw, 'text/html');
  const href = doc.querySelector('a')?.getAttribute('href') || doc.body.textContent.trim();
  if (!/^https?:\/\//.test(href || '')) return { text: doc.body.textContent.trim() };
  let host = href;
  try { host = new URL(href).hostname; } catch { /* 그대로 */ }
  return { href, text: `${host} ↗` };
});
const fullAddress = computed(() => [a.value?.addr1, a.value?.addr2].filter(Boolean).join(' ').trim());
const info = computed(() => {
  const rows = [
    ['📍', fullAddress.value, true],
    ['☎', a.value.tel, false],
  ];
  if (hours.value?.available) {
    if (hours.value.openHours) rows.push(['🕒', hours.value.openHours, false]);
    if (hours.value.restDate) rows.push(['🗓', `휴무: ${hours.value.restDate}`, false]);
    if (hours.value.breakTime && !(hours.value.openHours || '').includes(hours.value.breakTime)) {
      rows.push(['☕', `브레이크타임: ${hours.value.breakTime}`, false]);
    }
  }
  return rows.filter(([, v]) => v);
});

async function copyAddress() {
  if (!fullAddress.value) return;
  try {
    await navigator.clipboard.writeText(fullAddress.value);
    toast.show('주소를 복사했어요.', 'ok');
  } catch {
    toast.show('주소를 복사하지 못했어요. 직접 선택해 복사해 주세요.', 'err');
  }
}

function goBack() {
  if (typeof window !== 'undefined' && window.history.state?.back?.startsWith('/attractions')) {
    router.back();
  } else {
    router.push('/attractions');
  }
}

async function load() {
  const targetNo = no.value;
  a.value = null;
  reviewSummary.value = null;
  hours.value = null;
  error.value = null;
  try {
    a.value = await attractionsApi.get(targetNo);
    document.title = `${a.value.title} · 뭐하지`;
    Promise.resolve(attractionsApi.hours?.(targetNo))
      .then((h) => { if (no.value === targetNo && h?.available) hours.value = h; })
      .catch(() => { /* 영업시간 미제공·오류는 조용히 생략 */ });
  } catch (e) {
    error.value = { title: e.status === 404 ? '관광지를 찾을 수 없어요' : '정보를 불러오지 못했어요', desc: e.message };
  }
}
// /attractions/1 → /attractions/2 처럼 같은 화면에서 번호만 바뀌어도 다시 불러온다
watch(no, () => { if (route.name === 'attraction-detail') load(); }, { immediate: true });
watch(() => auth.isLoggedIn, (v) => { if (v) bookmarks.load(); }, { immediate: true });
</script>

<template>
  <main id="detail" class="wrap">
    <EmptyBox v-if="error" em="🧭" :title="error.title" :desc="error.desc">
      <RouterLink class="btn btn-coral" to="/attractions">관광지 찾기로</RouterLink>
    </EmptyBox>

    <template v-else-if="a">
      <div class="detail-back">
        <button type="button" class="btn btn-ghost btn-sm" @click="goBack">← 목록으로</button>
      </div>
      <div class="detail-top">
        <PhotoGallery :key="a.no" :attraction="a" />
        <div>
          <span class="tag" :data-type="a.contentTypeId">{{ typeName(a.contentTypeId) }}</span>
          <h1 class="page-title" style="margin:10px 0 4px">{{ a.title }}</h1>
          <button v-if="reviewSummary?.count" type="button" class="btn btn-sm" aria-controls="reviews" @click="reviewsRef?.jumpTo()">
            <template v-if="reviewSummary.avgRating != null">★ {{ reviewSummary.avgRating.toFixed(1) }} · </template>후기 {{ reviewSummary.count }}개
          </button>
          <p class="muted">{{ areaText(a) }}</p>
          <div class="info-list">
            <div v-for="[k, v, copyable] in info" :key="k">
              <span>{{ k }}</span>
              <span class="info-val">
                <span>{{ v }}</span>
                <button v-if="copyable" type="button" class="btn btn-ghost btn-sm copy-addr" @click="copyAddress">주소 복사</button>
              </span>
            </div>
            <div v-if="homepage">
              <span>🔗</span>
              <span>
                <a v-if="homepage.href" class="link-arrow" :href="homepage.href" target="_blank" rel="noopener noreferrer">{{ homepage.text }}</a>
                <template v-else>{{ homepage.text }}</template>
              </span>
            </div>
          </div>
          <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center">
            <button class="btn btn-coral" type="button" @click="picker.show(a.no)">🧳 여행 계획에 담기</button>
            <button class="btn" :class="{ 'btn-yellow': bookmarked }" type="button" @click="openBookmark">
              {{ bookmarked ? '🔖 찜 폴더에 담김' : '🔖 찜 폴더에 담기' }}
            </button>
            <button class="btn" type="button" @click="tabsRef?.open('hot')">📷 근처 핫플</button>
          </div>
          <div class="detail-directions">
            <ExternalMapLinks :to="a" label="🧭 길찾기" />
          </div>
          <MiniMap v-if="hasPos" :key="a.no" :lat="a.latitude" :lng="a.longitude" :type="a.contentTypeId" />
        </div>
      </div>

      <div class="widgets">
        <template v-if="hasPos">
          <WeatherWidget :key="a.no" :lat="a.latitude" :lng="a.longitude" />
          <SunWidget :key="a.no" :lat="a.latitude" :lng="a.longitude" />
        </template>
        <template v-else>
          <div class="panel"><p class="muted">위치 정보가 없어 날씨를 볼 수 없어요.</p></div>
          <div class="panel"><p class="muted">위치 정보가 없어 일출·일몰을 볼 수 없어요.</p></div>
        </template>
      </div>

      <PlaceReviews :key="`r${a.no}`" ref="reviewsRef" :attraction="a"
                    @summary="updateReviewSummary" />

      <NearbyTabs ref="tabsRef" :key="a.no" :attraction="a" />
    </template>
  </main>
</template>

<style scoped>
.detail-back { margin-bottom: 10px; }
.info-val { display: inline-flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.copy-addr { height: 26px; padding: 0 8px; font-size: 12px; }
.detail-directions { margin-top: 10px; }
</style>
