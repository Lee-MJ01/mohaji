<script setup>
import MascotDog from '@/components/common/MascotDog.vue';

defineProps({
  em: { type: String, default: '🧳' },
  title: { type: String, required: true },
  desc: { type: String, default: '' },
});
</script>

<template>
  <div class="empty">
    <div class="empty-art" aria-hidden="true">
      <MascotDog :pose="em === '😢' ? 'lost' : 'sit'" :size="88" animated />
      <span v-show="em?.trim()" class="em">{{ em }}</span>
    </div>
    <b>{{ title }}</b>
    <p>{{ desc }}</p>
    <slot />
  </div>
</template>

<style scoped>
.empty-art {
  position: relative;
  width: fit-content;
  max-width: 100%;
  margin: 0 auto 8px;
}

.empty-art :deep(.mascot-dog) {
  max-width: 100%;
  height: auto;
}

.empty .empty-art .em {
  position: absolute;
  inset-inline-end: 2px;
  bottom: 9px;
  margin: 0;
  padding: 4px;
  border: var(--bd);
  border-radius: 8px;
  background: var(--white);
  font-size: 16px;
  line-height: 1;
  transform: rotate(8deg);
}
</style>
