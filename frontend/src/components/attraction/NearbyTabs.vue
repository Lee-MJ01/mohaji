<script setup>
import { computed, onMounted, ref } from 'vue';
import { attractionsApi } from '@/api/attractions';
import { feedsApi } from '@/api/feeds';
import { fmtRelative } from '@/utils/format';
import PostcardCard from '@/components/common/PostcardCard.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import { usePopIn } from '@/composables/usePopIn';

// 상세 하단 탭 : 소개 · 주변 충전소 · 근처 핫플 · 관련 뉴스 · 근처 관광지 (탭을 열 때 불러온다)
const props = defineProps({ attraction: { type: Object, required: true }, initial: { type: String, default: 'info' } });
defineExpose({ open });

const a = props.attraction;
const hasPos = !!(a.latitude && a.longitude);
const TABS = [
  { id: 'info', label: '소개' }, { id: 'ev', label: '주변 충전소 ⚡' }, { id: 'hot', label: '근처 핫플' },
  { id: 'news', label: '관련 뉴스' }, { id: 'near', label: '근처 관광지' },
];

const tab = ref(props.initial);
const panel = ref(null);
usePopIn(panel); // 근처 관광지 엽서 카드(data-pop) 등장
const loading = ref(props.initial !== 'info');
const error = ref('');
const data = ref(null);
const brokenImages = ref(new Set());

// 소개의 HTML 은 DOMParser 로 텍스트만 뽑아 쓴다 (HTML 직접 삽입 금지)
const overview = computed(() => {
  const html = (a.overview || '').replace(/<br\s*\/?>/gi, '\n');
  return new DOMParser().parseFromString(html, 'text/html').body.textContent.trim() || '등록된 소개가 없어요.';
});

const evLabel = (x) => (x.state === 'ok' ? `대기 ${x.available} / ${x.total}` : x.state === 'use' ? `충전중 ${x.charging} / ${x.total}` : '점검중');
const evClass = (x) => (x.state === 'ok' ? 'forest' : x.state === 'use' ? '' : 'plain');

let seq = 0; // 탭을 빨리 바꿀 때 늦게 온 옛 응답이 현재 탭에 끼어들지 않게
async function open(id) {
  const mine = ++seq;
  tab.value = id;
  data.value = null;
  error.value = '';
  if (id === 'info') { loading.value = false; return; }
  loading.value = true;
  try {
    let result = null;
    if (id === 'ev') {
      result = hasPos ? await feedsApi.chargers({ lat: a.latitude, lng: a.longitude, radiusKm: 5 }) : { noPos: true };
    } else if (id === 'hot') {
      result = await attractionsApi.nearby(a.no, { type: 'hotplace', size: 6 });
    } else if (id === 'near') {
      result = await attractionsApi.nearby(a.no, { type: 'attraction', size: 6 });
    } else if (id === 'news') {
      let res = await feedsApi.news({ keyword: a.title, size: 5 });
      let fallback = false;
      if (!res.items.length) { res = await feedsApi.news({ sidoCode: a.areaCode, size: 5 }); fallback = true; }
      result = { items: res.items, fallback };
    }
    if (mine === seq) data.value = result;
  } catch (e) {
    if (mine === seq) error.value = e.message;
  } finally {
    if (mine === seq) loading.value = false;
  }
}
onMounted(() => open(props.initial));
</script>

