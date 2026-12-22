<script setup>
import { computed, nextTick, onMounted, ref } from 'vue';
import { placesApi } from '@/api/places';
import { ORIGIN, endpointFromPlace } from '@/utils/plan';

// 출발지·귀가지 고르기 (CUSTOM_PLACES_PLAN.md 4절) : 카카오 장소 검색 · 지도에서 찍기 · 최근 고른 곳(이 기기 3곳)
// 고른 곳은 이름을 다듬어 정한다 (예 "우리 집")
const props = defineProps({
  which: { type: String, required: true },
  /** 지금 정해진 위치 (없으면 null) */
  current: { type: Object, default: null },
  /** 지도에서 찍고 돌아온 곳 (/api/places/reverse 결과) */
  candidate: { type: Object, default: null },
  /** 검색 "가까운 순" 기준 { lat, lng } */
  near: { type: Object, default: null },
});
const emit = defineEmits(['save', 'clear', 'pick-map', 'close']);

const RECENT_KEY = 'enjoytrip.plan.endpoints';
const RECENT_MAX = 3;
const readRecent = () => {
  try {
    const list = JSON.parse(localStorage.getItem(RECENT_KEY) || '[]');
    return Array.isArray(list) ? list.filter((p) => p && p.name && Number.isFinite(p.lat) && Number.isFinite(p.lng)).slice(0, RECENT_MAX) : [];
  } catch {
    return [];
  }
};
const same = (a, b) => (a.kakaoId && b.kakaoId ? a.kakaoId === b.kakaoId
  : Math.abs(a.lat - b.lat) < 1e-4 && Math.abs(a.lng - b.lng) < 1e-4);
function remember(p) {
  const list = [p, ...readRecent().filter((x) => !same(x, p))].slice(0, RECENT_MAX);
  try { localStorage.setItem(RECENT_KEY, JSON.stringify(list)); } catch { /* 저장 못 해도 동작 */ }
}

const label = computed(() => (props.which === ORIGIN ? '출발지' : '귀가지'));
const recent = ref(readRecent());
const q = ref('');
const result = ref(null);
const chosen = ref(props.candidate ? endpointFromPlace(props.candidate) : null);
const name = ref(chosen.value?.name || '');
const qEl = ref(null);
const nameEl = ref(null);
const trimmed = computed(() => name.value.trim());
const regionOf = (p) => [p.sidoName, p.gugunName].filter(Boolean).join(' ');

onMounted(() => nextTick(() => (chosen.value ? nameEl.value : qEl.value)?.focus()));

async function search() {
  const k = q.value.trim();
  if (!k) return;
  result.value = { loading: true };
  try {
    result.value = await placesApi.search({ q: k, lat: props.near?.lat, lng: props.near?.lng });
  } catch (e) {
    result.value = { error: e.message };
  }
}
function choose(p) {
  chosen.value = endpointFromPlace(p);
  name.value = chosen.value.name;
  nextTick(() => { nameEl.value?.focus(); nameEl.value?.select(); });
}
function submit() {
  if (!chosen.value || !trimmed.value) return;
  const p = { ...chosen.value, name: trimmed.value.slice(0, 100) };
  remember(p);
  emit('save', p);
}
</script>

<template>
  <div class="modal-backdrop" @click.self="emit('close')" @keydown.esc="emit('close')">
    <div class="modal endpoint-modal" role="dialog" aria-modal="true" aria-labelledby="ep-title">
      <h3 id="ep-title">{{ which === ORIGIN ? '🏠' : '🏁' }} {{ label }} 정하기</h3>
      <p class="muted" style="font-size:13px;margin:0">
        {{ which === ORIGIN ? '집·숙소 등 여행을 시작하는 곳이에요. 첫 장소까지 가는 길과 시간을 계산해요.' : '여행을 마치고 돌아갈 곳이에요. 마지막 장소에서 가는 길과 도착 시각을 계산해요.' }}
        <br>정확한 집 주소 대신 가까운 역을 골라도 돼요. 나만 볼 수 있고 공개 계획에도 보이지 않아요.
      </p>

      <form v-if="chosen" class="ep-chosen" @submit.prevent="submit">
        <p class="muted" style="font-size:13px;margin:0">{{ chosen.addr || '주소 없음' }}{{ regionOf(chosen) ? ` · ${regionOf(chosen)}` : '' }}</p>
        <label class="cp-field">이름
          <input name="endpoint-name" ref="nameEl" v-model="name" class="input" maxlength="100" placeholder="예) 우리 집, 회사" required>
        </label>
        <div class="form-actions">
          <button type="button" class="btn" @click="chosen = null">다시 고르기</button>
          <button type="submit" class="btn btn-yellow" :disabled="!trimmed">{{ label }}로 정하기</button>
        </div>
      </form>

      <template v-else>
        <form class="ep-search" @submit.prevent="search">
          <input name="endpoint-keyword" ref="qEl" v-model="q" class="input" maxlength="50" :placeholder="`${label} 검색 (예: 서울역, OO아파트)`" :aria-label="`${label} 검색`">
          <button class="btn btn-sm" type="submit" :disabled="!q.trim() || result?.loading">찾기</button>
          <button class="btn btn-sm" type="button" title="지도에서 눌러 고르기" @click="emit('pick-map')">📍 지도에서</button>
        </form>
        <div class="ep-list">
          <template v-if="result">
            <p v-if="result.loading" class="muted">찾는 중…</p>
            <p v-else-if="result.error" class="muted">{{ result.error }}</p>
            <p v-else-if="!result.places?.length" class="muted">{{ result.notice || '검색 결과가 없어요.' }}</p>
            <button v-for="(p, i) in result.places || []" :key="p.kakaoId || i" type="button" class="ep-item" @click="choose(p)">
              <b>{{ p.name }}</b><small>{{ [p.category, p.addr].filter(Boolean).join(' · ') }}</small>
            </button>
          </template>
          <template v-else-if="recent.length">
            <p class="ep-head">최근 고른 곳</p>
            <button v-for="(p, i) in recent" :key="i" type="button" class="ep-item" @click="choose(p)">
              <b>🕘 {{ p.name }}</b><small>{{ p.addr || regionOf(p) }}</small>
            </button>
          </template>
        </div>
        <div class="form-actions">
          <button v-if="which === ORIGIN && current" type="button" class="btn" style="margin-right:auto" @click="emit('clear')">출발지 지우기</button>
          <button type="button" class="btn" @click="emit('close')">닫기</button>
        </div>
      </template>
    </div>
  </div>
</template>
