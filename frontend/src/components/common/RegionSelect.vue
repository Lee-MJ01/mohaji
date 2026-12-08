<script setup>
import { onMounted, ref, watch } from 'vue';
import { regionsApi } from '@/api/regions';
import { useToastStore } from '@/stores/toast';

// 시·도 → 구·군 연동 셀렉트. v-model:sido / v-model:gugun (값은 코드 문자열, 비우면 '')
const props = defineProps({
  sido: { type: [String, Number], default: '' },
  gugun: { type: [String, Number], default: '' },
  sidoPlaceholder: { type: String, default: '시·도 선택' },
  gugunPlaceholder: { type: String, default: '구·군 선택' },
});
const emit = defineEmits(['update:sido', 'update:gugun']);

const toast = useToastStore();
const sidos = ref([]);
const guguns = ref([]);

async function loadGuguns(sidoCode) {
  guguns.value = [];
  if (!sidoCode) return;
  try {
    guguns.value = await regionsApi.guguns(sidoCode);
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

onMounted(async () => {
  try {
    sidos.value = await regionsApi.sidos();
  } catch (e) {
    toast.show(e.message, 'err');
  }
  await loadGuguns(props.sido);
});

// 시·도가 바뀌면 구·군을 다시 불러오고 선택을 비운다
watch(() => props.sido, async (v, old) => {
  const changed = String(v ?? '') !== String(old ?? '');
  await loadGuguns(v);
  if (changed && !guguns.value.some((g) => String(g.gugunCode) === String(props.gugun))) emit('update:gugun', '');
});
</script>

<template>
  <div class="row">
    <select name="sido" class="select" :value="sido" aria-label="시·도" @change="emit('update:sido', $event.target.value)">
      <option value="">{{ sidoPlaceholder }}</option>
      <option v-for="s in sidos" :key="s.sidoCode" :value="s.sidoCode">{{ s.sidoName }}</option>
    </select>
    <select name="gugun" class="select" :value="gugun" :disabled="!sido" aria-label="구·군" @change="emit('update:gugun', $event.target.value)">
      <option value="">{{ gugunPlaceholder }}</option>
      <option v-for="g in guguns" :key="g.gugunCode" :value="g.gugunCode">{{ g.gugunName }}</option>
    </select>
  </div>
</template>
