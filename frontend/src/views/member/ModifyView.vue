<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { membersApi } from '@/api/members';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import { validEmail, validPassword } from '@/utils/validate';
import RegionSelect from '@/components/common/RegionSelect.vue';
import EmailInput from '@/components/common/EmailInput.vue';

const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const form = reactive({
  userId: '', userName: '', emailId: '', emailDomain: '', sidoCode: '', gugunCode: '', userPw: '', userPw2: '', currentPw: '',
});
const pwHint = ref({ cls: 'hint', text: '' });
const ready = ref(false); // 기존 값을 채운 뒤에 지역 셀렉트를 그린다 (초기 선택 유지)
const busy = ref(false);
const savedEmail = ref('');
const emailOf = (id, domain) => `${id.trim()}@${domain.trim().toLowerCase()}`;
// 이메일이나 비밀번호를 바꿀 때만 현재 비밀번호를 묻는다
const needsCurrentPw = computed(() => ready.value
  && (!!form.userPw || emailOf(form.emailId, form.emailDomain) !== savedEmail.value));

onMounted(async () => {
  try {
    const m = await membersApi.me();
    Object.assign(form, {
      userId: m.userId, userName: m.userName, emailId: m.emailId, emailDomain: m.emailDomain,
      sidoCode: m.sidoCode ?? '', gugunCode: m.gugunCode ?? '',
    });
    savedEmail.value = emailOf(m.emailId, m.emailDomain);
    ready.value = true;
  } catch (e) {
    handleApiError(e);
  }
});

function checkPw() {
  const r = validPassword(form.userPw, form.userPw2, false);
  pwHint.value = r.message ? { cls: r.ok ? 'hint ok' : 'hint err', text: r.message } : { cls: 'hint', text: '' };
  return r.ok;
}
watch(() => form.userPw2, checkPw);

async function submit() {
  if (!form.userName.trim()) { toast.show('이름을 입력해 주세요.', 'err'); return; }
  if (!validEmail(form.emailId.trim(), form.emailDomain.trim())) { toast.show('이메일을 올바르게 입력해 주세요.', 'err'); return; }
  if (!checkPw()) return;
  if (needsCurrentPw.value && !form.currentPw) { toast.show('현재 비밀번호를 입력해 주세요.', 'err'); return; }
  busy.value = true;
  try {
    await membersApi.update({
      userName: form.userName.trim(), emailId: form.emailId.trim(), emailDomain: form.emailDomain.trim(),
      sidoCode: form.sidoCode ? Number(form.sidoCode) : null,
      gugunCode: form.gugunCode ? Number(form.gugunCode) : null,
      userPw: form.userPw || null,
      currentPw: needsCurrentPw.value ? form.currentPw : null,
    });
    await auth.refresh();
    toast.show('정보를 저장했어요.');
    setTimeout(() => router.push('/members/mypage'), 600);
  } catch (e) {
    toast.show(e.message, 'err');
    busy.value = false;
  }
}
</script>

<template>
  <main class="wrap auth-page">
    <div class="auth-card" style="width:min(560px,100%)">
      <h1>내 정보 <span class="mark">수정</span></h1>
      <p class="desc">바꿀 항목만 고치고 저장하세요.</p>
      <form class="auth-form" novalidate @submit.prevent="submit">
        <div class="form-grid">
          <div class="field full">
            <label for="userId">아이디</label>
            <input id="userId" :value="form.userId" class="input" readonly>
          </div>
          <div class="field full">
            <label for="userName">이름</label>
            <input id="userName" v-model="form.userName" class="input" maxlength="30" required>
          </div>
          <div class="field full">
            <label>이메일</label>
            <EmailInput v-model:email-id="form.emailId" v-model:email-domain="form.emailDomain" />
          </div>
          <div class="field full">
            <label>관심 지역 <small class="muted">(선택)</small></label>
            <RegionSelect v-if="ready" v-model:sido="form.sidoCode" v-model:gugun="form.gugunCode" />
          </div>
          <div class="field">
            <label for="userPw">새 비밀번호 <small class="muted">(바꿀 때만)</small></label>
            <input id="userPw" v-model="form.userPw" class="input" type="password" placeholder="8자 이상" autocomplete="new-password">
          </div>
          <div class="field">
            <label for="userPw2">새 비밀번호 확인</label>
            <input id="userPw2" v-model="form.userPw2" class="input" type="password" autocomplete="new-password">
          </div>
          <div v-if="needsCurrentPw" class="field full">
            <label for="currentPw">현재 비밀번호 <small class="muted">(이메일·비밀번호를 바꿀 때)</small></label>
            <input id="currentPw" v-model="form.currentPw" class="input" type="password" required autocomplete="current-password" placeholder="지금 쓰는 비밀번호">
          </div>
          <span class="full" :class="pwHint.cls">{{ pwHint.text }}</span>
        </div>
        <div class="form-actions">
          <RouterLink class="btn btn-ghost" to="/members/mypage">취소</RouterLink>
          <button class="btn btn-coral" type="submit" :disabled="busy">저장하기</button>
        </div>
      </form>
    </div>
  </main>
</template>
