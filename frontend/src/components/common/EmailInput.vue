<script setup>
// 이메일 아이디 @ 도메인 (도메인은 자주 쓰는 목록에서 고르거나 직접 입력)
defineProps({ emailId: { type: String, default: '' }, emailDomain: { type: String, default: '' } });
const emit = defineEmits(['update:emailId', 'update:emailDomain']);
</script>

<template>
  <div class="row">
    <input name="email-id" class="input" :value="emailId" placeholder="이메일 아이디" maxlength="50" required aria-label="이메일 아이디"
           @input="emit('update:emailId', $event.target.value)">
    <span class="at">@</span>
    <input name="email-domain" class="input" :value="emailDomain" list="email-domains" placeholder="도메인 선택·입력" maxlength="50" required
           aria-label="이메일 도메인" @input="emit('update:emailDomain', $event.target.value)">
    <datalist id="email-domains">
      <option value="ssafy.com" /><option value="naver.com" /><option value="gmail.com" />
      <option value="daum.net" /><option value="kakao.com" />
    </datalist>
  </div>
</template>
