<script setup>
defineProps({ peeking: Boolean });
</script>

<template>
  <div class="search-dock" :class="{ peeking }">
    <div v-show="!peeking" :inert="peeking || undefined">
      <slot />
    </div>
    <slot name="peek" />
  </div>
</template>
