<script setup>
defineProps({ count: { type: Number, default: 6 } });
</script>

<template>
  <div v-for="n in count" :key="n" class="sk-card skeleton"></div>
</template>
