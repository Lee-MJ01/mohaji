<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router';
import L from 'leaflet';
import { hotplacesApi } from '@/api/hotplaces';
import { placesApi } from '@/api/places';
import { attractionsApi } from '@/api/attractions';
import { NO_VIEW } from '@/api/views';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { useLeafletMap } from '@/composables/useLeafletMap';
import { handleApiError } from '@/utils/apiError';
import { isAuthReloading } from '@/utils/authSync';
import { readSessionDraft, registerDraftCapturer, removeSessionDraft } from '@/utils/sessionDraft';
import { pinIcon } from '@/utils/mapIcons';
import { CONTENT_TYPES } from '@/utils/constants';

const MAX_BYTES = 5 * 1024 * 1024;
const EXT = ['jpg', 'jpeg', 'png', 'webp', 'gif'];
const TYPE_IDS = [12, 14, 15, 39, 38, 32, 28, 25];
const typeList = CONTENT_TYPES.filter((t) => TYPE_IDS.includes(t.id));
const now = new Date();
const todayIso = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const confirm = useConfirmStore();
const toast = useToastStore();

const id = computed(() => (route.params.id ? Number(route.params.id) : null));
const draftScope = computed(() => (id.value ? `hotplace:edit:${id.value}` : 'hotplace:new'));
const form = reactive({ title: '', visitDate: todayIso, address: '', description: '', contentTypeId: 12, latitude: null, longitude: null });
const file = ref(null);
const preview = ref('');        // 미리보기 주소 (새로 고른 파일이면 objectURL)
let objectUrl = null;
const fileMsg = ref('');
const over = ref(false);
const titleInvalid = ref(false);
const busy = ref(false);
const dirty = ref(false);
const done = ref(false);
const mapEl = ref(null);
const map = useLeafletMap(mapEl);
let marker = null;

// 장소·주소 검색 (카카오 로컬 우선, 미설정이면 관광지 DB 검색으로 대체)
const placeQuery = ref('');
const placeResults = ref([]);
const placeSearching = ref(false);
const placeSearched = ref(false);
const kakaoAvailable = ref(null);
const pickedLabel = ref('');
let reverseSeq = 0;

const touch = () => { dirty.value = true; };
const revoke = () => { if (objectUrl) { URL.revokeObjectURL(objectUrl); objectUrl = null; } };

// ---------- 사진 ----------
function setFile(f) {
  fileMsg.value = '';
  if (!f) return;
  const ext = (f.name.split('.').pop() || '').toLowerCase();
  if (!EXT.includes(ext) || !f.type.startsWith('image/')) { fileMsg.value = '이미지 파일(jpg·png·webp·gif)만 올릴 수 있어요.'; return; }
  if (f.size > MAX_BYTES) { fileMsg.value = '사진은 5MB 이하만 올릴 수 있어요.'; return; }
  revoke();
  objectUrl = URL.createObjectURL(f);
  file.value = f;
  preview.value = objectUrl;
  touch();
}
const onPick = (e) => { setFile(e.target.files[0]); e.target.value = ''; };
const onDrop = (e) => { over.value = false; if (e.dataTransfer.files[0]) setFile(e.dataTransfer.files[0]); };

