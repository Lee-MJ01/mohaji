<script setup>
import { computed } from 'vue';

// 별점 : 보기만(readonly) 하거나 1~5 를 눌러 고른다. 같은 별을 다시 누르면 선택이 풀린다(별점은 선택 사항)
const props = defineProps({
  modelValue: { type: Number, default: null },
  readonly: { type: Boolean, default: false },
  label: { type: String, default: '별점' },
});
const emit = defineEmits(['update:modelValue']);

const value = computed(() => Number(props.modelValue) || 0);
const text = computed(() => (value.value ? `${props.label} ${value.value}점` : `${props.label} 없음`));

function pick(n) {
  if (props.readonly) return;
  emit('update:modelValue', value.value === n ? null : n);
}
</script>

<template>
  <span v-if="readonly" class="stars" role="img" :aria-label="text">
    <span v-for="n in 5" :key="n" class="star" :class="{ on: n <= value }" aria-hidden="true">★</span>
  </span>
  <span v-else class="stars input" role="radiogroup" :aria-label="label">
    <button v-for="n in 5" :key="n" type="button" class="star" :class="{ on: n <= value }" role="radio"
            :aria-checked="n === value" :aria-label="`${n}점`" @click="pick(n)">★</button>
  </span>
</template>

<style scoped>
.stars { display: inline-flex; gap: 2px; line-height: 1; }
.star { font-size: 18px; color: var(--line); }
.star.on { color: #ff9f1c; }
button.star { border: 0; background: none; padding: 2px; cursor: pointer; font-size: 26px; transition: transform var(--t); }
button.star:hover { transform: scale(1.12); }
@media (prefers-reduced-motion: reduce) {
  button.star:hover { transform: none; }
}
button.star:focus-visible { outline: 2px solid var(--ink); outline-offset: 2px; border-radius: 4px; }
</style>
