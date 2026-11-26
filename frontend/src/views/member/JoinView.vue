<script setup>
import { reactive, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { membersApi } from '@/api/members';
import { useToastStore } from '@/stores/toast';
import { useDebounce } from '@/composables/useDebounce';
import { validEmail, validPassword, ID_RULE } from '@/utils/validate';
import RegionSelect from '@/components/common/RegionSelect.vue';
import EmailInput from '@/components/common/EmailInput.vue';

const router = useRouter();
const toast = useToastStore();

const form = reactive({
  userId: '', userPw: '', userPw2: '', userName: '', emailId: '', emailDomain: '', sidoCode: '', gugunCode: '',
});
const idHint = ref({ cls: 'hint', text: '' });
const pwHint = ref({ cls: 'hint', text: '' });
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
watch(() => form.userPw2, checkPw);

async function submit() {
  if (checkedId !== form.userId.trim()) { toast.show('아이디 중복 확인이 필요해요.', 'err'); return; }
  if (!checkPw()) return;
  if (!form.userName.trim()) { toast.show('이름을 입력해 주세요.', 'err'); return; }
  if (!validEmail(form.emailId.trim(), form.emailDomain.trim())) { toast.show('이메일을 올바르게 입력해 주세요.', 'err'); return; }
  busy.value = true;
  try {
    await membersApi.join({
      userId: form.userId.trim(), userPw: form.userPw, userName: form.userName.trim(),
      emailId: form.emailId.trim(), emailDomain: form.emailDomain.trim(),
      sidoCode: form.sidoCode ? Number(form.sidoCode) : null,
      gugunCode: form.gugunCode ? Number(form.gugunCode) : null,
    });
    toast.show('가입을 환영해요! 로그인해 주세요.');
    setTimeout(() => router.push('/members/login'), 700);
  } catch (e) {
    toast.show(e.message, 'err');
    busy.value = false;
  }
}
</script>

<template>
  <main class="wrap auth-page">
    <div class="auth-card" style="width:min(560px,100%)">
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
            <input id="userPw" v-model="form.userPw" class="input" type="password" placeholder="8자 이상" autocomplete="new-password" required>
          </div>
          <div class="field">
            <label for="userPw2">비밀번호 확인<span class="req">*</span></label>
            <input id="userPw2" v-model="form.userPw2" class="input" type="password" autocomplete="new-password" required>
          </div>
          <span class="full" :class="pwHint.cls">{{ pwHint.text }}</span>
          <div class="field full">
            <label for="userName">이름<span class="req">*</span></label>
            <input id="userName" v-model="form.userName" class="input" maxlength="30" required>
          </div>
          <div class="field full">
            <label>이메일<span class="req">*</span></label>
            <EmailInput v-model:email-id="form.emailId" v-model:email-domain="form.emailDomain" />
          </div>
          <div class="field full">
            <label>관심 지역 <small class="muted">(선택)</small></label>
            <RegionSelect v-model:sido="form.sidoCode" v-model:gugun="form.gugunCode" />
          </div>
        </div>
        <button class="btn btn-coral btn-lg btn-block" type="submit" :disabled="busy">가입하기</button>
        <div class="auth-links">이미 계정이 있나요? <RouterLink to="/members/login"><b>로그인</b></RouterLink></div>
      </form>
    </div>
  </main>
</template>