// ---------- 지도 : 클릭하면 마커, 마커는 끌어서 옮길 수 있다 ----------
function setPoint(lat, lng, { resolveAddr = false, label = '' } = {}) {
  form.latitude = Number(lat.toFixed(6));
  form.longitude = Number(lng.toFixed(6));
  if (label) pickedLabel.value = label;
  if (!marker) {
    marker = L.marker([lat, lng], { draggable: true, icon: pinIcon(form.contentTypeId) }).addTo(map.getMap());
    marker.on('dragend', () => { const p = marker.getLatLng(); setPoint(p.lat, p.lng, { resolveAddr: true }); touch(); });
  } else {
    marker.setLatLng([lat, lng]);
  }
  if (resolveAddr) resolveAddress(lat, lng);
}
async function resolveAddress(lat, lng) {
  if (kakaoAvailable.value === false) return;
  const seq = ++reverseSeq;
  try {
    const r = await placesApi.reverse(lat, lng);
    if (seq !== reverseSeq || !r) return;
    const addr = r.addr || [r.sidoName, r.gugunName].filter(Boolean).join(' ');
    if (addr) {
      pickedLabel.value = addr;
      if (!form.address.trim()) form.address = addr;
    }
  } catch { /* 역지오코딩 미지원·바다 등은 조용히 무시 */ }
}
async function searchPlace() {
  const q = placeQuery.value.trim();
  if (!q) return;
  placeSearching.value = true;
  placeSearched.value = false;
  try {
    let items = [];
    if (kakaoAvailable.value !== false) {
      try {
        const res = await placesApi.search({ q });
        if (res?.live) {
          kakaoAvailable.value = true;
          items = (res.places || []).slice(0, 6).map((p) => ({
            key: `k-${p.kakaoId || p.name}-${p.lat}`,
            name: p.name,
            addr: p.addr || [p.sidoName, p.gugunName].filter(Boolean).join(' '),
            lat: p.lat,
            lng: p.lng,
          }));
        } else {
          kakaoAvailable.value = false;
        }
      } catch { /* 카카오 실패 시 관광지 검색으로 보충 */ }
    }
    if (!items.length) {
      const res = await attractionsApi.list({ keyword: q, size: 6 });
      items = (res.items || []).filter((a) => a.latitude && a.longitude).map((a) => ({
        key: `a-${a.no}`,
        name: a.title,
        addr: a.addr1 || [a.sidoName, a.gugunName].filter(Boolean).join(' '),
        lat: a.latitude,
        lng: a.longitude,
      }));
    }
    placeResults.value = items;
    placeSearched.value = true;
  } finally {
    placeSearching.value = false;
  }
}
function choosePlace(p) {
  setPoint(p.lat, p.lng, { label: p.addr || p.name });
  map.whenReady(() => map.setView([p.lat, p.lng], 15));
  if (p.addr) form.address = p.addr;
  if (!form.title.trim() && p.name) form.title = p.name;
  placeResults.value = [];
  placeSearched.value = false;
  touch();
}
const pickHint = computed(() => {
  if (form.latitude == null) return '위에서 장소·주소를 찾거나 지도를 눌러 위치를 골라 주세요';
  const label = pickedLabel.value || form.address.trim();
  return label ? `위치 선택됨 · ${label}` : '지도에 위치를 선택했어요 (핀을 끌어 미세 조정할 수 있어요)';
});
const selectType = (tid) => {
  form.contentTypeId = tid; touch();
  marker?.setIcon(pinIcon(tid));
};

let unmounted = false;
const unregisterDraft = registerDraftCapturer(() => {
  if (!dirty.value || done.value) return null;
  if (!form.title.trim() && !form.description.trim() && !form.address.trim() && form.latitude == null) return null;
  return {
    scope: draftScope.value,
    data: {
      title: form.title,
      visitDate: form.visitDate,
      address: form.address,
      description: form.description,
      contentTypeId: form.contentTypeId,
      latitude: form.latitude,
      longitude: form.longitude,
      pickedLabel: pickedLabel.value,
    },
  };
});

async function restoreDraft() {
  const scope = draftScope.value;
  const draft = readSessionDraft(scope, auth.user?.userId);
  if (!draft) return;
  const ok = await confirm.ask({
    title: '쓰던 내용을 불러올까요?',
    message: id.value
      ? '로그인이 끝나기 전에 수정하던 내용이 남아 있어요.'
      : '로그인이 끝나기 전에 작성하던 내용이 남아 있어요. 사진은 다시 골라 주세요.',
    okText: '불러오기',
  });
  removeSessionDraft(scope);
  if (!ok || unmounted) return;
  Object.assign(form, {
    title: draft.title ?? '',
    visitDate: draft.visitDate || todayIso,
    address: draft.address ?? '',
    description: draft.description ?? '',
    contentTypeId: draft.contentTypeId ?? 12,
  });
  pickedLabel.value = draft.pickedLabel ?? '';
  if (draft.latitude != null && draft.longitude != null) {
    map.whenReady(() => {
      setPoint(draft.latitude, draft.longitude, { label: draft.pickedLabel || '' });
      map.setView([draft.latitude, draft.longitude], 14);
    });
  }
  dirty.value = true;
  toast.show('쓰던 내용을 불러왔어요.', 'ok');
}

