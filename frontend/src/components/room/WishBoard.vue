<script setup>
/* 찜: 장소를 검색해서 방에 담고, 👍로 의견을 모은다. 찜은 방 멤버 누구나 뺄 수 있다 */
import { computed, inject, nextTick, onMounted, ref } from 'vue';
import { roomsApi } from '@/api/rooms';
import { attractionsApi } from '@/api/attractions';
import { placesApi } from '@/api/places';
import { regionsApi } from '@/api/regions';
import PagerNav from '@/components/common/PagerNav.vue';
import { CONTENT_TYPES } from '@/utils/constants';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { useConfirmStore } from '@/stores/confirm';

const room = useRoomStore();
const toast = useToastStore();
const confirm = useConfirmStore();
const { flashes } = inject('roomFlash', { flashes: {} });

const roomId = computed(() => room.snapshot.room.roomId);
const wishes = computed(() => room.snapshot.wishes);
const wished = computed(() => new Set(wishes.value.map((w) => w.attractionNo).filter((n) => n != null)));
const wishedContent = computed(() => new Set(wishes.value.map((w) => w.contentId).filter((id) => id != null)));
const wishedKakao = computed(() => new Set(wishes.value.map((w) => w.kakaoPlaceId).filter(Boolean)));
const normalizeName = (name) => (name || '').normalize('NFC').replace(/\s+/g, '').toLowerCase();
const sameNameWishes = (name) => {
  const normalized = normalizeName(name);
  return normalized ? wishes.value.filter((wish) => normalizeName(wish.title) === normalized) : [];
};
const savedAttraction = (a) => wished.value.has(a.no) || wishedContent.value.has(a.contentId);

// ---------- 장소 검색 (지역·유형 필터 + 카카오 장소 검색) ----------
const PAGE_SIZE = 10;

const sidos = ref([]);
const sidoCode = ref('');
const contentTypeId = ref('');
const keyword = ref('');
const lastQuery = ref(null);
const results = ref([]);
const page = ref(1);
const totalPages = ref(0);
const total = ref(null);
const kakaoPlaces = ref([]);
const kakaoPage = ref(1);
const kakaoAvailable = ref(false);
const kakaoLoading = ref(false);
const brokenImages = ref(new Set());
const searched = ref(false);
const searching = ref(false);
const pendingQuery = ref(null);
const addingNo = ref(null);
const addingKakaoId = ref(null);
const editingMemoId = ref(null);
const memoDraft = ref('');
const savingMemo = ref(false);
const searchBoxEl = ref(null);
const resultsEl = ref(null);
const kakaoBoxEl = ref(null);
const kakaoResultsEl = ref(null);

let searchSeq = 0;
let kakaoSeq = 0;

onMounted(() => {
  regionsApi.sidos().then((list) => { sidos.value = list || []; }).catch(() => {});
  placesApi.status().then(({ available }) => { kakaoAvailable.value = Boolean(available); }).catch(() => {});
});

const canSearch = computed(() => Boolean(keyword.value.trim() || sidoCode.value || contentTypeId.value));
const isNewSearchPending = computed(() => searching.value && pendingQuery.value != null);
const kakaoTotalPages = computed(() => Math.ceil(kakaoPlaces.value.length / PAGE_SIZE));
const pagedKakaoPlaces = computed(() => {
  const start = (kakaoPage.value - 1) * PAGE_SIZE;
  return kakaoPlaces.value.slice(start, start + PAGE_SIZE);
});

function scrollToEl(el) {
  if (typeof el?.scrollIntoView === 'function') {
    el.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }
}

function parsePageResponse(res, fallbackPage) {
  const items = res?.items ?? [];
  const hasTotal = typeof res?.total === 'number' && Number.isFinite(res.total);
  const resolvedPage = typeof res?.page === 'number' && res.page > 0 ? res.page : fallbackPage;
  const resolvedTotalPages = typeof res?.totalPages === 'number' && Number.isFinite(res.totalPages)
    ? res.totalPages
    : (hasTotal ? (res.total === 0 ? 0 : Math.ceil(res.total / PAGE_SIZE)) : (items.length ? 1 : 0));
  return {
    items,
    page: resolvedPage,
    total: hasTotal ? res.total : null,
    totalPages: resolvedTotalPages,
  };
}

