<script setup>
import { computed, ref, watch } from 'vue';
import { useAuthStore } from '@/stores/auth';
import { parkingMeta } from '@/utils/parking';
import { cachedParking, fetchParking, parkingKey } from '@/utils/parkingCache';

// 자동차 구간 장소 아래 펼치는 주변 주차장·예상 주차비 줄 (펼칠 때만 지연 호출, 결과 캐시)
const props = defineProps({
  item: { type: Object, required: true },
  stay: { type: Number, default: 60 },
});
const emit = defineEmits(['loaded', 'focus-parking']);

const auth = useAuthStore();
const open = ref(false);
const loading = ref(false);
const error = ref('');
const result = ref(null); // { live, items } | { guest: true }
const selectedIdx = ref(0);
const hasFee = (lot) => lot?.fee?.free === true || (lot?.estimatedFee != null && Number.isFinite(Number(lot.estimatedFee)) && Number(lot.estimatedFee) >= 0);
const allMissingFee = computed(() => {
  const items = result.value?.items || [];
  return items.length > 0 && items.every((lot) => !hasFee(lot));
});

async function load() {
  if (!auth.isLoggedIn) {
    result.value = { guest: true };
    error.value = '';
    return;
  }
  const cached = cachedParking(parkingKey(props.item, props.stay));
  if (!cached) loading.value = true;
  error.value = '';
  try {
    const normalized = cached || await fetchParking(props.item, props.stay);
    result.value = normalized;
    selectedIdx.value = 0;
    emit('loaded', { uid: props.item.uid, ...normalized });
    emit('focus-parking', normalized.items[0] ? { lot: normalized.items[0], stay: props.stay, active: false } : null);
  } catch {
    error.value = '지금은 주차장 정보를 불러올 수 없어요.';
  } finally {
    loading.value = false;
  }
}

function toggle() {
  open.value = !open.value;
  if (open.value) {
    load();
  } else {
    emit('focus-parking', null);
  }
}

function selectLot(lot, idx) {
  selectedIdx.value = idx;
  emit('focus-parking', { lot, stay: props.stay, active: true });
}

watch(() => props.stay, () => {
  if (open.value && auth.isLoggedIn) load();
});
</script>

<script>
// 캐시는 utils/parkingCache 가 가진다 (계획 경비 합계와 함께 쓴다). 테스트용으로 비우기를 그대로 내보낸다
export { clearParkingCache } from '@/utils/parkingCache';
</script>

<template>
  <div class="stop-parking" @click.stop>
    <button type="button" class="parking-toggle" :aria-expanded="open" @click="toggle">
      🅿 주변 주차장 보기 <small>{{ open ? '▴' : '▾' }}</small>
    </button>
    <div v-if="open" class="parking-panel">
      <p v-if="result?.guest" class="parking-msg muted">로그인하면 주변 주차장과 주차비를 볼 수 있어요.</p>
      <p v-else-if="loading" class="parking-msg muted">주변 주차장을 찾는 중…</p>
      <p v-else-if="error || result?.live === false" class="parking-msg muted">{{ error || '지금은 주차장 정보를 불러올 수 없어요.' }}</p>
      <p v-else-if="!result?.items?.length" class="parking-msg muted">반경 500m 안에 등록된 주차장이 없어요.</p>
      <template v-else>
        <ul class="parking-list">
          <li v-for="(lot, idx) in result.items" :key="`${lot.name}-${idx}`" class="parking-row" :class="{ on: selectedIdx === idx }"
              @click="selectLot(lot, idx)">
            <a v-if="lot.placeUrl" :href="lot.placeUrl" target="_blank" rel="noopener noreferrer" class="parking-name" @click.stop>{{ lot.name }}</a>
            <b v-else class="parking-name">{{ lot.name }}</b>
            <span class="parking-meta"> · {{ parkingMeta(lot, stay) }}</span>
          </li>
        </ul>
        <p v-if="allMissingFee" class="parking-msg muted">요금은 공공데이터에 있는 주차장만 보여 드려요.</p>
        <small class="parking-source muted">예상 요금 출처: 공공데이터 전국주차장정보표준데이터 · 부산 공영주차장 (실제와 다를 수 있어요)</small>
      </template>
    </div>
  </div>
</template>
