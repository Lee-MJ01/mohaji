<script setup>
defineProps({
  steps: { type: Array, default: () => [] },
  running: { type: Boolean, default: false },
});
</script>

<template>
  <div v-if="steps.length" class="ai-steps-box" aria-live="polite">
    <p class="ai-steps-head">AI가 일하는 중</p>
    <ul class="ai-step-list">
      <li v-for="(s, i) in steps" :key="i" class="ai-step">
        <span class="ai-step-mark" aria-hidden="true">{{ running && i === steps.length - 1 ? '⋯' : '✓' }}</span>
        <span>{{ s }}</span>
      </li>
    </ul>
  </div>
</template>