async function fetchAttractions(query, targetPage, { scroll = false, isNewSearch = false } = {}) {
  const seq = ++searchSeq;
  searching.value = true;
  pendingQuery.value = isNewSearch ? query : null;
  try {
    let currentTarget = targetPage;
    let res = await attractionsApi.list({
      ...query,
      page: currentTarget,
      size: PAGE_SIZE,
    });
    if (seq !== searchSeq) return null;

    let parsed = parsePageResponse(res, currentTarget);
    if (parsed.page > parsed.totalPages && parsed.totalPages > 0) {
      currentTarget = parsed.totalPages;
      res = await attractionsApi.list({
        ...query,
        page: currentTarget,
        size: PAGE_SIZE,
      });
      if (seq !== searchSeq) return null;
      parsed = parsePageResponse(res, currentTarget);
    }

    lastQuery.value = query;
    results.value = parsed.items;
    page.value = parsed.page;
    total.value = parsed.total;
    totalPages.value = parsed.totalPages;
    searched.value = true;
    if (scroll) {
      await nextTick();
      if (seq === searchSeq) scrollToEl(resultsEl.value || searchBoxEl.value);
    }
    return seq === searchSeq ? res : null;
  } catch (e) {
    if (seq === searchSeq) toast.show(e.message, 'err');
    return null;
  } finally {
    if (seq === searchSeq) {
      searching.value = false;
      pendingQuery.value = null;
    }
  }
}

async function search() {
  const q = keyword.value.trim();
  if (!canSearch.value) return;
  const query = {
    sidoCode: sidoCode.value || undefined,
    contentTypeId: contentTypeId.value || undefined,
    keyword: q || undefined,
    sort: 'popular',
  };
  kakaoPlaces.value = [];
  kakaoPage.value = 1;
  const kSeq = ++kakaoSeq;
  const sido = sidos.value.find((s) => String(s.sidoCode) === String(sidoCode.value));
  const kakaoPromise = q && kakaoAvailable.value
    ? (() => {
      kakaoLoading.value = true;
      return placesApi.search({ q: sido ? `${sido.sidoName} ${q}`.slice(0, 50) : q })
        .then((res) => {
          if (kSeq !== kakaoSeq) return;
          const list = res?.live ? (res.places || []) : [];
          kakaoPlaces.value = sido ? list.filter((p) => p.sidoCode === sido.sidoCode) : list;
          kakaoPage.value = 1;
        })
        .catch(() => {
          if (kSeq === kakaoSeq) kakaoPlaces.value = [];
        })
        .finally(() => {
          if (kSeq === kakaoSeq) kakaoLoading.value = false;
        });
    })()
    : (() => {
      kakaoLoading.value = false;
      return Promise.resolve();
    })();

  await fetchAttractions(query, 1, { isNewSearch: true });
  await kakaoPromise;
}

async function movePage(nextPage) {
  if (isNewSearchPending.value || !lastQuery.value) return;
  const target = Number(nextPage);
  if (!Number.isFinite(target) || target < 1) return;
  if (totalPages.value > 0 && target > totalPages.value) return;
  if (target === page.value && !searching.value) return;
  await fetchAttractions(lastQuery.value, target, { scroll: true });
}

function moveKakaoPage(nextPage) {
  const target = Number(nextPage);
  if (!Number.isFinite(target) || target < 1 || target > kakaoTotalPages.value) return;
  if (target === kakaoPage.value) return;
  kakaoPage.value = target;
  nextTick(() => scrollToEl(kakaoResultsEl.value || kakaoBoxEl.value));
}

