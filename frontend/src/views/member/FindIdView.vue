<script setup>
import { reactive, ref } from 'vue';
import { membersApi } from '@/api/members';
import { useToastStore } from '@/stores/toast';
import { validEmail } from '@/utils/validate';
import EmailInput from '@/components/common/EmailInput.vue';

const toast = useToastStore();
const form = reactive({ userName: '', emailId: '', emailDomain: '' });
const result = ref(null); // { ok, userId?, message? }
const busy = ref(false);

async function submit() {
  if (!form.userName.trim()) { toast.show('모든 항목을 입력해 주세요.', 'err'); return; }
  if (!validEmail(form.emailId.trim(), form.emailDomain.trim())) { toast.show('이메일을 올바르게 입력해 주세요.', 'err'); return; }
  busy.value = true;
  try {
    const res = await membersApi.findId({
      userName: form.userName.trim(), emailId: form.emailId.trim(), emailDomain: form.emailDomain.trim(),
    });
    result.value = { ok: true, userId: res.userId };
  } catch (e) {
    result.value = { ok: false, message: e.message };
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <main class="wrap auth-page">
    <div class="auth-card">
      <h1><span class="mark">아이디</span> 찾기</h1>
      <p class="desc">가입할 때 입력한 이름과 이메일을 알려 주세요.</p>
      <form class="auth-form" novalidate @submit.prevent="submit">
        <div class="field">
          <label for="userName">이름</label>
          <input id="userName" v-model="form.userName" class="input" maxlength="30" required>
        </div>
        <div class="field">
          <label>이메일</label>
          <EmailInput v-model:email-id="form.emailId" v-model:email-domain="form.emailDomain" />
        </div>
        <button class="btn btn-coral btn-lg btn-block" type="submit" :disabled="busy">아이디 찾기</button>
        <div v-if="result" class="result-box" :class="{ err: !result.ok }">
          <template v-if="result.ok">회원님의 아이디는<strong>{{ result.userId }}</strong></template>
          <template v-else>{{ result.message }}</template>
        </div>
        <div class="auth-links">
          <RouterLink to="/members/login">로그인</RouterLink>
          <RouterLink to="/members/find-pw">비밀번호 찾기</RouterLink>
        </div>
      </form>
    </div>
  </main>
</template>
