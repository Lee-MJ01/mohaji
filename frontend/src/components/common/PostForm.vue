<script setup>
import { reactive, ref, watch } from 'vue';
import { onBeforeRouteLeave } from 'vue-router';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { isAuthReloading } from '@/utils/authSync';

// 게시글·공지 공용 작성 폼 : 제목·내용(글자 수)·(선택) 상단 고정, 작성 중 이탈 확인
const props = defineProps({
  hand: { type: String, default: '' },
  heading: { type: String, required: true },
  submitText: { type: String, default: '등록하기' },
  cancelTo: { type: String, required: true },
  maxContent: { type: Number, default: 5000 },
  pinnable: { type: Boolean, default: false },
  initial: { type: Object, default: null }, // { title, content, pinned } — 수정 모드
  busy: { type: Boolean, default: false },
});
const emit = defineEmits(['submit']);

const confirm = useConfirmStore();
const toast = useToastStore();

const form = reactive({ title: '', content: '', pinned: false });
const titleError = ref('');
const dirty = ref(false);
const finished = ref(false);

// 수정 모드 : 기존 값이 도착하면 채우고 "수정 안 됨" 상태로
watch(() => props.initial, (v) => {
  if (!v) return;
  Object.assign(form, { title: v.title ?? '', content: v.content ?? '', pinned: !!v.pinned });
  dirty.value = false;
}, { immediate: true });

const touch = () => { dirty.value = true; titleError.value = ''; };
/** 저장·등록에 성공해 화면을 떠나기 직전에 호출 → 이탈 확인을 건너뛴다 */
function done() { finished.value = true; }
function getDraft() {
  return { title: form.title, content: form.content, pinned: form.pinned };
}
function applyDraft(draft) {
  if (!draft) return;
  form.title = draft.title ?? '';
  form.content = draft.content ?? '';
  if ('pinned' in draft) form.pinned = !!draft.pinned;
  dirty.value = true;
  titleError.value = '';
}
const isDirty = () => dirty.value && !finished.value;
// touch : 슬롯(장소 태그 등)에서 값이 바뀌었을 때 "수정함" 으로 표시해 이탈 확인이 뜨게 한다
defineExpose({ done, touch, getDraft, applyDraft, isDirty });

onBeforeRouteLeave(async () => {
  if (isAuthReloading() || !dirty.value || finished.value) return true;
  return confirm.ask({ title: '작성을 그만할까요?', message: '쓰던 내용이 사라져요.', okText: '나가기', danger: true });
});

function submit() {
  const title = form.title.trim();
  const content = form.content.trim();
  if (!title) { titleError.value = '제목을 입력해 주세요.'; return; }
  if (!content) { toast.show('내용을 입력해 주세요.', 'err'); return; }
  emit('submit', props.pinnable ? { title, content, pinned: form.pinned } : { title, content });
}
</script>

<template>
  <main id="write" class="wrap" style="max-width:820px">
    <div class="page-head"><div><h1 class="title"><span class="hand">{{ hand }}</span>{{ heading }}</h1></div></div>
    <form class="panel" style="display:grid;gap:16px" novalidate @submit.prevent="submit">
      <div class="field">
        <label for="f-title">제목 <span class="req">*</span></label>
        <input id="f-title" v-model="form.title" class="input" :class="{ invalid: titleError }" maxlength="100" @input="touch">
        <span v-if="titleError" class="hint err">{{ titleError }}</span>
      </div>
      <div class="field">
        <label for="f-content">내용 <span class="req">*</span></label>
        <textarea id="f-content" v-model="form.content" class="textarea" :maxlength="maxContent" style="min-height:320px" @input="touch"></textarea>
        <div class="counter">{{ form.content.length }} / {{ maxContent }}</div>
      </div>
      <slot name="extra" />
      <label v-if="pinnable" class="switch"><input v-model="form.pinned" type="checkbox" @change="touch"> 목록 맨 위에 고정</label>
      <div class="form-actions">
        <RouterLink class="btn btn-ghost" :to="cancelTo">취소</RouterLink>
        <button class="btn btn-coral" type="submit" :disabled="busy">{{ submitText }}</button>
      </div>
    </form>
  </main>
</template>
