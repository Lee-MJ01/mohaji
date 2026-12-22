<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { attractionsApi } from '@/api/attractions';
import { useAuthStore } from '@/stores/auth';
import { useBookmarksStore } from '@/stores/bookmarks';
import { useListQuery } from '@/composables/useListQuery';
import { useLeafletMap } from '@/composables/useLeafletMap';
import { useDebounce } from '@/composables/useDebounce';
import { usePopIn } from '@/composables/usePopIn';
import { pinIcon, typeColor } from '@/utils/mapIcons';
import { buildPlacePopup, fillReviewLine } from '@/utils/placePopup';
import { loadReviewSummary } from '@/utils/reviewSummary';
import { areaText } from '@/utils/format';
import { CONTENT_TYPES } from '@/utils/constants';
import { pickToAttraction } from '@/utils/planContext';
import RegionSelect from '@/components/common/RegionSelect.vue';
import PostcardCard from '@/components/common/PostcardCard.vue';
import SkeletonCards from '@/components/common/SkeletonCards.vue';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import AiAssistPanel from '@/components/ai/AiAssistPanel.vue';
import MascotStroll from '@/components/common/MascotStroll.vue';

const PAGE_SIZE = 12;
const AI_CHIPS = ['아이랑 가기 좋은 곳', '비 오는 날 실내', '바다 보이는 카페', '야경 명소', '조용한 산책길'];
const SORTS = [
  { id: 'popular', label: '인기순' },
  { id: 'name', label: '가나다순' },
  { id: 'distance', label: '거리순' },
];
const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const bookmarks = useBookmarksStore();
// 검색 상태 = 주소 쿼리 (새로고침·뒤로가기·링크 공유 가능)
const { query, apply } = useListQuery({ sidoCode: '', gugunCode: '', contentTypeId: '', keyword: '', sort: 'popular', nearLat: '', nearLng: '', page: 1 });

const root = ref(null);
const mapEl = ref(null);
const assistRef = ref(null);
const res = ref(null);
const error = ref('');
const loading = ref(false);
const activeNo = ref(null);
const mapBounds = ref(null);
const mapOpen = ref(false);
const aiMode = ref(null); // { query, message, ai, items: [{ attraction, reason }] }
const reviews = ref({}); // 장소번호 -> { count, avg } 후기 요약 (목록 카드용)
const pointsNotice = ref(''); // 지도 점 안내: '' | 'wide'(너무 넓게 봄) | 'truncated'(500곳만 보임)
const mapTotal = ref(null);

// 필터 폼은 "검색" 을 눌러야 주소에 반영
const form = ref({ sidoCode: query.value.sidoCode, gugunCode: query.value.gugunCode, keyword: query.value.keyword });

usePopIn(root);
const map = useLeafletMap(mapEl);
const markers = new Map(); // no -> { marker, type }

/** 지도에 보이는 범위의 장소를 작은 점으로 모두 찍는다 (목록 카드와 별개). 이동·확대가 멈추면 350ms 뒤 호출 */
let pointsSeq = 0;
async function loadPoints() {
  const m = map.getMap();
  if (!m) return;
  const my = ++pointsSeq;
  mapTotal.value = null;
  if (aiMode.value) { map.clearPoints(); pointsNotice.value = ''; return; }
  const size = m.getSize?.();
  if (size && (!size.x || !size.y)) return;
  updateMapBounds();
  const b = mapBounds.value;
  if (!b) return;
  try {
    const r = await attractionsApi.mapPoints({
      ...b, contentTypeId: query.value.contentTypeId || undefined, keyword: query.value.keyword || undefined,
    });
    if (my !== pointsSeq) return;
    if (r.tooWide) { pointsNotice.value = 'wide'; map.clearPoints(); return; }
    pointsNotice.value = r.truncated ? 'truncated' : '';
    mapTotal.value = r.total ?? (r.truncated ? null : r.items?.length ?? 0);
    map.setPoints(r.items || [], {
      colorOf: (p) => typeColor(p.contentTypeId),
      skip: (p) => markers.has(p.no), // 목록 카드에 있는 장소는 큰 핀이 이미 있다
      tooltipOf: (p) => nameNode(p.title),
      onClick: (p, c) => openPointPopup(p, c),
    });
  } catch {
    if (my === pointsSeq) pointsNotice.value = ''; // 점은 덤이라 실패해도 조용히 넘어간다
  }
}
const schedulePoints = useDebounce(loadPoints, 350);

function nameNode(text) {
  const el = document.createElement('span');
  el.textContent = text || '';
  return el;
}

function openPointPopup(p, circle) {
  const go = () => router.push(`/attractions/${p.no}`);
  const node = buildPlacePopup(
    { no: p.no, title: p.title, image: p.image, contentTypeId: p.contentTypeId },
    { text: '자세히 보기 →', href: `/attractions/${p.no}`, onClick: go },
  );
  circle.bindPopup(node, { minWidth: 190 }).openPopup();
  fillPopupReview(node, p.no);
}

