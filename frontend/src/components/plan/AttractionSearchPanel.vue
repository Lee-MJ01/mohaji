<script setup>
import { computed, onBeforeUnmount, onMounted, ref, useId, watch } from 'vue';
import { attractionsApi } from '@/api/attractions';
import { placesApi } from '@/api/places';
import { regionsApi } from '@/api/regions';
import { useDebounce } from '@/composables/useDebounce';
import { useAuthStore } from '@/stores/auth';
import { areaText } from '@/utils/format';
import { CONTENT_TYPES, typeName } from '@/utils/constants';

const props = defineProps({
  /** 지도가 멈춘 뒤의 범위, 중심, 지역 이동 번호 */
  viewport: { type: Object, default: null },
  moving: Boolean,
  /** 지도 범위 밖으로 검색할 때 가까운 순 기준 (활성 블록의 가운데) */
  near: { type: Object, default: null },
});
const open = defineModel({ type: Boolean, default: false });
const emit = defineEmits(['results', 'add', 'focus', 'places', 'add-place', 'focus-place']);
const auth = useAuthStore();

const resultsId = useId();
const filtersId = useId();
const sidos = ref([]);
const scope = ref('view');
const contentType = ref('');
const query = ref('');
const keyword = computed(() => query.value.trim());
const sort = ref('near');
const filtersOpen = ref(false);
const hasFilters = computed(() => scope.value !== 'view' || !!contentType.value || sort.value !== 'near');
const viewScope = computed(() => scope.value === 'view');
const center = computed(() => viewScope.value ? props.viewport?.center : props.near);
const nearby = computed(() => sort.value === 'near' ? center.value : null);
const searchedRevision = ref(0);
const needsRefresh = computed(() => viewScope.value && !props.moving
  && (props.viewport?.revision ?? 0) !== searchedRevision.value);

const PAGE = 20;
const results = ref(null);
const loading = ref(false);
const error = ref('');
const page = ref(1);
const total = ref(0);
const loadingMore = ref(false);
const usedNear = ref(false);
const broadView = ref(false);
const hasMore = computed(() => results.value && page.value * PAGE < total.value);
const available = ref(null);
const kakao = ref(null);
let statusReady;
let last = null; // 더 보기는 검색 당시 조건으로 이어서 요청한다
let lastReqKey = '';
let inFlightKey = '';
let version = 0; // 입력·범위가 바뀐 뒤 도착한 예전 결과를 버린다
let pendingSearch = false;

const NOISE_CATEGORY_RE = /(태권도|합기도|검도|복싱|주짓수|아파트|빌라|오피스텔|부동산|공인중개|어린이집|유치원|초등|중학|고등|학원|하천|내과|치과|약국|의원|세탁|철물)/;
const LODGING_HINT_RE = /(숙박|호텔|모텔|펜션|리조트|게스트하우스|민박|스테이|캠핑|글램핑|콘도|호스텔)/;
function isLodgingCandidate(p) {
  if (p?.kind === 'HOTEL') return true;
  return LODGING_HINT_RE.test(`${p?.category || ''} ${p?.name || ''}`);
}
function rankKakaoPlaces(list, q) {
  const norm = (s) => String(s || '').replace(/\s+/g, '').toLowerCase();
  const nq = norm(q);
  // 여행과 무관한 생활시설(태권도장·아파트·하천 등)은 사용자가 직접 검색하지 않았으면 제외한다
  const filtered = (list || []).filter((p) => {
    const cat = `${p.category || ''}`;
    if (!NOISE_CATEGORY_RE.test(cat)) return true;
    const match = cat.match(NOISE_CATEGORY_RE);
    return match && nq.includes(match[1]);
  });
  const base = filtered.length ? filtered : (list || []);
  if (!nq) return base;
  const rankOf = (p) => {
    const name = norm(p.name);
    if (name === nq) return 0;
    if (name.startsWith(nq)) return 1;
    if (name.includes(nq)) return 2;
    return 3;
  };
  return [...base].sort((a, b) => rankOf(a) - rankOf(b));
}

