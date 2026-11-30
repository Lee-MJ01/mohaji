<script setup>
import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import L from 'leaflet';
import { adminApi } from '../api/adminApi';
import { attractionsApi } from '@/api/attractions';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { useLeafletMap } from '@/composables/useLeafletMap';
import { handleAdminError } from '../utils';
import { pinIcon } from '@/utils/mapIcons';
import { CONTENT_TYPES } from '@/utils/constants';
import RegionSelect from '@/components/common/RegionSelect.vue';

// 관리자 관광지 등록·수정 : 유형 스티커, 시도·구군, 지도 클릭 좌표, 사진 주소 또는 업로드, 삭제(계획에 담겼으면 409)
const route = useRoute();
const router = useRouter();
const confirm = useConfirmStore();
const toast = useToastStore();

const no = computed(() => (route.params.no ? Number(route.params.no) : null));
const form = reactive({
  title: '', contentTypeId: 12, sido: '', gugun: '', addr1: '', addr2: '', tel: '', homepage: '', image: '', overview: '', latitude: null, longitude: null,
});
const titleInvalid = ref(false);
const imgMsg = ref({ cls: 'hint', text: '' });
const busy = ref(false);
const ready = ref(false);
const mapEl = ref(null);
const map = useLeafletMap(mapEl);
let marker = null;

function setPoint(lat, lng) {
  form.latitude = Number(lat.toFixed(6));
  form.longitude = Number(lng.toFixed(6));
  if (!marker) {
    marker = L.marker([lat, lng], { draggable: true, icon: pinIcon(form.contentTypeId) }).addTo(map.getMap());
    marker.on('dragend', () => { const p = marker.getLatLng(); setPoint(p.lat, p.lng); });
  } else {
    marker.setLatLng([lat, lng]);
  }
}
const pickHint = computed(() => (form.latitude == null ? '아직 위치를 고르지 않았어요' : `위도 ${form.latitude}, 경도 ${form.longitude}`));
const selectType = (id) => { form.contentTypeId = id; marker?.setIcon(pinIcon(id)); };

async function upload(e) {
  const f = e.target.files[0];
  e.target.value = '';
  if (!f) return;
  if (f.size > 5 * 1024 * 1024) { imgMsg.value = { cls: 'hint err', text: '사진은 5MB 이하만 올릴 수 있어요.' }; return; }
  imgMsg.value = { cls: 'hint', text: '올리는 중…' };
  try {
    const res = await adminApi.uploadImage(f);
    form.image = res.url;
    imgMsg.value = { cls: 'hint ok', text: '올렸어요. 저장하면 반영돼요.' };
  } catch (err) {
    imgMsg.value = { cls: 'hint err', text: err.message };
  }
}

onMounted(async () => {
  map.whenReady(() => { map.getMap().on('click', (e) => setPoint(e.latlng.lat, e.latlng.lng)); map.invalidate(); });
  if (!no.value) { ready.value = true; return; }
  try {
    const a = await attractionsApi.get(no.value);
    Object.assign(form, {
      title: a.title || '', contentTypeId: a.contentTypeId || 12, sido: a.areaCode ?? '', gugun: a.siGunGuCode ?? '',
      addr1: a.addr1 || '', addr2: a.addr2 || '', tel: a.tel || '', homepage: a.homepage || '', image: a.firstImage1 || '', overview: a.overview || '',
    });
    ready.value = true;
    if (a.latitude && a.longitude) map.whenReady(() => { setPoint(a.latitude, a.longitude); map.setView([a.latitude, a.longitude], 14); });
  } catch (e) {
    handleAdminError(e);
  }
});

async function submit() {
  const title = form.title.trim();
  if (!title) { titleInvalid.value = true; toast.show('관광지 이름을 입력해 주세요.', 'err'); return; }
  if (!form.sido) { toast.show('시·도를 골라 주세요.', 'err'); return; }
  if (form.latitude == null) { toast.show('지도에서 위치를 골라 주세요.', 'err'); return; }
  const t = (v) => v.trim() || null;
  const body = {
    title, contentTypeId: form.contentTypeId, areaCode: Number(form.sido), siGunGuCode: form.gugun ? Number(form.gugun) : null,
    addr1: t(form.addr1), addr2: t(form.addr2), tel: t(form.tel), homepage: t(form.homepage), firstImage1: t(form.image),
    overview: t(form.overview), latitude: form.latitude, longitude: form.longitude,
  };
  busy.value = true;
  try {
    const res = await (no.value ? adminApi.updateAttraction(no.value, body) : adminApi.createAttraction(body));
    toast.show(no.value ? '저장했어요' : '등록했어요', 'ok');
    router.replace('/attractions');
  } catch (e) {
    busy.value = false;
    handleAdminError(e);
  }
}