onMounted(async () => {
  placesApi.status().then(({ available }) => { kakaoAvailable.value = Boolean(available); }).catch(() => { kakaoAvailable.value = false; });
  map.whenReady(() => {
    map.getMap().on('click', (e) => { setPoint(e.latlng.lat, e.latlng.lng, { resolveAddr: true }); touch(); });
    map.invalidate();
  });
  if (!id.value) {
    await restoreDraft();
    return;
  }
  try {
    const h = await hotplacesApi.get(id.value, NO_VIEW);
    if (h.userId !== auth.user?.userId) {
      toast.show('작성자만 수정할 수 있어요.', 'err');
      router.replace(`/hotplaces/${id.value}`);
      return;
    }
    Object.assign(form, {
      title: h.title, visitDate: String(h.visitDate).slice(0, 10), address: h.address || '', description: h.description || '', contentTypeId: h.contentTypeId,
    });
    preview.value = h.imagePath;
    map.whenReady(() => { setPoint(h.latitude, h.longitude); map.setView([h.latitude, h.longitude], 14); });
    dirty.value = false;
    if (!unmounted) await restoreDraft();
  } catch (e) {
    handleApiError(e);
  }
});
onBeforeUnmount(() => {
  unmounted = true;
  unregisterDraft();
  revoke();
});

onBeforeRouteLeave(async () => {
  if (isAuthReloading() || !dirty.value || done.value) return true;
  return confirm.ask({ title: '작성을 그만할까요?', message: '쓰던 내용이 사라져요.', okText: '나가기', danger: true });
});

// ---------- 저장 (기존과 같은 multipart 필드명) ----------
async function submit() {
  const title = form.title.trim();
  if (!id.value && !file.value) { toast.show('사진을 골라 주세요.', 'err'); return; }
  if (!title) { titleInvalid.value = true; toast.show('장소 이름을 입력해 주세요.', 'err'); return; }
  if (form.latitude == null) { toast.show('지도에서 위치를 골라 주세요.', 'err'); return; }
  if (!form.visitDate || form.visitDate > todayIso) { toast.show('다녀온 날은 오늘까지만 고를 수 있어요.', 'err'); return; }

  const fd = new FormData();
  if (file.value) fd.append('image', file.value);
  fd.append('title', title);
  fd.append('contentTypeId', form.contentTypeId);
  fd.append('visitDate', form.visitDate);
  fd.append('description', form.description);
  fd.append('latitude', form.latitude);
  fd.append('longitude', form.longitude);
  fd.append('address', form.address.trim());
  busy.value = true;
  try {
    const res = await (id.value ? hotplacesApi.update(id.value, fd) : hotplacesApi.create(fd));
    removeSessionDraft(draftScope.value);
    toast.show(id.value ? '저장했어요' : '붙였어요', 'ok');
    done.value = true;
    router.replace(`/hotplaces/${res.hotplaceId}`);
  } catch (e) {
    busy.value = false;
    handleApiError(e);
  }
}
</script>

