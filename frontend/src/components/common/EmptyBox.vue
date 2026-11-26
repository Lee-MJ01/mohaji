<script setup>
defineProps({
  em: { type: String, default: '🧳' },
  title: { type: String, required: true },
  desc: { type: String, default: '' },
});
</script>

<template>
  <div class="empty">
    <span class="em">{{ em }}</span>
    <b>{{ title }}</b>
    <p>{{ desc }}</p>
    <slot />
  </div>
</template>
