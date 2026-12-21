<script setup>
import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import { safeRedirect } from '@/router';
import { isPlanCopyPath } from '@/utils/planCopy';
import MascotDog from '@/components/common/MascotDog.vue';

const route = useRoute();
const redirectNotice = computed(() => {
  const target = safeRedirect(route.query.redirect);
  if (target.startsWith('/rooms/join/')) return '여행방 초대를 받았어요. 로그인하거나 가입하면 바로 들어가요.';
  if (target === '/rooms' || target.startsWith('/rooms/')) return '로그인하면 친구와 함께 장소를 찜하고 투표로 일정을 짤 수 있어요.';
  if (target === '/ai') return '로그인하면 지금까지 나눈 대화와 일정이 그대로 남아요.';
  if (isPlanCopyPath(target)) return '로그인하면 이 계획을 바로 내 계획으로 만들어 드려요.';
  if (target.startsWith('/plans/new')) return '로그인하면 작성 중인 계획이 자동으로 저장돼요.';
  return '';
});
const router = useRouter();
const auth = useAuthStore();

// 아이디 저장은 아이디 문자열만 localStorage 에 둔다 (비밀번호·토큰은 저장하지 않는다)
const SAVED_KEY = 'savedUserId';
const form = reactive({ userId: '', userPw: '', remember: false });
const msg = ref('');
const busy = ref(false);
const pwInput = ref(null);

onMounted(() => {
  try {
    const saved = localStorage.getItem(SAVED_KEY);
    if (saved) { form.userId = saved; form.remember = true; pwInput.value?.focus(); }
  } catch { /* 저장소를 못 쓰는 환경 */ }
});

async function submit() {
  msg.value = '';
  if (!form.userId.trim() || !form.userPw) { msg.value = '아이디와 비밀번호를 입력해 주세요.'; return; }
  busy.value = true;
  try {
    await auth.login(form.userId.trim(), form.userPw);
    try {
      if (form.remember) localStorage.setItem(SAVED_KEY, form.userId.trim());
      else localStorage.removeItem(SAVED_KEY);
    } catch { /* 무시 */ }
    router.replace(safeRedirect(route.query.redirect));
  } catch (e) {
    msg.value = e.message;
    form.userPw = '';
    busy.value = false;
  }
}
</script>

<template>
  <main class="wrap auth-page">
    <div class="auth-card">
      <MascotDog class="auth-mascot" pose="peek" :size="96" />
      <h1>다시 만나서 <span class="mark">반가워요</span></h1>
      <p class="desc">뭐하지 계정으로 로그인해 주세요.</p>
      <p v-if="redirectNotice" class="desc">{{ redirectNotice }}</p>
      <form class="auth-form" novalidate @submit.prevent="submit">
        <div class="field">
          <label for="userId">아이디</label>
          <input id="userId" v-model="form.userId" class="input" autocomplete="username" maxlength="20" required autofocus>
        </div>
        <div class="field">
          <label for="userPw">비밀번호</label>
          <input id="userPw" ref="pwInput" v-model="form.userPw" class="input" type="password" autocomplete="current-password" required>
          <span class="hint err">{{ msg }}</span>
        </div>
        <label class="check"><input name="remember-id" v-model="form.remember" type="checkbox"> 아이디 저장</label>
        <button class="btn btn-coral btn-lg btn-block" type="submit" :disabled="busy">로그인</button>
        <div class="auth-links">
          <RouterLink to="/members/find-id">아이디 찾기</RouterLink>
          <RouterLink to="/members/find-pw">비밀번호 찾기</RouterLink>
          <RouterLink :to="{ name: 'join', query: route.query.redirect ? { redirect: route.query.redirect } : {} }">회원가입</RouterLink>
        </div>
      </form>
    </div>
  </main>
</template>

<style scoped>
.auth-page { padding-top: 76px; }
.auth-card { position: relative; }
.auth-mascot {
  position: absolute;
  inset-inline-end: 20px;
  bottom: calc(100% - 1px);
}
</style>