onMounted(() => {
  regionsApi.sidos().then((list) => { sidos.value = list; }).catch(() => {});
  statusReady = placesApi.status().then(({ available: live }) => live).catch(() => false).then((live) => {
    available.value = live;
    return live;
  });
});
onBeforeUnmount(() => { version += 1; });

async function search() {
  searchLater.cancel();
  open.value = true;
  pendingSearch = viewScope.value && (!props.viewport || props.moving);
  if (pendingSearch) return;

  const bounds = viewScope.value ? props.viewport.bounds : null;
  const sido = sidos.value.find((s) => String(s.sidoCode) === scope.value);
  const near = nearby.value;
  const q = keyword.value;
  const nextLast = {
    ...bounds,
    sidoCode: sido ? scope.value : undefined,
    contentTypeId: contentType.value || undefined,
    keyword: q || undefined,
    nearLat: near?.lat, nearLng: near?.lng,
  };
  const reqKey = JSON.stringify({ ...nextLast, kakao: Boolean(q && auth.isLoggedIn && available.value !== false) });
  // 입력 디바운스 직후 엔터·검색 버튼 재클릭 등 동일 조건 중복 호출 방지
  if (loading.value && inFlightKey === reqKey) return;
  if (!loading.value && results.value && lastReqKey === reqKey && !needsRefresh.value) return;

  const request = ++version;
  last = nextLast;
  inFlightKey = reqKey;
  if (viewScope.value) searchedRevision.value = props.viewport.revision;
  usedNear.value = !!near;
  broadView.value = !!bounds && (bounds.maxLat - bounds.minLat > 6 || bounds.maxLng - bounds.minLng > 6);
  loading.value = true;
  loadingMore.value = false;
  error.value = '';
  results.value = null;
  total.value = 0;
  kakao.value = null;
  emit('results', []);
  emit('places', []);
  if (q && auth.isLoggedIn && available.value !== false) searchKakao(q, sido, near, bounds, request);

  try {
    const res = await attractionsApi.list({ ...last, page: 1, size: PAGE });
    if (request !== version) return;
    page.value = 1;
    total.value = res.total ?? res.items.length;
    results.value = res.items;
    lastReqKey = reqKey;
    emit('results', res.items, { fit: !viewScope.value && open.value });
  } catch (e) {
    if (request === version) error.value = e.message;
  } finally {
    if (request === version) {
      loading.value = false;
      inFlightKey = '';
    }
  }
}

async function more() {
  if (!last || !hasMore.value || loadingMore.value) return;
  const request = version;
  loadingMore.value = true;
  error.value = '';
  try {
    const res = await attractionsApi.list({ ...last, page: page.value + 1, size: PAGE });
    if (request !== version) return;
    page.value += 1;
    total.value = res.total ?? total.value;
    const seen = new Set(results.value.map((a) => a.no));
    results.value = [...results.value, ...res.items.filter((a) => !seen.has(a.no))];
    emit('results', results.value);
  } catch (e) {
    if (request === version) error.value = e.message;
  } finally {
    if (request === version) loadingMore.value = false;
  }
}

async function searchKakao(q, sido, near, bounds, request) {
  if (!(available.value ?? await statusReady) || request !== version || !auth.isLoggedIn) return;
  kakao.value = { loading: true };
  // 지도 중심이 국내 검색 범위 밖이면 사각형만 보낸다
  const local = near && near.lat >= 32 && near.lat <= 39.5 && near.lng >= 124 && near.lng <= 132 ? near : null;
  const rect = bounds && bounds.minLng < bounds.maxLng && bounds.minLat < bounds.maxLat
    ? [bounds.minLng, bounds.minLat, bounds.maxLng, bounds.maxLat].join(',') : undefined;
  try {
    const res = await placesApi.search({
      q: sido ? `${sido.sidoName} ${q}`.slice(0, 50) : q, lat: local?.lat, lng: local?.lng, rect,
    });
    if (request !== version || !auth.isLoggedIn) return;
    if (!res.live) {
      available.value = false;
      kakao.value = null;
      return;
    }
    const filtered = sido ? res.places.filter((p) => p.sidoCode === sido.sidoCode) : res.places;
    const places = rankKakaoPlaces(filtered, q);
    kakao.value = { places };
    emit('places', places);
  } catch {
    if (request === version && auth.isLoggedIn) kakao.value = { error: true };
  }
}

