<script setup>
import { reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { membersApi } from '@/api/members';
import { safeRedirect } from '@/router';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { useDebounce } from '@/composables/useDebounce';
import { validEmail, validPassword, ID_RULE } from '@/utils/validate';
import RegionSelect from '@/components/common/RegionSelect.vue';
import EmailInput from '@/components/common/EmailInput.vue';
import MascotDog from '@/components/common/MascotDog.vue';

const router = useRouter();
const route = useRoute();
const auth = useAuthStore();
const toast = useToastStore();

const form = reactive({
  userId: '', userPw: '', userPw2: '', userName: '', emailId: '', emailDomain: '', sidoCode: '', gugunCode: '', agreedTerms: false,
});
const idHint = ref({ cls: 'hint', text: '' });
const pwHint = ref({ cls: 'hint', text: '' });
const termsErr = ref('');
const busy = ref(false);
let checkedId = null; // 중복 확인을 통과한 아이디

const checkId = useDebounce(async (id) => {
  try {
    const res = await membersApi.exists(id);
    if (form.userId.trim() !== id) return; // 그 사이 입력이 바뀜
    if (res.exists) idHint.value = { cls: 'hint err', text: '이미 사용 중인 아이디예요.' };
    else { idHint.value = { cls: 'hint ok', text: '사용할 수 있는 아이디예요.' }; checkedId = id; }
  } catch (e) {
    idHint.value = { cls: 'hint err', text: e.message };
  }
}, 350);

watch(() => form.userId, (v) => {
  const id = v.trim();
  checkedId = null;
  checkId.cancel();
  if (!ID_RULE.test(id)) { idHint.value = { cls: 'hint err', text: '영문 소문자와 숫자로 4~20자를 입력해 주세요.' }; return; }
  idHint.value = { cls: 'hint', text: '확인 중…' };
  checkId(id);
});

function checkPw() {
  const r = validPassword(form.userPw, form.userPw2, true);
  pwHint.value = r.message ? { cls: r.ok ? 'hint ok' : 'hint err', text: r.message } : { cls: 'hint', text: '' };
  return r.ok;
}
watch(() => [form.userPw, form.userPw2], () => {
  if (!form.userPw && !form.userPw2) { pwHint.value = { cls: 'hint', text: '' }; return; }
  if (form.userPw.length < 8) { pwHint.value = { cls: 'hint err', text: '비밀번호는 8자 이상이어야 해요.' }; return; }
  if (form.userPw2) checkPw();
  else pwHint.value = { cls: 'hint ok', text: '사용할 수 있는 길이예요. 확인 칸에도 한 번 더 입력해 주세요.' };
});

watch(() => form.agreedTerms, (v) => {
  if (v) termsErr.value = '';
});

async function submit() {
  if (busy.value) return;
  const userId = form.userId.trim();
  if (checkedId !== userId) { toast.show('아이디 중복 확인이 필요해요.', 'err'); return; }
  if (!checkPw()) return;
  if (!form.userName.trim()) { toast.show('이름을 입력해 주세요.', 'err'); return; }
  if (!validEmail(form.emailId.trim(), form.emailDomain.trim())) { toast.show('이메일을 올바르게 입력해 주세요.', 'err'); return; }
  if (!form.agreedTerms) {
    termsErr.value = '이용약관과 개인정보 처리방침에 동의해 주세요.';
    toast.show(termsErr.value, 'err');
    return;
  }
  const userPw = form.userPw;
  const redirect = route.query.redirect;
  busy.value = true;
  try {
    await membersApi.join({
      userId, userPw, userName: form.userName.trim(),
      emailId: form.emailId.trim(), emailDomain: form.emailDomain.trim(),
      sidoCode: form.sidoCode ? Number(form.sidoCode) : null,
      gugunCode: form.gugunCode ? Number(form.gugunCode) : null,
      agreedTerms: form.agreedTerms,
    });
  } catch (e) {
    toast.show(e.message, 'err');
    busy.value = false;
    return;
  }
  try {
    await auth.login(userId, userPw);
  } catch {
    toast.show('가입을 환영해요! 로그인해 주세요.');
    await router.push({ name: 'login', query: redirect ? { redirect } : {} });
    return;
  }
  toast.show('가입을 환영해요! 하던 곳으로 이어서 갈게요 🎉');
  await router.replace(safeRedirect(redirect));
}
</script>

<template>
  <main class="wrap auth-page">
    <div class="auth-card" style="width:min(560px,100%)">
      <MascotDog class="auth-mascot" pose="peek" :size="96" />
      <h1>함께 <span class="mark">떠나 볼까요?</span></h1>
      <p class="desc">몇 가지만 입력하면 바로 시작할 수 있어요.</p>
      <form class="auth-form" novalidate @submit.prevent="submit">
        <div class="form-grid">
          <div class="field full">
            <label for="userId">아이디<span class="req">*</span></label>
            <input id="userId" v-model="form.userId" class="input" placeholder="영문 소문자·숫자 4~20자" maxlength="20" autocomplete="username" required>
            <span :class="idHint.cls">{{ idHint.text }}</span>
          </div>
          <div class="field">
            <label for="userPw">비밀번호<span class="req">*</span></label>
            <input id="userPw" v-model="form.userPw" class="input" type="password" placeholder="8자 이상" autocomplete="new-password" aria-describedby="join-pw-rule" required>
            <small id="join-pw-rule" class="hint">비밀번호는 8자 이상으로 입력해 주세요.</small>
          </div>
          <div class="field">
            <label for="userPw2">비밀번호 확인<span class="req">*</span></label>
            <input id="userPw2" v-model="form.userPw2" class="input" type="password" autocomplete="new-password" required>
          </div>
          <span class="full" :class="pwHint.cls">{{ pwHint.text }}</span>
          <div class="field full">
            <label for="userName">이름<span class="req">*</span></label>
            <input id="userName" v-model="form.userName" class="input" maxlength="30" autocomplete="name" required>
          </div>
          <div class="field full">
            <span id="join-email-label" class="label">이메일<span class="req">*</span></span>
            <EmailInput v-model:email-id="form.emailId" v-model:email-domain="form.emailDomain" role="group" aria-labelledby="join-email-label" />
          </div>
          <div class="field full">
            <span id="join-region-label" class="label">관심 지역 <small class="muted">(선택)</small></span>
            <RegionSelect v-model:sido="form.sidoCode" v-model:gugun="form.gugunCode" role="group" aria-labelledby="join-region-label" />
          </div>
          <div class="field full">
            <div class="agree-row">
              <input
                id="agreedTerms"
                v-model="form.agreedTerms"
                name="agreedTerms"
                type="checkbox"
                required
                :aria-invalid="Boolean(termsErr)"
                :aria-describedby="termsErr ? 'join-terms-err' : undefined"
              >
              <label for="agreedTerms">
                <RouterLink class="agree-link" to="/terms" target="_blank" rel="noopener noreferrer">이용약관</RouterLink>과
                <RouterLink class="agree-link" to="/privacy" target="_blank" rel="noopener noreferrer">개인정보 처리방침</RouterLink>에 동의해요<span class="req">*</span>
              </label>
            </div>
            <span v-if="termsErr" id="join-terms-err" class="hint err" role="alert">{{ termsErr }}</span>
          </div>
        </div>
        <button class="btn btn-coral btn-lg btn-block" type="submit" :disabled="busy">가입하기</button>
        <div class="auth-links">이미 계정이 있나요? <RouterLink :to="{ name: 'login', query: route.query.redirect ? { redirect: route.query.redirect } : {} }"><b>로그인</b></RouterLink></div>
      </form>
    </div>
  </main>
</template>

<style scoped>
.auth-page { padding-top: 76px; }
.auth-card { position: relative; }
.agree-row { display: flex; align-items: flex-start; gap: 8px; font-weight: 600; font-size: 14px; color: var(--navy); }
.agree-row input { width: 18px; height: 18px; margin-top: 3px; flex: none; accent-color: var(--coral); cursor: pointer; }
.agree-row label { cursor: pointer; line-height: 1.5; }
.agree-link { color: var(--case); text-decoration: underline; text-underline-offset: 3px; }
</style>
