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
        <button type="button" class="ai-conv-title" :disabled="disabled" :title="c.title || '새 대화'" @click="$emit('select', c.conversationId)">{{ c.title || '새 대화' }}</button>
        <button type="button" class="ai-conv-del" :disabled="disabled" :aria-label="`${c.title || '새 대화'} 지우기`" @click="$emit('remove', c.conversationId)">🗑</button>
      </li>
    </ul>
    <p v-else-if="loggedIn" class="muted ai-side-note">아직 지난 대화가 없어요.</p>
    <RouterLink v-else class="ai-login-cta muted ai-side-note" :to="{ name: 'login', query: { redirect: '/ai' } }"
                aria-label="로그인하고 대화 남기기">
      <span class="t-rest">로그인하면 대화가 남아요</span>
      <span class="t-hover">로그인 바로 하러 가기 →</span>
    </RouterLink>
  </aside>
</template>

<style scoped>
.ai-login-cta {
  display: block;
  padding: 8px 10px;
  border: 1px dashed currentColor;
  border-radius: 10px;
  cursor: pointer;
  transition: background-color 0.15s, color 0.15s;
}
.t-hover,
.ai-login-cta:is(:hover, :focus-visible) .t-rest { display: none; }
.ai-login-cta:is(:hover, :focus-visible) {
  background: var(--coral);
  color: #fff;
}
.ai-login-cta:is(:hover, :focus-visible) .t-hover { display: inline; }
</style>
