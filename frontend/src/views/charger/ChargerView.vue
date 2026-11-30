<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { feedsApi } from '@/api/feeds';
import { regionsApi } from '@/api/regions';
import { useToastStore } from '@/stores/toast';
import { useLeafletMap, textNode } from '@/composables/useLeafletMap';
import { usePopIn } from '@/composables/usePopIn';
import { evIcon } from '@/utils/mapIcons';
import EmptyBox from '@/components/common/EmptyBox.vue';

// 시도 코드 → 중심 좌표 (선택한 지역으로 지도를 옮기고 그 주변 충전소를 찾는다)
const CENTER = {
  1: [37.5665, 126.978], 2: [37.4563, 126.7052], 3: [36.3504, 127.3845], 4: [35.8714, 128.6014], 5: [35.1595, 126.8526],
  6: [35.1796, 129.0756], 7: [35.5384, 129.3114], 8: [36.48, 127.289], 31: [37.275, 127.0094], 32: [37.7519, 128.8761],
  33: [36.6424, 127.489], 34: [36.8151, 127.1139], 35: [36.5684, 128.7294], 36: [35.228, 128.6811], 37: [35.8242, 127.148],
  38: [34.9507, 127.4872], 39: [33.4996, 126.5312],
};

const route = useRoute();
const toast = useToastStore();
const root = ref(null);
usePopIn(root);
const mapEl = ref(null);
const map = useLeafletMap(mapEl);
const markers = new Map();

const sidos = ref([]);
const initial = CENTER[route.query.sidoCode] ? String(route.query.sidoCode) : '1';
const sido = ref(initial);
const onlyAvail = ref(false);
const stations = ref(null);
const mock = ref(false);
const notice = ref('');
const error = ref('');
let center = CENTER[initial];
let radius = 20;

const view = computed(() => (stations.value || []).filter((s) => !onlyAvail.value || s.available > 0));
const stateLabel = (s) => (s.state === 'ok' ? `대기 ${s.available} / ${s.total}` : s.state === 'use' ? `충전중 ${s.charging} / ${s.total}` : '점검중');
const stateClass = (s) => (s.state === 'ok' ? 'forest' : s.state === 'use' ? '' : 'plain');

function draw() {
  map.clear();
  markers.clear();
  const pts = [];
  view.value.forEach((s) => {
    const popup = textNode([s.statNm, `${stateLabel(s)} · ${s.fast ? '급속' : '완속'}`, s.busiNm || '']);
    markers.set(s.statId, map.addMarker([s.lat, s.lng], evIcon(s.state), { popup }));
    pts.push([s.lat, s.lng]);
  });
  if (pts.length) map.fitTo(pts, { padding: [40, 40], maxZoom: 14 });
  else map.setView(center, 11);
}

async function load() {
  stations.value = null;
  error.value = '';
  try {
    const res = await feedsApi.chargers({ lat: center[0], lng: center[1], radiusKm: radius });
    stations.value = res.stations;
    mock.value = !!res.mock;
    notice.value = res.notice || '';
    map.whenReady(draw);
  } catch (e) {
    error.value = e.message;
  }
}

function search() {
  if (!sido.value) { toast.show('지역을 골라 주세요.', 'err'); return; }
  center = CENTER[sido.value];
  radius = 20;
  load();
}
function locate() {
  if (!navigator.geolocation) { toast.show('이 브라우저는 위치 정보를 지원하지 않아요.', 'err'); return; }
  navigator.geolocation.getCurrentPosition(
    (pos) => { center = [pos.coords.latitude, pos.coords.longitude]; radius = 5; load(); },
    () => toast.show('내 위치를 가져오지 못했어요. 지역을 직접 골라 주세요.', 'err'),
    { timeout: 8000 });
}
// 필터를 바꾸면 지도 마커도 다시 그린다
const toggleAvail = () => draw();
// 목록 클릭 → 지도 이동 + 팝업
function focus(s) {
  const m = markers.get(s.statId);
  if (!m) return;
  map.getMap().flyTo(m.getLatLng(), 16, { duration: 0.6 });
  m.openPopup();
}

onMounted(() => {
  regionsApi.sidos().then((s) => { sidos.value = s; }).catch((e) => toast.show(e.message, 'err'));
  map.invalidate();
  load();
});
</script>

<template>
  <main id="ev" ref="root" class="wrap">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">가는 길에 충전 한 번</span>전기차 충전소</h1>
        <p>상태는 5분마다 새로 받아요 <span v-if="mock" class="tag plain">샘플 데이터</span></p>
        <p v-if="notice" class="muted" style="font-size:13px">{{ notice }}</p>
      </div>
      <button class="btn" type="button" @click="locate">📍 내 위치</button>
    </div>
    <div class="explore">
      <section>
        <form class="searchbar" @submit.prevent="search">
          <select v-model="sido" aria-label="지역">
            <option value="">지역을 골라 주세요</option>
            <option v-for="s in sidos" :key="s.sidoCode" :value="String(s.sidoCode)">{{ s.sidoName }}</option>
          </select>
          <label class="check" style="padding:0 8px"><input v-model="onlyAvail" type="checkbox" @change="toggleAvail"> 사용 가능만</label>
          <button class="btn btn-coral" type="submit">찾기</button>
        </form>
        <div class="result-bar">
          <span v-if="!stations && !error">불러오는 중…</span>
          <span v-else-if="stations"><b>{{ view.length }}</b>곳</span>
        </div>
        <div style="display:grid;gap:12px">
          <template v-if="!stations && !error"><div v-for="n in 3" :key="n" class="sk-card skeleton" style="height:84px"></div></template>
          <EmptyBox v-else-if="error" em="😢" title="충전소를 불러오지 못했어요" :desc="error" />
          <EmptyBox v-else-if="!view.length" em="⚡" title="조건에 맞는 충전소가 없어요" desc="다른 지역을 고르거나 반경을 넓혀 보세요." />
          <template v-else>
            <div v-for="s in view" :key="s.statId" class="panel" style="padding:16px;cursor:pointer" data-pop @click="focus(s)">
              <div style="display:flex;justify-content:space-between;gap:8px"><b style="color:var(--ink)">{{ s.statNm }}</b><span class="tag" :class="stateClass(s)">{{ stateLabel(s) }}</span></div>
              <p class="muted" style="font-size:13px">{{ s.addr }} · {{ s.fast ? '급속' : '완속' }} · {{ s.useTime || '시간 정보 없음' }} · {{ s.distanceKm }}km</p>
            </div>
          </template>
        </div>
      </section>
      <aside class="explore-map">
        <div class="map-frame">
          <div ref="mapEl" class="map"></div>
          <div class="map-legend">
            <span><span class="pin-ev" style="display:inline-grid;width:16px;height:16px">⚡</span> 대기</span>
            <span><span class="pin-ev use" style="display:inline-grid;width:16px;height:16px">⚡</span> 충전중</span>
            <span><span class="pin-ev off" style="display:inline-grid;width:16px;height:16px">⚡</span> 점검</span>
          </div>
        </div>
      </aside>
    </div>
  </main>
</template>
