<script setup>
import { computed } from 'vue';

// PageResponse 의 page / totalPages 를 받아 .pager 를 그린다 (기존 renderPager 와 같은 동작)
const props = defineProps({
  page: { type: Number, required: true },
  totalPages: { type: Number, required: true },
  windowSize: { type: Number, default: 10 },
});
const emit = defineEmits(['move']);

const start = computed(() => Math.floor((props.page - 1) / props.windowSize) * props.windowSize + 1);
const end = computed(() => Math.min(start.value + props.windowSize - 1, props.totalPages));
const pages = computed(() => Array.from({ length: end.value - start.value + 1 }, (_, i) => start.value + i));
</script>

<template>
  <div v-if="totalPages > 1" class="pager">
    <button type="button" aria-label="이전" :disabled="start === 1" @click="emit('move', start - 1)">‹</button>
    <button v-for="p in pages" :key="p" type="button" :class="{ on: p === page }" @click="emit('move', p)">{{ p }}</button>
    <button type="button" aria-label="다음" :disabled="end >= totalPages" @click="emit('move', end + 1)">›</button>
  </div>
</template>