/** 팝업이 열리면 그 장소의 후기 요약(★평균 · 후기 N개)을 한 줄로 채운다 */
function fillPopupReview(node, no) {
  loadReviewSummary([no]).then((m) => fillReviewLine(node, m[no]));
}

function updateMapBounds() {
  const m = map.getMap();
  if (!m) return;
  const size = m.getSize?.();
  if (size && (!size.x || !size.y)) return;
  const b = m.getBounds?.();
  if (!b) return;
  mapBounds.value = {
    minLat: Math.max(-90, b.getSouth()),
    maxLat: Math.min(90, b.getNorth()),
    minLng: Math.max(-180, b.getWest()),
    maxLng: Math.min(180, b.getEast()),
  };
}

const aiContext = computed(() => {
  const sido = form.value.sidoCode || query.value.sidoCode;
  const gugun = form.value.gugunCode || query.value.gugunCode;
  if (sido) {
    return { sidoCode: Number(sido), gugunCode: gugun ? Number(gugun) : null };
  }
  return mapBounds.value ? { bounds: mapBounds.value } : {};
});

function onAiResults(items, meta = {}) {
  if (!items || !items.length) {
    aiMode.value = null;
    if (res.value?.items) map.whenReady(() => renderMarkers(res.value.items));
    return;
  }
  const mapped = items.map((p) => ({ attraction: pickToAttraction(p), reason: p.reason || '' }));
  aiMode.value = { query: meta.query || '', message: meta.message || '', ai: meta.ai !== false, items: mapped };
  map.clearPoints();
  pointsNotice.value = '';
  mapTotal.value = null;
  loadReviewSummary(mapped.map((x) => x.attraction.no)).then((m) => { reviews.value = { ...reviews.value, ...m }; });
  map.whenReady(() => renderMarkers(mapped.map((x) => x.attraction)));
}

function exitAiMode() {
  aiMode.value = null;
  assistRef.value?.reset();
  if (res.value?.items) map.whenReady(() => renderMarkers(res.value.items));
}

