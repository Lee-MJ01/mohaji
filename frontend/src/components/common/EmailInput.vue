<script setup>
import { ref, useId, watch } from 'vue';

// 단일 이메일 입력칸 (자동완성 지원, 내부적으로 emailId / emailDomain 으로 분리해 기존 API 와 호환)
const props = defineProps({ emailId: { type: String, default: '' }, emailDomain: { type: String, default: '' } });
const emit = defineEmits(['update:emailId', 'update:emailDomain']);

const inputId = useId();
const combine = (id, dom) => (id && dom ? `${id}@${dom}` : id || (dom ? `@${dom}` : ''));
const raw = ref(combine(props.emailId, props.emailDomain));

watch(() => [props.emailId, props.emailDomain], ([id, dom]) => {
  const joined = combine(id, dom);
  // 외부에서 값이 채워졌을 때만(예: 내 정보 수정 초기 로드) 입력값을 맞춘다
  const cur = raw.value.trim();
  const idx = cur.indexOf('@');
  const curId = idx >= 0 ? cur.slice(0, idx) : cur;
  const curDom = idx >= 0 ? cur.slice(idx + 1) : '';
  if (curId !== id || curDom !== dom) raw.value = joined;
});

function onInput(value) {
  raw.value = value;
  const trimmed = value.trim();
  const idx = trimmed.indexOf('@');
  if (idx >= 0) {
    emit('update:emailId', trimmed.slice(0, idx));
    emit('update:emailDomain', trimmed.slice(idx + 1));
  } else {
    emit('update:emailId', trimmed);
    emit('update:emailDomain', '');
  }
}
</script>

<template>
  <input :id="inputId" name="email" class="input" type="email" autocomplete="email" maxlength="101" required
         placeholder="예: trip@example.com" aria-label="이메일" :value="raw"
         @input="onInput($event.target.value)">
</template>
