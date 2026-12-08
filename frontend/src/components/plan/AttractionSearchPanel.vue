<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import { attractionsApi } from '@/api/attractions';
import { placesApi } from '@/api/places';
import { useAuthStore } from '@/stores/auth';
import { regionsApi } from '@/api/regions';
import { areaText } from '@/utils/format';
import { CONTENT_TYPES, typeName } from '@/utils/constants';

// 에디터 지도 위 검색 패널 : 결과를 부모에 알려 지도 핀을 그리게 하고, ＋ 로 일정에 담는다
// 관광지 결과 아래 "카카오에서 찾기" : 관광지 DB 에 없는 숙소·식당을 카카오 장소 검색으로 찾아 직접 고른 위치로 담는다 (로그인만)
const props = defineProps({
  /** 활성 지역 블록의 시도코드 : 바뀌면 지역 필터를 그 시도로 맞춘다 (사용자가 바꿀 수 있음) */
  preferSido: { type: Number, default: null },
  regionName: { type: String, default: '' },
  /** 가까운 순 기준 { lat, lng } (활성 블록 장소들의 가운데) — 있으면 기본 정렬이 "가까운 순" */
  near: { type: Object, default: null },
});
const emit = defineEmits(['results', 'add', 'focus', 'places', 'add-place', 'focus-place']);
const auth = useAuthStore();

const sidos = ref([]);
const form = ref({ sidoCode: '', contentTypeId: '', keyword: '' });
const results = ref(null); // null = 아직 검색 전
const loading = ref(false);
const error = ref('');
/** 한 번에 20곳씩, "더 보기" 로 이어서 (서버는 페이지로 준다) */
const PAGE = 20;
const page = ref(1);
const total = ref(0);
const loadingMore = ref(false);
/** 정렬 : near = 블록에서 가까운 순, basic = 사진 있는 곳 먼저 */
const sort = ref('near');
const canNear = computed(() => !!(props.near && props.near.lat != null && props.near.lng != null));
const hasMore = computed(() => results.value && results.value.length < total.value);

watch(() => props.preferSido, (v) => { if (v) form.value.sidoCode = String(v); }, { immediate: true });
onMounted(() => { regionsApi.sidos().then((s) => { sidos.value = s; }).catch(() => {}); });

/** 마지막 검색 조건 (더 보기는 같은 조건으로 다음 페이지) */
let last = null;
const params = (p) => ({
  ...last, page: p, size: PAGE,
});
async function search() {
  clearKakao();
  loading.value = true;
  error.value = '';
  const near = sort.value === 'near' && canNear.value ? props.near : null;
  last = {
    sidoCode: form.value.sidoCode || undefined, contentTypeId: form.value.contentTypeId || undefined,
    keyword: form.value.keyword.trim() || undefined,
    nearLat: near ? near.lat : undefined, nearLng: near ? near.lng : undefined,
  };
  try {
    const res = await attractionsApi.list(params(1));
    page.value = 1;
    total.value = res.total ?? res.items.length;
    results.value = res.items;
    emit('results', res.items);
  } catch (e) {
    error.value = e.message;
  } finally {
    loading.value = false;
  }
}
async function more() {
  if (!last || loadingMore.value) return;
  loadingMore.value = true;
  try {
    const res = await attractionsApi.list(params(page.value + 1));
    page.value += 1;
    total.value = res.total ?? total.value;
    const seen = new Set(results.value.map((a) => a.no));
    results.value = [...results.value, ...res.items.filter((a) => !seen.has(a.no))];
    emit('results', results.value);
  } catch (e) {
    error.value = e.message;
  } finally {
    loadingMore.value = false;
  }
}
// ---------------- 카카오 장소 검색 (직접 고른 위치) ----------------
/** null = 안 찾음, { loading } · { error } · { places, notice, q } */
const kakao = ref(null);
const keyword = computed(() => form.value.keyword.trim());
async function searchKakao() {
  const q = keyword.value;
  if (!q || !auth.isLoggedIn) return;
  kakao.value = { loading: true, q };
  try {
    const near = canNear.value ? props.near : null;
    const res = await placesApi.search({ q, lat: near?.lat, lng: near?.lng });
    kakao.value = { ...res, q };
    emit('places', res.places || []);
  } catch (e) {
    kakao.value = { error: e.message, q };
  }
}
function clearKakao() {
  if (!kakao.value) return;
  kakao.value = null;
  emit('places', []);
}
const KIND_EM = { HOTEL: '🏨', PLACE: '📍' };
const other = (k) => (k === 'HOTEL' ? 'PLACE' : 'HOTEL');
const dist = (m) => (m == null ? '' : m >= 1000 ? `${(m / 1000).toFixed(m >= 10000 ? 0 : 1)}km` : `${m}m`);
const kakaoLine = (p) => [p.category, p.addr, dist(p.distance)].filter(Boolean).join(' · ');

// 정렬을 바꾸면 이미 검색한 조건으로 다시
watch(sort, () => { if (results.value !== null) search(); });
</script>

