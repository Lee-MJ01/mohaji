<script setup>
defineProps({
  items: { type: Array, default: () => [] },
  activeId: { type: String, default: '' },
  loggedIn: { type: Boolean, default: false },
  disabled: { type: Boolean, default: false },
});
defineEmits(['select', 'remove', 'create']);
</script>

<template>
  <aside class="ai-side" aria-label="지난 대화">
    <button v-if="loggedIn" type="button" class="btn btn-coral ai-new" :disabled="disabled" @click="$emit('create')">+ 새 대화</button>
    <ul v-if="loggedIn && items.length" class="ai-conv-list">
      <li v-for="c in items" :key="c.conversationId" class="ai-conv" :class="{ on: c.conversationId === activeId }">
        <button type="button" class="ai-conv-title" :disabled="disabled" @click="$emit('select', c.conversationId)">{{ c.title || '새 대화' }}</button>
        <button type="button" class="ai-conv-del" :disabled="disabled" :aria-label="`${c.title || '새 대화'} 지우기`" @click="$emit('remove', c.conversationId)">🗑</button>
      </li>
    </ul>
    <p v-else-if="loggedIn" class="muted ai-side-note">아직 지난 대화가 없어요.</p>
    <p v-else class="muted ai-side-note">로그인하면 대화가 남아요</p>
  </aside>
</template>