const searchLater = useDebounce(search, 300);
function showResults() {
  if (open.value) return;
  open.value = true;
  if (!last || !results.value || last.keyword !== (keyword.value || undefined) || needsRefresh.value) search();
}
function typeKeyword() {
  open.value = true;
  version += 1;
  searchLater();
}
function closeResults() {
  open.value = false;
  filtersOpen.value = false;
  // 검색을 닫으면 지도 위 임시 검색 핀도 함께 정리한다
  emit('results', []);
  emit('places', []);
}
watch(open, (value) => {
  if (!value) {
    searchLater.cancel();
    pendingSearch = false;
    filtersOpen.value = false;
  }
});
watch(() => props.moving, (value) => {
  if (!value || !viewScope.value) return;
  filtersOpen.value = false;
  version += 1;
  loading.value = false;
  loadingMore.value = false;
  if (kakao.value?.loading) kakao.value = null;
});
watch([() => props.viewport, () => props.moving], ([viewport, moving]) => {
  if (pendingSearch && open.value && viewport && !moving) search();
});
watch(() => auth.isLoggedIn, (loggedIn) => {
  if (!loggedIn) {
    kakao.value = null;
    emit('places', []);
  } else if (open.value && keyword.value) search();
});

const KIND_EM = { HOTEL: '🏨', PLACE: '📍' };
const other = (k) => (k === 'HOTEL' ? 'PLACE' : 'HOTEL');
const dist = (m) => (m == null ? '' : m >= 1000 ? `${(m / 1000).toFixed(m >= 10000 ? 0 : 1)}km` : `${m}m`);
const kakaoLine = (p) => [p.category, p.addr, dist(p.distance)].filter(Boolean).join(' · ');
</script>