<template>
  <div class="search-panel">
    <form @submit.prevent="search">
      <select name="search-region" v-model="form.sidoCode" class="select" aria-label="시도">
        <option value="">전체 지역</option>
        <option v-for="s in sidos" :key="s.sidoCode" :value="String(s.sidoCode)">{{ s.sidoName }}</option>
      </select>
      <select name="search-type" v-model="form.contentTypeId" class="select" aria-label="유형">
        <option value="">전체 유형</option>
        <option v-for="t in CONTENT_TYPES" :key="t.id" :value="String(t.id)">{{ t.name }}</option>
      </select>
      <input name="search-keyword" v-model="form.keyword" class="input" placeholder="장소 이름으로 검색" maxlength="50" aria-label="장소 이름">
      <select name="search-sort" v-if="canNear" v-model="sort" class="select" aria-label="정렬">
        <option value="near">📍 {{ regionName ? `'${regionName}' 블록에서 ` : '' }}가까운 순</option>
        <option value="basic">사진 있는 곳 먼저</option>
      </select>
      <button class="btn btn-sm btn-yellow" type="submit">검색</button>
    </form>
    <div class="results">
      <p v-if="loading" class="muted" style="padding:10px;font-size:13px">찾는 중…</p>
      <p v-else-if="error" class="muted" style="padding:10px;font-size:13px">{{ error }}</p>
      <p v-else-if="results === null" class="muted" style="padding:10px;font-size:13px">{{ regionName ? `'${regionName}' 블록에 담겨요. ` : '' }}지역이나 이름으로 장소를 찾아 ＋ 를 눌러 담아 보세요.</p>
      <p v-else-if="!results.length" class="muted" style="padding:10px;font-size:13px">검색 결과가 없어요.</p>
      <template v-else>
        <p class="result-count muted">{{ total.toLocaleString() }}곳 중 {{ results.length }}곳{{ sort === 'near' && canNear ? ' · 가까운 순' : '' }}</p>
        <div v-for="a in results" :key="a.no" class="result-item" @click="emit('focus', a)">
          <img v-if="a.firstImage1" :src="a.firstImage1" alt="" loading="lazy" width="44" height="44"
               @error="$event.target.style.visibility = 'hidden'">
          <div v-else class="noimg">·</div>
          <div><b>{{ a.title }}</b><small>{{ typeName(a.contentTypeId) }} · {{ areaText(a) }}</small></div>
          <button class="btn btn-sm btn-yellow" type="button" aria-label="담기" @click.stop="emit('add', a)">＋</button>
        </div>
        <button v-if="hasMore" class="btn btn-sm result-more" type="button" :disabled="loadingMore" @click="more">
          {{ loadingMore ? '불러오는 중…' : `더 보기 (${results.length} / ${total.toLocaleString()})` }}
        </button>
      </template>

      <!-- 관광지 DB 에 없는 곳 : 카카오 장소 검색 → 직접 고른 위치로 담기 -->
      <div v-if="results !== null && !loading" class="kakao-find">
        <template v-if="!kakao || kakao.q !== keyword">
          <button v-if="auth.isLoggedIn && keyword" class="btn btn-sm kakao-btn" type="button" @click="searchKakao">
            🔎 찾는 곳이 없나요? <b>카카오에서 '{{ keyword }}' 찾기</b>
          </button>
          <p v-else-if="auth.isLoggedIn" class="muted">숙소·식당이 없으면 이름을 쓰고 카카오에서 찾거나, 지도에서 📍 찍어 담을 수 있어요.</p>
          <p v-else class="muted">로그인하면 관광지에 없는 숙소·식당을 카카오에서 찾거나 지도에서 찍어 담을 수 있어요.</p>
        </template>
        <template v-else>
          <p class="kakao-head"><b>카카오 장소</b> '{{ kakao.q }}' <button class="linkish" type="button" @click="clearKakao">닫기</button></p>
          <p v-if="kakao.loading" class="muted">찾는 중…</p>
          <p v-else-if="kakao.error" class="muted">{{ kakao.error }}</p>
          <p v-else-if="!kakao.places?.length" class="muted">{{ kakao.notice || '검색 결과가 없어요.' }}</p>
          <div v-for="(p, i) in kakao.places || []" v-else :key="p.kakaoId || i" class="result-item kakao" @click="emit('focus-place', p)">
            <div class="noimg kind" :title="p.kind === 'HOTEL' ? '숙소' : '장소'">{{ KIND_EM[p.kind] }}</div>
            <div><b>{{ p.name }}</b><small>{{ kakaoLine(p) }}</small></div>
            <span class="kakao-acts">
              <button class="btn btn-sm btn-yellow" type="button" :aria-label="`${p.kind === 'HOTEL' ? '숙소로' : ''} 담기`" :title="p.kind === 'HOTEL' ? '숙소로 담기' : '담기'"
                      @click.stop="emit('add-place', p, p.kind)">＋</button>
              <button class="btn btn-sm" type="button" :title="other(p.kind) === 'HOTEL' ? '숙소로 담기 (다음 날 여기서 출발)' : '숙소가 아닌 장소로 담기'"
                      :aria-label="other(p.kind) === 'HOTEL' ? '숙소로 담기' : '장소로 담기'" @click.stop="emit('add-place', p, other(p.kind))">{{ KIND_EM[other(p.kind)] }}</button>
            </span>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>
