<script setup>
import { computed, nextTick, onMounted, ref } from 'vue';
import { PLACE_KINDS } from '@/utils/plan';

// 지도에서 찍은 곳을 담기 전에 이름·종류 확인 (이름은 건물 이름이나 주소로 미리 채워 둔다)
const props = defineProps({
  /** /api/places/reverse 결과 (PlaceResult) */
  place: { type: Object, required: true },
});
const emit = defineEmits(['add', 'close']);

const name = ref(props.place.name || '');
const kind = ref(props.place.kind === 'HOTEL' ? 'HOTEL' : 'PLACE');
const nameEl = ref(null);
const trimmed = computed(() => name.value.trim());
const region = computed(() => [props.place.sidoName, props.place.gugunName].filter(Boolean).join(' '));

onMounted(() => nextTick(() => { nameEl.value?.focus(); nameEl.value?.select(); }));

function submit() {
  if (!trimmed.value) return;
  emit('add', { ...props.place, name: trimmed.value.slice(0, 100) }, kind.value);
}
</script>

<template>
  <div class="modal-backdrop" @click.self="emit('close')" @keydown.esc="emit('close')">
    <form class="modal custom-place-modal" role="dialog" aria-modal="true" aria-labelledby="cp-title" @submit.prevent="submit">
      <h3 id="cp-title">📍 이 위치 담기</h3>
      <p class="muted" style="font-size:13px;margin:0">{{ place.addr || '주소 없음' }}{{ region ? ` · ${region}` : '' }}</p>
      <label class="cp-field">이름
        <input name="custom-place-name" ref="nameEl" v-model="name" class="input" maxlength="100" placeholder="예) 친구네 집, OO펜션" required>
      </label>
      <div class="cp-kinds" role="radiogroup" aria-label="종류">
        <label v-for="(k, id) in PLACE_KINDS" :key="id" class="cp-kind" :class="{ on: kind === id }">
          <input v-model="kind" type="radio" name="cp-kind" :value="id"> {{ k.em }} {{ k.name }}
        </label>
      </div>
      <p class="muted" style="font-size:12px;margin:0">숙소로 담으면 다음 날은 여기서 출발해요.</p>
      <div class="form-actions">
        <button type="button" class="btn" @click="emit('close')">취소</button>
        <button type="submit" class="btn btn-yellow" :disabled="!trimmed">담기</button>
      </div>
    </form>
  </div>
</template>