<template>
  <div class="search-panel" @keydown.escape.stop="closeResults">
    <form class="search-pill" role="search" @submit.prevent="search">
      <button class="search-icon" type="submit" aria-label="장소 검색">🔍</button>
      <input name="search-keyword" v-model="query" placeholder="가고 싶은 곳 검색" maxlength="50" aria-label="장소 이름"
             :aria-controls="resultsId" @focus="showResults" @click="showResults" @input="typeKeyword">
      <button class="search-filter-button" type="button" :aria-expanded="filtersOpen" :aria-controls="filtersId"
              :aria-label="hasFilters ? '필터 적용됨' : '필터'" @click="filtersOpen = !filtersOpen">
        필터 ⚙ <i v-if="hasFilters" class="filter-dot" aria-hidden="true"></i>
      </button>
      <button v-if="open" class="search-close" type="button" aria-label="검색 결과 닫기" @click="closeResults">×</button>
    </form>

    <div v-show="filtersOpen" :id="filtersId" class="search-filters">
      <label>범위
        <select name="search-region" v-model="scope" class="select" @change="search">
          <option value="view">📍 지금 지도에 보이는 곳</option>
          <option v-for="s in sidos" :key="s.sidoCode" :value="String(s.sidoCode)">{{ s.sidoName }}</option>
          <option value="all">전국</option>
        </select>
      </label>
      <label>유형
        <select name="search-type" v-model="contentType" class="select" @change="search">
          <option value="">전체 유형</option>
          <option v-for="t in CONTENT_TYPES" :key="t.id" :value="String(t.id)">{{ t.name }}</option>
        </select>
      </label>
      <label>정렬
        <select name="search-sort" v-model="sort" class="select" @change="search">
          <option value="near">가까운 순</option>
          <option value="basic">사진 있는 곳 먼저</option>
        </select>
      </label>
      <button class="btn btn-sm" type="button" @click="filtersOpen = false">필터 닫기</button>
    </div>

    <!-- 검색창 아래 추가 줄 (여행방 계획안의 "방 찜" 등) -->
    <slot name="top" />
    <button v-if="!open && needsRefresh" class="btn btn-sm search-again" type="button" @click="search">이 지역에서 다시 찾기</button>
    <div v-show="open" :id="resultsId" class="search-results">
      <div class="search-results-head">
        <button class="search-scope" type="button" :aria-expanded="filtersOpen" :aria-controls="filtersId" @click="filtersOpen = !filtersOpen">
          범위 · {{ viewScope ? '📍 지금 지도에 보이는 곳' : sidos.find((s) => String(s.sidoCode) === scope)?.sidoName || '전국' }} ▾
        </button>
        <button class="search-close search-sheet-close" type="button" aria-label="아래 검색 결과 닫기" @click="closeResults">×</button>
      </div>
      <div class="results">
        <p v-if="broadView" class="muted search-message">지도를 넓게 보고 있어 관광지는 전국에서 찾아요.</p>
        <p v-if="loading || (viewScope && moving)" class="muted search-message" role="status">찾는 중…</p>
        <p v-if="error" class="muted search-message" role="status">{{ error }}</p>
        <section v-if="results" aria-label="관광지">
          <p class="result-count"><b>관광지 {{ total.toLocaleString() }}</b><span v-if="usedNear" class="muted"> · 가까운 순</span></p>
          <p v-if="!results.length" class="muted search-message">검색 결과가 없어요.</p>
          <div v-for="a in results" :key="a.no" class="result-item">
            <button class="result-focus" type="button" @click="emit('focus', a)">
              <img v-if="a.firstImage1" :src="a.firstImage1" alt="" loading="lazy" width="44" height="44"
                   @error="$event.target.style.visibility = 'hidden'">
              <span v-else class="noimg">·</span>
              <span><b>{{ a.title }}</b><small>{{ typeName(a.contentTypeId) }} · {{ areaText(a) }}</small></span>
            </button>
            <button class="btn btn-sm btn-yellow" type="button" :aria-label="`${a.title} 담기`" @click="emit('add', a)">＋</button>
          </div>
          <button v-if="hasMore" class="btn btn-sm result-more" type="button" :disabled="loadingMore" @click="more">
            {{ loadingMore ? '불러오는 중…' : `더 보기 (${results.length} / ${total.toLocaleString()})` }}
          </button>
        </section>

        <section v-if="available && (!auth.isLoggedIn || kakao)" class="kakao-find" aria-label="카카오 장소">
          <p v-if="!auth.isLoggedIn" class="muted">로그인하면 숙소·식당도 같이 찾아 드려요.</p>
          <template v-else>
            <p class="result-count"><b>숙소·식당 등 (카카오){{ kakao.places ? ` ${kakao.places.length}` : '' }}</b></p>
            <p v-if="kakao.loading" class="muted" role="status">찾는 중…</p>
            <p v-else-if="kakao.error" class="muted" role="status">장소 정보를 잠시 불러올 수 없어요.</p>
            <p v-else-if="!kakao.places.length" class="muted">검색 결과가 없어요.</p>
            <div v-for="(p, i) in kakao.places || []" :key="p.kakaoId || i" class="result-item">
              <button class="result-focus" type="button" @click="emit('focus-place', p)">
                <span class="noimg kind" :title="p.kind === 'HOTEL' ? '숙소' : '장소'">{{ KIND_EM[p.kind] }}</span>
                <span><b>{{ p.name }}</b><small>{{ kakaoLine(p) }}</small></span>
              </button>
              <span class="kakao-acts">
                <button class="btn btn-sm btn-yellow" type="button" :aria-label="`${p.name} ${p.kind === 'HOTEL' ? '숙소로 담기' : '담기'}`"
                        @click="emit('add-place', p, p.kind)">＋</button>
                <button v-if="isLodgingCandidate(p)" class="btn btn-sm" type="button" :aria-label="other(p.kind) === 'HOTEL' ? '숙소로 담기' : '장소로 담기'"
                        @click="emit('add-place', p, other(p.kind))">{{ KIND_EM[other(p.kind)] }}</button>
              </span>
            </div>
          </template>
        </section>
      </div>
    </div>
  </div>
</template>