<template>
  <main id="hotnew" class="wrap">
    <div class="page-head"><div>
      <h1 class="title"><span class="hand">오늘의 한 장</span>{{ id ? '핫플 수정' : '핫플 붙이기' }}</h1>
      <p>사진, 위치, 다녀온 날을 남겨 주세요.</p>
    </div></div>
    <form class="panel" novalidate @submit.prevent="submit">
      <div class="form-grid">
        <div class="field">
          <label>사진 <span class="req">*</span></label>
          <label class="dropzone" :class="{ over }" @dragenter.prevent="over = true" @dragover.prevent="over = true" @dragleave.prevent="over = false" @drop.prevent="onDrop">
            <input type="file" accept="image/*" @change="onPick">
            <div v-show="!preview"><span class="em">📷</span><b>사진을 끌어 놓거나 눌러서 고르세요</b><span class="muted">jpg · png · webp · gif, 5MB 이하</span></div>
            <img v-if="preview" class="preview" :src="preview" alt="미리보기">
          </label>
          <span v-if="fileMsg" class="hint err">{{ fileMsg }}</span>
        </div>
        <div class="field">
          <label for="hotplace-place-search">위치 <span class="req">*</span></label>
          <div class="place-search">
            <input id="hotplace-place-search" name="hotplace-place-search" v-model="placeQuery" class="input" type="search"
                   maxlength="50" placeholder="장소 이름이나 주소로 위치 찾기" @keydown.enter.prevent="searchPlace">
            <button class="btn btn-sm" type="button" :disabled="placeSearching || !placeQuery.trim()" @click="searchPlace">
              {{ placeSearching ? '찾는 중…' : '검색' }}
            </button>
          </div>
          <ul v-if="placeResults.length" class="place-results" aria-label="위치 검색 결과">
            <li v-for="p in placeResults" :key="p.key">
              <button type="button" @click="choosePlace(p)">
                <b>{{ p.name }}</b>
                <small v-if="p.addr" class="muted">{{ p.addr }}</small>
              </button>
            </li>
          </ul>
          <small v-else-if="placeSearched" class="hint">검색 결과가 없어요. 다른 이름이나 지도를 눌러 직접 찍어 주세요.</small>
          <div class="map-frame pick-map"><div ref="mapEl" class="map"></div><span class="hint-chip">지도를 눌러 위치를 찍어 주세요</span></div>
          <span class="hint" :class="{ ok: form.latitude != null }">{{ pickHint }}</span>
        </div>
        <div class="field">
          <label for="f-title">장소 이름 <span class="req">*</span></label>
          <input id="f-title" v-model="form.title" class="input" :class="{ invalid: titleInvalid }" maxlength="100" placeholder="예: 순천만 노을 포인트" @input="touch(); titleInvalid = false">
        </div>
        <div class="field">
          <label for="f-date">다녀온 날 <span class="req">*</span></label>
          <input id="f-date" v-model="form.visitDate" class="input" type="date" :max="todayIso" @input="touch">
        </div>
        <div class="field full">
          <label>장소 유형 <span class="req">*</span></label>
          <div class="stickers">
            <button v-for="t in typeList" :key="t.id" type="button" class="sticker" :data-type="t.id" :class="{ on: form.contentTypeId === t.id }" @click="selectType(t.id)">
              <span class="dot"></span>{{ t.name }}
            </button>
          </div>
        </div>
        <div class="field full">
          <label for="f-address">주소 <small class="muted">(선택)</small></label>
          <input id="f-address" v-model="form.address" class="input" maxlength="200" placeholder="예: 전남 순천시 순천만길 513-25" @input="touch">
        </div>
        <div class="field full">
          <label for="f-desc">설명</label>
          <textarea id="f-desc" v-model="form.description" class="textarea" maxlength="2000" placeholder="어떤 점이 좋았나요?" @input="touch"></textarea>
          <div class="counter">{{ form.description.length }} / 2000</div>
        </div>
      </div>
      <div class="form-actions">
        <RouterLink class="btn btn-ghost" :to="id ? `/hotplaces/${id}` : '/hotplaces'">취소</RouterLink>
        <button class="btn btn-coral" type="submit" :disabled="busy">{{ id ? '저장하기' : '등록하기' }}</button>
      </div>
    </form>
  </main>
</template>

<style scoped>
.place-search { display: flex; gap: 6px; margin-bottom: 6px; }
.place-search .input { height: 38px; flex: 1; min-width: 0; }
.place-results { list-style: none; margin: 0 0 6px; padding: 4px; border: var(--bd); border-radius: 10px; background: var(--white); display: grid; gap: 2px; max-height: 180px; overflow-y: auto; }
.place-results button { width: 100%; text-align: left; border: 0; background: none; padding: 6px 8px; border-radius: 8px; cursor: pointer; display: grid; gap: 2px; }
.place-results button:hover { background: var(--mustard-s); }
.place-results b { font-size: 13.5px; color: var(--ink); }
.place-results small { font-size: 12px; }
</style>