/** 1클릭 즉시 찜 (메모는 찜한 뒤 카드에서 선택 편집) */
async function add(a) {
  if (addingNo.value != null) return;
  addingNo.value = a.no;
  try {
    const wish = await roomsApi.addWish(roomId.value, a.no);
    room.applyEvent({ type: 'WISH_ADDED', roomId: roomId.value, payload: { wish: { ...wish, likedByMe: false } } });
    toast.show('찜에 담았어요 · 필요하면 아래 카드에서 메모를 남길 수 있어요', 'ok');
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    addingNo.value = null;
  }
}

/** D8: 관광지 DB 에 없는 카카오 장소(식당·카페·숙소)도 바로 여행방 찜에 담기 */
async function addKakao(p) {
  const kid = p?.kakaoId;
  if (!kid || addingKakaoId.value != null) return;
  addingKakaoId.value = kid;
  try {
    const wish = await roomsApi.addWish(roomId.value, {
      kakaoPlaceId: kid,
      placeName: p.name,
      placeAddr: p.addr || null,
      placeLat: p.lat ?? null,
      placeLng: p.lng ?? null,
      placeSido: p.sidoCode ?? null,
      placeGugun: p.gugunCode ?? null,
      placeKind: p.kind || 'PLACE',
    });
    room.applyEvent({ type: 'WISH_ADDED', roomId: roomId.value, payload: { wish: { ...wish, likedByMe: false } } });
    toast.show('카카오 장소를 찜에 담았어요 · 아래 카드에서 메모를 남길 수 있어요', 'ok');
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    addingKakaoId.value = null;
  }
}

async function searchNearbyAttraction(p) {
  const query = { nearLat: p.lat, nearLng: p.lng, sort: 'distance' };
  const res = await fetchAttractions(query, 1, { scroll: true, isNewSearch: true });
  if (res) {
    const count = typeof res.total === 'number' && Number.isFinite(res.total) ? res.total : (res.items?.length ?? 0);
    toast.show(`'${p.name}' 근처 관광지 ${count}곳을 찾았어요`);
  }
}

function startEditMemo(w) {
  editingMemoId.value = w.wishId;
  memoDraft.value = w.memo || '';
}

async function saveMemo(w) {
  if (savingMemo.value) return;
  savingMemo.value = true;
  try {
    const updated = await roomsApi.updateWish(roomId.value, w.wishId, memoDraft.value.trim());
    room.applyEvent({ type: 'WISH_UPDATED', roomId: roomId.value, payload: { wish: updated } });
    editingMemoId.value = null;
    toast.show('메모를 저장했어요', 'ok');
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    savingMemo.value = false;
  }
}