async function remove() {
  const ok = await confirm.ask({ title: '관광지를 삭제할까요?', message: '여행 계획에 담긴 관광지는 지울 수 없어요. 삭제하면 되돌릴 수 없어요.', okText: '삭제', danger: true });
  if (!ok) return;
  try {
    await adminApi.removeAttraction(no.value);
    toast.show('삭제했어요', 'ok');
    router.replace('/attractions');
  } catch (e) {
    handleAdminError(e);
  }
}
</script>

<template>
  <div id="hotnew" class="adm-body">
    <div class="page-head"><div>
      <h1 class="title"><span class="hand">관리실</span>{{ no ? '관광지 수정' : '관광지 등록' }}</h1>
      <p>이름·유형·지역·위치는 꼭 필요해요. 사진은 주소를 넣거나 파일을 올려도 돼요.<template v-if="no"> <a :href="`/attractions/${no}`" target="_blank" rel="noopener">사용자 화면에서 보기 ↗</a></template></p>
    </div></div>
    <form class="panel" novalidate @submit.prevent="submit">
      <div class="form-grid">
        <div class="field full">
          <label for="f-title">관광지 이름 <span class="req">*</span></label>
          <input id="f-title" v-model="form.title" class="input" :class="{ invalid: titleInvalid }" maxlength="200" @input="titleInvalid = false">
        </div>
        <div class="field full">
          <label>장소 유형 <span class="req">*</span></label>
          <div class="stickers">
            <button v-for="t in CONTENT_TYPES" :key="t.id" type="button" class="sticker" :data-type="t.id" :class="{ on: form.contentTypeId === t.id }" @click="selectType(t.id)">
              <span class="dot"></span>{{ t.name }}
            </button>
          </div>
        </div>
        <div class="field full">
          <label>지역 <span class="req">*</span></label>
          <RegionSelect v-if="ready" v-model:sido="form.sido" v-model:gugun="form.gugun" />
        </div>
        <div class="field"><label for="f-addr1">주소</label><input id="f-addr1" v-model="form.addr1" class="input" maxlength="100"></div>
        <div class="field"><label for="f-addr2">상세 주소</label><input id="f-addr2" v-model="form.addr2" class="input" maxlength="100"></div>
        <div class="field"><label for="f-tel">전화</label><input id="f-tel" v-model="form.tel" class="input" maxlength="20" placeholder="예: 02-1234-5678"></div>
        <div class="field"><label for="f-home">홈페이지</label><input id="f-home" v-model="form.homepage" class="input" maxlength="1000" placeholder="https://"></div>
        <div class="field full">
          <label for="f-img">사진 주소 <small class="muted">(100자까지, 또는 파일 올리기)</small></label>
          <div class="row">
            <input id="f-img" v-model="form.image" class="input" maxlength="100" placeholder="https://… 또는 /uploads/…">
            <label class="btn btn-sm" style="cursor:pointer">📷 파일 올리기<input type="file" accept="image/*" hidden @change="upload"></label>
          </div>
          <span :class="imgMsg.cls">{{ imgMsg.text }}</span>
        </div>
        <div class="field full">
          <label>위치 <span class="req">*</span></label>
          <div class="map-frame pick-map"><div ref="mapEl" class="map"></div><span class="hint-chip">지도를 눌러 위치를 찍어 주세요</span></div>
          <span class="hint" :class="{ ok: form.latitude != null }">{{ pickHint }}</span>
        </div>
        <div class="field full">
          <label for="f-overview">소개</label>
          <textarea id="f-overview" v-model="form.overview" class="textarea" maxlength="10000"></textarea>
          <div class="counter">{{ form.overview.length }} / 10000</div>
        </div>
      </div>
      <div class="form-actions">
        <button v-if="no" class="btn btn-danger" type="button" style="margin-right:auto" @click="remove">삭제</button>
        <RouterLink class="btn btn-ghost" to="/attractions">취소</RouterLink>
        <button class="btn btn-coral" type="submit" :disabled="busy">{{ no ? '저장하기' : '등록하기' }}</button>
      </div>
    </form>
  </div>
</template>
