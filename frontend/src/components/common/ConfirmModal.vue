<script setup>
import { nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { useConfirmStore } from '@/stores/confirm';

const confirm = useConfirmStore();
const okBtn = ref(null);

function onKey(e) {
  if (e.key === 'Escape') confirm.answer(false);
}

// 열리면 확인 버튼에 포커스, Esc 로 닫기
watch(() => confirm.open, async (open) => {
  if (open) {
    window.addEventListener('keydown', onKey);
    await nextTick();
    okBtn.value?.focus();
  } else {
    window.removeEventListener('keydown', onKey);
  }
});
onBeforeUnmount(() => window.removeEventListener('keydown', onKey));
</script>

<template>
  <div v-if="confirm.open" class="modal-backdrop" @click.self="confirm.answer(false)">
    <div class="modal" role="dialog" aria-modal="true" aria-labelledby="confirm-title">
      <h3 id="confirm-title">{{ confirm.title }}</h3>
      <p style="white-space:pre-line">{{ confirm.message }}</p>
      <div class="form-actions">
        <button type="button" class="btn btn-ghost" @click="confirm.answer(false)">취소</button>
        <button ref="okBtn" type="button" class="btn" :class="confirm.danger ? 'btn-danger' : 'btn-coral'"
                @click="confirm.answer(true)">{{ confirm.okText }}</button>
      </div>
    </div>
  </div>
</template>
