<script setup>
import { ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAdminAuthStore } from '../stores/adminAuth';
import { safeRedirect } from '../router';

// 관리자 로그인 : 아이디·비밀번호만. 회원가입·아이디/비밀번호 찾기 링크는 두지 않는다 (계정은 관리자가 발급)
const auth = useAdminAuthStore();
const route = useRoute();
const router = useRouter();

const userId = ref('');
const userPw = ref('');
const error = ref('');
const busy = ref(false);

async function submit() {
  if (!userId.value.trim() || !userPw.value) {
    error.value = '아이디와 비밀번호를 입력해 주세요.';
    return;
  }
  busy.value = true;
  error.value = '';
  try {
    await auth.login(userId.value.trim(), userPw.value);
    router.replace(safeRedirect(route.query.redirect));
  } catch (e) {
    error.value = e.message;
    userPw.value = '';
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <div class="adm-login">
    <form class="panel" novalidate @submit.prevent="submit">
      <div>
        <h1 class="title"><span class="hand">관리실</span>관리자 로그인</h1>
        <p class="muted" style="margin-top:8px">관리자 계정으로만 들어올 수 있어요.</p>
      </div>
      <div class="field">
        <label for="a-id">아이디</label>
        <input id="a-id" v-model="userId" class="input" autocomplete="username" maxlength="16" autofocus>
      </div>
      <div class="field">
        <label for="a-pw">비밀번호</label>
        <input id="a-pw" v-model="userPw" class="input" type="password" autocomplete="current-password" maxlength="64">
      </div>
      <span v-if="error" class="hint err" role="alert">{{ error }}</span>
      <button class="btn btn-coral btn-block" type="submit" :disabled="busy">{{ busy ? '확인 중…' : '로그인' }}</button>
    </form>
  </div>
</template>
