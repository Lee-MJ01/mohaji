<script setup>
import { nextTick, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { attractionsApi } from '@/api/attractions';
import { useListQuery } from '@/composables/useListQuery';
import { useLeafletMap, textNode } from '@/composables/useLeafletMap';
import { usePopIn } from '@/composables/usePopIn';
import { pinIcon } from '@/utils/mapIcons';
import { areaText } from '@/utils/format';
import { CONTENT_TYPES } from '@/utils/constants';
import RegionSelect from '@/components/common/RegionSelect.vue';
import PostcardCard from '@/components/common/PostcardCard.vue';
import SkeletonCards from '@/components/common/SkeletonCards.vue';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';

const PAGE_SIZE = 12;
const route = useRoute();
const router = useRouter();
// 검색 상태 = 주소 쿼리 (새로고침·뒤로가기·링크 공유 가능)
const { query, apply } = useListQuery({ sidoCode: '', gugunCode: '', contentTypeId: '', keyword: '', page: 1 });

const root = ref(null);
const mapEl = ref(null);
const res = ref(null);
const error = ref('');
const loading = ref(false);
const activeNo = ref(null);

// 필터 폼은 "검색" 을 눌러야 주소에 반영
const form = ref({ sidoCode: query.value.sidoCode, gugunCode: query.value.gugunCode, keyword: query.value.keyword });

usePopIn(root);
const map = useLeafletMap(mapEl);
const markers = new Map(); // no -> { marker, type }

function renderMarkers(items) {
  map.clear();
  markers.clear();
  const pts = [];
  items.forEach((a) => {
    if (!a.latitude || !a.longitude) return;
    const popup = textNode([a.title, areaText(a)], { text: '자세히 보기 →', href: `/attractions/${a.no}`, onClick: () => router.push(`/attractions/${a.no}`) });
    const m = map.addMarker([a.latitude, a.longitude], pinIcon(a.contentTypeId), {
      popup,
      handlers: {
        mouseover: () => highlight(a.no, true),
        mouseout: () => highlight(a.no, false),
        click: () => {
          activeNo.value = a.no;
          root.value?.querySelector(`.pc[data-no="${a.no}"]`)?.scrollIntoView({ block: 'center' });
        },
      },
    });
    markers.set(a.no, { marker: m, type: a.contentTypeId });
    pts.push([a.latitude, a.longitude]);
  });
  map.fitTo(pts);
}

/** 카드 ↔ 마커 하이라이트 */
function highlight(no, on) {
  activeNo.value = on ? no : null;
  const m = markers.get(Number(no));
  if (m) { m.marker.setIcon(pinIcon(m.type, on)); m.marker.setZIndexOffset(on ? 1000 : 0); }
}

async function load() {
  loading.value = true;
  error.value = '';
  const q = query.value;
  try {
    res.value = await attractionsApi.list({
      sidoCode: q.sidoCode || undefined, gugunCode: q.gugunCode || undefined,
      contentTypeId: q.contentTypeId || undefined, keyword: q.keyword || undefined, page: q.page, size: PAGE_SIZE,
    });
    await nextTick();
    map.whenReady(() => renderMarkers(res.value.items));
  } catch (e) {
    error.value = e.message;
    res.value = null;
    map.clear();
  } finally {
    loading.value = false;
  }
}

watch(query, () => {
  if (route.name !== 'attractions') return;
  form.value = { sidoCode: query.value.sidoCode, gugunCode: query.value.gugunCode, keyword: query.value.keyword };
  load();
});
onMounted(load);

const search = () => apply({ ...form.value, keyword: form.value.keyword.trim(), page: 1 });
const setType = (id) => apply({ contentTypeId: id, page: 1 });
const reset = () => apply({ sidoCode: '', gugunCode: '', contentTypeId: '', keyword: '', page: 1 });
const move = (page) => { apply({ page }); window.scrollTo({ top: 0 }); };
</script>

<template>
  <main id="list" ref="root" class="wrap">
    <div class="explore">
      <section>
        <div class="page-head"><div>
          <h1 class="title"><span class="hand">어디로 가 볼까?</span>관광지 찾기</h1>
          <p>지역·테마·이름으로 찾고 지도에서 위치를 확인하세요.</p>
        </div></div>

        <form class="searchbar" @submit.prevent="search">
          <RegionSelect v-model:sido="form.sidoCode" v-model:gugun="form.gugunCode" sido-placeholder="전체 지역" gugun-placeholder="전체 구·군" />
          <input name="attraction-keyword" v-model="form.keyword" placeholder="장소 이름" maxlength="50" aria-label="장소 이름">
          <button class="btn btn-coral" type="submit">검색</button>
        </form>
        <div class="stickers" style="margin-top:18px">
          <button type="button" class="sticker" :class="{ on: !query.contentTypeId }" @click="setType('')">전체</button>
          <button v-for="t in CONTENT_TYPES" :key="t.id" type="button" class="sticker" :data-type="t.id"
                  :class="{ on: String(query.contentTypeId) === String(t.id) }" @click="setType(String(t.id))">
            <span class="dot"></span>{{ t.name }}
          </button>
        </div>

        <div class="result-bar">
          <span v-if="loading">불러오는 중…</span>
          <span v-else-if="res"><b>{{ res.total.toLocaleString() }}</b> 곳을 찾았어요</span>
          <span v-else></span>
          <button class="btn btn-ghost btn-sm" type="button" @click="reset">↺ 조건 초기화</button>
        </div>
        <div class="pc-grid">
          <SkeletonCards v-if="loading && !res" :count="6" />
          <EmptyBox v-else-if="error" em="😢" title="목록을 불러오지 못했어요" :desc="error" />
          <EmptyBox v-else-if="res && !res.items.length" title="조건에 맞는 장소가 없어요" desc="지역이나 테마를 바꿔 보세요." />
          <template v-else-if="res">
            <PostcardCard v-for="a in res.items" :key="a.no" :a="a" addable :active="activeNo === a.no" @hover="highlight" />
          </template>
        </div>
        <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
      </section>

      <aside class="explore-map">
        <div class="map-frame">
          <div ref="mapEl" class="map"></div>
          <div class="map-legend">
            <span><i class="type-dot" data-type="12"></i> 관광지</span>
            <span><i class="type-dot" data-type="39"></i> 음식점</span>
            <span><i class="type-dot" data-type="32"></i> 숙박</span>
            <span><i class="type-dot" data-type="15"></i> 축제</span>
          </div>
        </div>
      </aside>
    </div>
  </main>
</template>
