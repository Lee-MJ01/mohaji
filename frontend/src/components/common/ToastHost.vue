<script setup>
import { useToastStore } from '@/stores/toast';

const toast = useToastStore();
</script>

<template>
  <div class="toast-box" aria-live="polite">
    <div v-for="t in toast.items" :key="t.id" class="toast" :class="t.type">
      {{ t.message }}
      <button v-if="t.action" class="toast-action" type="button" @click="toast.run(t)">{{ t.action.label }}</button>
    </div>
  </div>
</template>