// ---------- 찜 카드 ----------
async function toggleLike(w) {
  try {
    const res = await (w.likedByMe ? roomsApi.unlike(roomId.value, w.wishId) : roomsApi.like(roomId.value, w.wishId));
    room.applyEvent({
      type: 'WISH_LIKED', roomId: roomId.value,
      payload: { wishId: w.wishId, likeCount: res.likeCount, userId: room.myId, liked: res.likedByMe },
    });
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

async function remove(w) {
  const ok = await confirm.ask({
    title: '찜에서 뺄까요?', message: `“${w.title}”을(를) 이 방의 찜에서 빼요. 다른 멤버 화면에서도 사라져요.`, okText: '빼기', danger: true,
  });
  if (!ok) return;
  try {
    await roomsApi.removeWish(roomId.value, w.wishId);
    room.applyEvent({ type: 'WISH_REMOVED', roomId: roomId.value, payload: { wishId: w.wishId } });
  } catch (e) {
    toast.show(e.message, 'err');
  }
}
</script>

<template>
  <div class="wb">
    <section ref="searchBoxEl" class="box">
      <h3>장소 찾기</h3>
      <form class="wish-search" @submit.prevent="search">
        <div class="wish-filters">
          <select id="wish-sido" name="wish-sido" v-model="sidoCode" class="select" aria-label="지역 선택">
            <option value="">전체 지역</option>
            <option v-for="s in sidos" :key="s.sidoCode" :value="String(s.sidoCode)">{{ s.sidoName }}</option>
          </select>
          <select id="wish-type" name="wish-type" v-model="contentTypeId" class="select" aria-label="유형 선택">
            <option value="">전체 유형</option>
            <option v-for="t in CONTENT_TYPES" :key="t.id" :value="String(t.id)">{{ t.name }}</option>
          </select>
        </div>
        <div class="searchbar">
          <input id="wish-keyword" name="wish-keyword" v-model="keyword" type="search" placeholder="가고 싶은 장소 이름으로 검색해요" maxlength="50" aria-label="장소 이름">
          <button class="btn btn-sm btn-coral" type="submit" :disabled="searching || !canSearch">{{ searching ? '찾는 중…' : '검색' }}</button>
        </div>
      </form>
      <p v-if="searched && !results.length && !kakaoPlaces.length && !kakaoLoading" class="muted">검색 결과가 없어요. 지역·유형이나 이름을 바꿔 찾아보세요.</p>
      <template v-if="results.length">
        <p v-if="total != null" class="result-meta muted">관광지 {{ total.toLocaleString() }}곳 · {{ page }}/{{ totalPages }}쪽</p>
        <ul ref="resultsEl" class="results" :class="{ loading: searching }" :aria-busy="searching">
          <li v-for="a in results" :key="a.no">
            <img v-if="a.firstImage1 && !brokenImages.has(a.firstImage1)" :src="a.firstImage1" alt=""
                 loading="lazy" width="56" height="56" @error="brokenImages.add(a.firstImage1)">
            <span v-else-if="a.firstImage1" class="ph noimg" style="font-size:11px">사진 준비 중</span>
            <span v-else class="ph" aria-hidden="true">🏞️</span>
            <div class="info">
              <b>{{ a.title }}</b>
              <span class="muted">{{ a.addr1 || '주소 정보 없음' }}</span>
              <template v-if="!savedAttraction(a) && sameNameWishes(a.title).length">
                <small>같은 이름의 장소가 방에 있어요</small>
                <small v-for="wish in sameNameWishes(a.title)" :key="wish.wishId" class="muted">방에 담은 주소 · {{ wish.addr1 || '주소 정보 없음' }}</small>
              </template>
            </div>
            <button v-if="savedAttraction(a)" class="btn btn-sm" type="button" disabled>담았어요</button>
            <button v-else class="btn btn-sm btn-yellow" type="button" :disabled="addingNo === a.no" @click="add(a)">
              {{ addingNo === a.no ? '담는 중…' : '찜' }}
            </button>
          </li>
        </ul>
        <PagerNav
          :page="page"
          :total-pages="totalPages"
          :class="{ disabled: isNewSearchPending }"
          :aria-disabled="isNewSearchPending ? 'true' : undefined"
          :inert="isNewSearchPending || undefined"
          @move="movePage"
        />
      </template>
      <div v-if="kakaoLoading || kakaoPlaces.length" ref="kakaoBoxEl" class="kakao-box">
        <p class="kakao-head"><b>숙소·식당 등 (카카오)</b> <small class="muted">식당·카페·숙소도 바로 찜에 담을 수 있어요</small></p>
        <p v-if="kakaoLoading" class="muted">카카오 장소를 찾는 중…</p>
        <template v-else>
          <ul ref="kakaoResultsEl" class="results">
            <li v-for="(p, idx) in pagedKakaoPlaces" :key="p.kakaoId || ((kakaoPage - 1) * PAGE_SIZE + idx)">
              <span class="ph" aria-hidden="true">{{ p.kind === 'HOTEL' ? '🏨' : '📍' }}</span>
              <div class="info">
                <b>{{ p.name }}</b>
                <span class="muted">{{ [p.category, p.addr || '주소 정보 없음'].filter(Boolean).join(' · ') }}</span>
                <template v-if="!wishedKakao.has(p.kakaoId) && sameNameWishes(p.name).length">
                  <small>같은 이름의 장소가 방에 있어요</small>
                  <small v-for="wish in sameNameWishes(p.name)" :key="wish.wishId" class="muted">방에 담은 주소 · {{ wish.addr1 || '주소 정보 없음' }}</small>
                </template>
              </div>
              <div class="kakao-btns">
                <button v-if="p.kakaoId && wishedKakao.has(p.kakaoId)" class="btn btn-sm" type="button" disabled>담았어요</button>
                <button v-else-if="p.kakaoId" class="btn btn-sm btn-yellow" type="button"
                        :disabled="addingKakaoId === p.kakaoId" @click="addKakao(p)">
                  {{ addingKakaoId === p.kakaoId ? '담는 중…' : '찜' }}
                </button>
                <button class="btn btn-sm" type="button" @click="searchNearbyAttraction(p)">근처 관광지</button>
                <a v-if="p.lat && p.lng" class="btn btn-sm btn-ghost"
                   :href="`https://map.kakao.com/link/map/${encodeURIComponent(p.name)},${p.lat},${p.lng}`"
                   target="_blank" rel="noopener noreferrer">지도 ↗</a>
              </div>
            </li>
          </ul>
          <PagerNav :page="kakaoPage" :total-pages="kakaoTotalPages" @move="moveKakaoPage" />
        </template>
      </div>
    </section>

    <section class="box">
      <div class="head">
        <h3>우리가 찜한 곳 <span class="muted">{{ wishes.length }}곳</span></h3>
        <span v-if="flashes.wishes" class="rm-who">{{ flashes.wishes }}</span>
      </div>
      <p v-if="!wishes.length" class="muted">아직 찜한 곳이 없어요. 위에서 장소를 찾아 담아 보세요.</p>
      <div class="cards">
        <article v-for="w in wishes" :key="w.wishId" class="wish" :class="{ 'rm-flash': flashes['wish:' + w.wishId] }">
          <div class="pic">
            <img v-if="w.firstImage1 && !brokenImages.has(w.firstImage1)" :src="w.firstImage1" alt=""
                 loading="lazy" width="84" height="84" @error="brokenImages.add(w.firstImage1)">
            <span v-else-if="w.firstImage1" class="noimg" style="font-size:11px">사진 준비 중</span>
            <span v-else aria-hidden="true">{{ w.kakaoPlaceId ? (w.placeKind === 'HOTEL' ? '🏨' : '📍') : '🏞️' }}</span>
          </div>
          <div class="body">
            <b class="ttl">
              <RouterLink v-if="w.attractionNo" :to="`/attractions/${w.attractionNo}`">{{ w.title }}</RouterLink>
              <template v-else>
                <a v-if="w.latitude && w.longitude"
                   :href="`https://map.kakao.com/link/map/${encodeURIComponent(w.title)},${w.latitude},${w.longitude}`"
                   target="_blank" rel="noopener noreferrer">{{ w.title }} ↗</a>
                <span v-else>{{ w.title }}</span>
                <span class="kakao-tag">카카오</span>
              </template>
            </b>
            <span class="muted addr">{{ w.addr1 }}</span>
            <form v-if="editingMemoId === w.wishId" class="memo-row" @submit.prevent="saveMemo(w)">
              <input :name="'wish-memo-' + w.wishId" v-model="memoDraft" class="input" maxlength="100" placeholder="메모 입력 (비우면 삭제)" aria-label="찜 메모">
              <button class="btn btn-sm btn-coral" type="submit" :disabled="savingMemo">저장</button>
              <button class="btn btn-sm btn-ghost" type="button" @click="editingMemoId = null">취소</button>
            </form>
            <p v-else-if="w.memo" class="memo">“{{ w.memo }}”</p>
            <p class="by muted">{{ w.addedByName || '탈퇴한 회원' }}님이 담았어요</p>
            <span v-if="flashes['wish:' + w.wishId]" class="rm-who">{{ flashes['wish:' + w.wishId] }}</span>
          </div>
          <div class="acts">
            <button
              class="like" :class="{ on: w.likedByMe }" type="button" :aria-pressed="w.likedByMe"
              :aria-label="`좋아요 ${w.likeCount}개`" @click="toggleLike(w)"
            >👍 {{ w.likeCount }}</button>
            <div class="act-right">
              <button class="btn btn-sm btn-ghost" type="button" @click="startEditMemo(w)">{{ w.memo ? '메모 수정' : '+ 메모' }}</button>
              <button class="btn btn-sm btn-danger" type="button" @click="remove(w)">빼기</button>
            </div>
          </div>
        </article>
      </div>
    </section>
  </div>
</template>

<style scoped>
.wb { display: grid; gap: 16px; }
.box { background: var(--lining); border: var(--bd); border-radius: var(--r-xl); padding: 16px; display: grid; gap: 12px; box-shadow: var(--ledge); }
.box h3 { font-size: 16px; }
.head { display: flex; align-items: center; gap: 10px; }
.searchbar { box-shadow: none; padding: 4px; }
.wish-search { display: grid; gap: 8px; }
.wish-filters { display: flex; gap: 8px; flex-wrap: wrap; }
.wish-filters .select { width: auto; min-width: 120px; height: 36px; font-size: 13.5px; }
.kakao-box { border-top: 1px dashed var(--line); padding-top: 10px; display: grid; gap: 8px; }
.kakao-head { display: flex; gap: 8px; flex-wrap: wrap; align-items: baseline; font-size: 13.5px; }
.kakao-btns { display: inline-flex; gap: 4px; flex: none; flex-wrap: wrap; }
.kakao-tag { display: inline-block; margin-left: 6px; padding: 1px 6px; border-radius: 999px; font-size: 11px; font-weight: 700; background: var(--mustard-s); border: 1px solid var(--line); vertical-align: middle; }
.act-right { display: inline-flex; gap: 4px; align-items: center; }
.result-meta { font-size: 13px; margin: 0; }
.results { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; }
.results.loading { opacity: .6; transition: opacity .15s; }
.box :deep(.pager) { margin: 4px 0 0; }
.box :deep(.pager.disabled) { opacity: .5; pointer-events: none; }
.results li { display: flex; gap: 10px; align-items: center; padding: 8px; border: 1.5px solid var(--line); border-radius: var(--r); background: var(--white); }
.results img, .results .ph { width: 56px; height: 56px; border-radius: 10px; object-fit: cover; flex: none; background: var(--cream); display: grid; place-items: center; font-size: 24px; }
.info { flex: 1; min-width: 0; display: grid; gap: 2px; }
.info b, .info .muted { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 14px; }
.memo-row { display: flex; gap: 6px; margin-top: 4px; flex-wrap: wrap; }
.memo-row .input { height: 34px; flex: 1; min-width: 140px; }
.cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 270px), 1fr)); gap: 16px; padding-bottom: 6px; }
.wish { display: grid; grid-template-columns: 84px minmax(0, 1fr); grid-template-areas: 'pic body' 'acts acts'; gap: 10px; border: var(--bd); border-radius: var(--r-lg); padding: 12px; background: var(--white); box-shadow: var(--ledge); }
.pic { grid-area: pic; width: 84px; height: 84px; border-radius: 10px; overflow: hidden; background: var(--cream); display: grid; place-items: center; font-size: 30px; }
.pic img { width: 100%; height: 100%; object-fit: cover; }
.body { grid-area: body; display: grid; gap: 2px; align-content: start; min-width: 0; }
.ttl { overflow-wrap: anywhere; }
.ttl a:hover { text-decoration: underline; }
.addr { font-size: 12px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.memo { font-size: 13px; color: var(--text); overflow-wrap: anywhere; }
.by { font-size: 12px; }
.acts { grid-area: acts; display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 6px; }
.like { border: 1.5px solid var(--case); border-radius: var(--r-btn); background: var(--white); color: var(--case); padding: 5px 12px; font-weight: 800; cursor: pointer; }
.like:hover { background: var(--case-s); }
.like.on { background: var(--case); color: var(--white); }
</style>