<template>
  <div class="tabs">
    <button v-for="t in TABS" :key="t.id" type="button" :class="{ on: tab === t.id }" @click="open(t.id)">{{ t.label }}</button>
  </div>
  <div ref="panel" class="panel">
    <p v-if="tab === 'info'" class="overview">{{ overview }}</p>
    <div v-else-if="loading" role="status" aria-live="polite"><div class="skeleton sk-line" style="height:80px"></div><span class="sr-only">불러오는 중이에요…</span></div>
    <EmptyBox v-else-if="error" em="😢" title="불러오지 못했어요" :desc="error" />

    <template v-else-if="tab === 'ev' && data">
      <EmptyBox v-if="data.noPos" em="⚡" title="위치 정보가 없어요" desc="위치 정보가 없는 관광지는 충전소를 찾을 수 없어요." />
      <template v-else>
        <p v-if="data.mock"><span class="tag plain">예시 정보</span> <small v-if="data.notice" class="muted">{{ data.notice }}</small></p>
        <div v-if="data.stations.length" style="display:grid;gap:10px;margin-top:8px">
          <div v-for="x in data.stations.slice(0, 8)" :key="x.statId || x.statNm + x.addr" class="news-item">
            <div><b>{{ x.statNm }}</b><br><small>{{ x.addr }} · {{ x.fast ? '급속' : '완속' }} · {{ x.distanceKm }}km</small></div>
            <span class="tag" :class="evClass(x)">{{ evLabel(x) }}</span>
          </div>
        </div>
        <p v-if="data.stations.length" style="margin-top:12px">
          <RouterLink class="link-arrow" :to="{ path: '/chargers', query: { sidoCode: a.areaCode } }">충전소 지도에서 더 보기 →</RouterLink>
        </p>
        <EmptyBox v-else em="⚡" title="5km 안에 충전소가 없어요" desc="충전소 지도에서 다른 지역을 찾아보세요.">
          <RouterLink class="btn btn-coral" to="/chargers">충전소 지도</RouterLink>
        </EmptyBox>
      </template>
    </template>

    <template v-else-if="tab === 'hot' && data">
      <div v-if="data.length" class="scrap" style="columns:3 200px">
        <RouterLink v-for="h in data" :key="h.hotplaceId" class="sc" :to="`/hotplaces/${h.hotplaceId}`">
          <img v-if="h.imagePath && !brokenImages.has(h.imagePath)" :src="h.imagePath" :alt="h.title"
               loading="lazy" width="320" height="240" style="height:auto" @error="brokenImages.add(h.imagePath)">
          <div v-else class="noimg" style="aspect-ratio: 4 / 3; height:auto">NO IMAGE</div>
          <div class="cap"><div><b>{{ h.title }}</b><br><small>📍 {{ h.distanceKm }}km · ♥ {{ h.likeCount }}</small></div></div>
        </RouterLink>
      </div>
      <EmptyBox v-else em="📷" title="근처에 올라온 핫플이 없어요" desc="3km 안에 회원이 올린 사진이 아직 없어요.">
        <RouterLink class="btn btn-coral" to="/hotplaces/new">📷 내 핫플 붙이기</RouterLink>
      </EmptyBox>
    </template>

    <template v-else-if="tab === 'news' && data">
      <p v-if="data.fallback && data.items.length" class="muted" style="font-size:13px">
        이 관광지 이름이 들어간 기사가 없어 {{ a.sidoName || '' }} 지역 뉴스를 보여 드려요.
      </p>
      <template v-if="data.items.length">
        <div v-for="n in data.items" :key="n.link" class="news-item">
          <div>
            <a :href="n.link" target="_blank" rel="noopener noreferrer"><b>{{ n.title }}</b></a><br>
            <small>{{ [n.source, n.publishedAt ? fmtRelative(n.publishedAt) : ''].filter(Boolean).join(' · ') }}</small>
          </div>
          <a class="link-arrow" :href="n.link" target="_blank" rel="noopener noreferrer">원문 ↗</a>
        </div>
      </template>
      <EmptyBox v-else em="📰" title="관련 기사가 아직 없어요" desc="뉴스는 6시간마다 새로 모아요.">
        <RouterLink class="btn btn-coral" to="/news">여행 뉴스 보기</RouterLink>
      </EmptyBox>
    </template>

    <template v-else-if="tab === 'near' && data">
      <div v-if="data.length" class="pc-grid"><PostcardCard v-for="x in data" :key="x.no" :a="x" addable /></div>
      <EmptyBox v-else title="가까운 관광지가 없어요" desc="반경 5km 안에 등록된 관광지가 없어요." />
    </template>
  </div>
</template>