function renderMarkers(items) {
  map.clear();
  markers.clear();
  const pts = [];
  items.forEach((a) => {
    if (!a.latitude || !a.longitude) return;
    const popup = buildPlacePopup(
      { no: a.no, title: a.title, image: a.firstImage1, contentTypeId: a.contentTypeId, sub: areaText(a) },
      { text: '자세히 보기 →', href: `/attractions/${a.no}`, onClick: () => router.push(`/attractions/${a.no}`) },
    );
    const m = map.addMarker([a.latitude, a.longitude], pinIcon(a.contentTypeId), {
      popup,
      handlers: {
        popupopen: () => fillPopupReview(popup, a.no),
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
  schedulePoints(); // 큰 핀이 바뀌었으니 점도 다시 (fitTo 로 지도가 안 움직여도)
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
  const sort = q.sort || 'popular';
  const params = {
    sidoCode: q.sidoCode || undefined, gugunCode: q.gugunCode || undefined,
    contentTypeId: q.contentTypeId || undefined, keyword: q.keyword || undefined,
    sort, page: q.page, size: PAGE_SIZE,
  };
  if (sort === 'distance' && q.nearLat && q.nearLng) {
    params.nearLat = q.nearLat;
    params.nearLng = q.nearLng;
  }
  try {
    res.value = await attractionsApi.list(params);
    loadReviewSummary(res.value.items.map((x) => x.no)).then((m) => { reviews.value = m; });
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
  aiMode.value = null;
  assistRef.value?.reset();
  form.value = { sidoCode: query.value.sidoCode, gugunCode: query.value.gugunCode, keyword: query.value.keyword };
  load();
  if (auth.isLoggedIn) bookmarks.load();
});
onMounted(() => {
  map.whenReady(() => {
    updateMapBounds();
    map.onMoveEnd(() => { updateMapBounds(); schedulePoints(); });
  });
  load();
  if (auth.isLoggedIn) bookmarks.load();
});

const search = () => { exitAiMode(); apply({ ...form.value, keyword: form.value.keyword.trim(), page: 1 }); };
const setType = (id) => { exitAiMode(); apply({ contentTypeId: id, page: 1 }); };
function setSort(sort) {
  exitAiMode();
  if (sort === 'distance') {
    const c = map.getMap()?.getCenter?.();
    const lat = c ? Number(c.lat.toFixed(5)) : 37.5665;
    const lng = c ? Number(c.lng.toFixed(5)) : 126.978;
    apply({ sort, nearLat: lat, nearLng: lng, page: 1 });
    return;
  }
  apply({ sort, nearLat: '', nearLng: '', page: 1 });
}
async function toggleMap() {
  mapOpen.value = !mapOpen.value;
  if (mapOpen.value) {
    await nextTick();
    map.whenReady(() => {
      map.getMap()?.invalidateSize?.();
      const items = aiMode.value ? aiMode.value.items.map((x) => x.attraction) : res.value?.items;
      if (items?.length) renderMarkers(items);
    });
  }
}
const reset = () => { exitAiMode(); apply({ sidoCode: '', gugunCode: '', contentTypeId: '', keyword: '', sort: 'popular', nearLat: '', nearLng: '', page: 1 }); };
const move = (page) => { exitAiMode(); apply({ page }); window.scrollTo({ top: 0 }); };
</script>

<template>
  <main id="list" ref="root" class="wrap">
    <div class="explore">
      <section>
        <div class="page-head">
          <div>
            <h1 class="title"><span class="hand">어디로 가 볼까?</span>관광지 찾기</h1>
            <p>지역·테마·이름으로 찾고 지도에서 위치를 확인하세요.</p>
          </div>
          <MascotStroll page="attractions" :lines="['멍! 어디 갈까?', '바다 냄새 맡고 싶어', '저기 재밌어 보여!']" />
          <RouterLink v-if="auth.isLoggedIn" class="btn btn-sm" to="/bookmarks">🔖 내 찜 폴더</RouterLink>
        </div>

        <AiAssistPanel ref="assistRef" inline hide-results page="attractions"
                       title="원하는 여행 분위기를 말해 보세요" placeholder="무엇을 하고 싶어요?"
                       submit-label="✨ 골라 줘" :chips="AI_CHIPS" :context="aiContext"
                       @results="onAiResults" />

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

        <template v-if="aiMode">
          <div class="ai-mode-banner">
            <div class="ai-mode-copy">
              <strong>✨ "{{ aiMode.query }}"에 맞는 {{ aiMode.items.length }}곳이에요</strong>
              <p v-if="!aiMode.ai" class="ai-assist-fallback">{{ aiMode.message || '지금은 AI 대신 조건에 맞는 곳을 골랐어요.' }}</p>
              <p v-else-if="aiMode.message" class="ai-mode-msg">{{ aiMode.message }}</p>
            </div>
            <button type="button" class="btn btn-ghost btn-sm" @click="exitAiMode">전체 목록으로 돌아가기</button>
          </div>
          <div class="pc-grid">
            <PostcardCard v-for="it in aiMode.items" :key="it.attraction.no" :a="it.attraction" :reason="it.reason"
                          addable :review="reviews[it.attraction.no]" :active="activeNo === it.attraction.no" @hover="highlight" />
          </div>
        </template>

        <template v-else>
          <div class="result-bar">
            <span v-if="loading">불러오는 중…</span>
            <span v-else-if="res" class="result-summary">
              <span>전체 검색 결과 <b>{{ res.total.toLocaleString() }}</b>곳</span>
              <span v-if="(query.sort || 'popular') === 'distance'" class="result-hint muted">지도 중심에서 가까운 순이에요</span>
              <span v-else class="result-hint muted">너무 많나요? 위에서 하고 싶은 걸 말해 보세요</span>
            </span>
            <span v-else></span>
            <div class="result-actions">
              <select id="attraction-sort" name="attraction-sort" class="select sort-select" aria-label="정렬 기준"
                      :value="query.sort || 'popular'" @change="setSort($event.target.value)">
                <option v-for="s in SORTS" :key="s.id" :value="s.id">{{ s.label }}</option>
              </select>
              <button class="btn btn-sm mobile-map-toggle" type="button" :aria-expanded="mapOpen" @click="toggleMap">
                {{ mapOpen ? '🗺 지도 접기' : '🗺 지도 보기' }}
              </button>
              <button class="btn btn-ghost btn-sm" type="button" @click="reset">↺ 조건 초기화</button>
            </div>
          </div>
          <div class="pc-grid">
            <SkeletonCards v-if="loading && !res" :count="6" />
            <EmptyBox v-else-if="error" em="😢" title="목록을 불러오지 못했어요" :desc="error" />
            <EmptyBox v-else-if="res && !res.items.length" title="조건에 맞는 장소가 없어요" desc="지역이나 테마를 바꿔 보세요." />
            <template v-else-if="res">
              <PostcardCard v-for="a in res.items" :key="a.no" :a="a" addable :review="reviews[a.no]" :active="activeNo === a.no" @hover="highlight" />
            </template>
          </div>
          <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
        </template>
      </section>

      <aside class="explore-map" :class="{ 'mobile-collapsed': !mapOpen }">
        <div class="map-frame">
          <div ref="mapEl" class="map"></div>
          <p v-if="pointsNotice || mapTotal !== null" class="map-notice" role="status">
            <template v-if="pointsNotice === 'wide'">지도를 조금 더 확대하면 장소가 보여요</template>
            <template v-else>
              <template v-if="mapTotal !== null">현재 지도 범위 {{ mapTotal.toLocaleString() }}곳</template>
              <template v-if="pointsNotice === 'truncated'">{{ mapTotal !== null ? ' · ' : '' }}지도 점은 인기 500곳까지 표시</template>
            </template>
          </p>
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

<style scoped>
.map-notice { position: absolute; z-index: 500; top: 12px; left: 50%; transform: translateX(-50%); margin: 0; max-width: calc(100% - 90px); padding: 6px 12px; border-radius: 999px; background: var(--white); border: var(--bd); box-shadow: var(--sh-sm); font-size: 12.5px; font-weight: 700; text-align: center; }
.result-actions { display: inline-flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.sort-select { width: auto; height: 34px; padding: 0 10px; }
</style>
