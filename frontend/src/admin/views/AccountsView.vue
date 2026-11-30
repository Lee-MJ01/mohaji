<script setup>
import { onMounted, reactive, ref } from 'vue';
import { adminApi, adminAuthApi } from '../api/adminApi';
import { handleAdminError, fmtDateTime } from '../utils';
import { useToastStore } from '@/stores/toast';
import EmptyBox from '@/components/common/EmptyBox.vue';

const toast = useToastStore();

const accounts = ref(null);
const error = ref('');

async function load() {
  error.value = '';
  try {
    accounts.value = await adminApi.accounts();
  } catch (e) {
    if (e.status === 401) handleAdminError(e);
    else error.value = e.message;
  }
}
onMounted(load);

// 관리자 추가 : 임시 비밀번호를 정해 새 관리자에게 직접 알려 주고, 첫 로그인 후 바꾸게 한다
const add = reactive({ userId: '', userName: '', email: '', tempPassword: '' });
const addBusy = ref(false);
const addError = ref('');

async function createAccount() {
  addError.value = '';
  if (!add.userId.trim() || !add.userName.trim() || !add.email.trim() || !add.tempPassword) {
    addError.value = '아이디·이름·이메일·임시 비밀번호를 모두 입력해 주세요.';
    return;
  }
  addBusy.value = true;
  try {
    const r = await adminApi.createAccount({
      userId: add.userId.trim(), userName: add.userName.trim(), email: add.email.trim(), tempPassword: add.tempPassword,
    });
    toast.show(`관리자 ${r.userId} 계정을 만들었어요`, 'ok');
    Object.assign(add, { userId: '', userName: '', email: '', tempPassword: '' });
    await load();
  } catch (e) {
    if (e.status === 401) handleAdminError(e);
    else addError.value = e.message;
  } finally {
    addBusy.value = false;
  }
}

// 내 비밀번호 변경
const pw = reactive({ current: '', next: '', again: '' });
const pwBusy = ref(false);
const pwError = ref('');

async function changePassword() {
  pwError.value = '';
  if (!pw.current || !pw.next) { pwError.value = '현재 비밀번호와 새 비밀번호를 입력해 주세요.'; return; }
  if (pw.next !== pw.again) { pwError.value = '새 비밀번호가 서로 달라요.'; return; }
  pwBusy.value = true;
  try {
    await adminAuthApi.changePassword(pw.current, pw.next);
    toast.show('비밀번호를 바꿨어요', 'ok');
    Object.assign(pw, { current: '', next: '', again: '' });
  } catch (e) {
    if (e.status === 401) handleAdminError(e);
    else pwError.value = e.message;
  } finally {
    pwBusy.value = false;
  }
}
</script>

<template>
  <div class="adm-body">
    <div class="page-head"><div><h1 class="title"><span class="hand">함께 일하는 사람들</span>관리자 계정</h1></div></div>
    <p class="adm-notice">첫 로그인 후 비밀번호를 바꿔 주세요. 새 관리자에게는 임시 비밀번호를 직접 알려 주고, 첫 로그인 뒤 바꾸게 해 주세요.</p>

    <section class="panel">
      <div class="panel-head"><h3>관리자 목록</h3></div>
      <EmptyBox v-if="error" em="😢" title="목록을 불러오지 못했어요" :desc="error" />
      <p v-else-if="!accounts" class="muted">불러오는 중…</p>
      <table v-else class="board-table adm-table">
        <thead><tr><th class="writer">아이디</th><th class="writer">이름</th><th>이메일</th><th class="date">만든 날</th><th class="writer">만든 사람</th></tr></thead>
        <tbody>
          <tr v-for="a in accounts" :key="a.userId">
            <td class="writer">{{ a.userId }}</td>
            <td class="writer">{{ a.userName }}</td>
            <td class="ttl">{{ a.email }}</td>
            <td class="date">{{ fmtDateTime(a.joinDate) }}</td>
            <td class="writer">{{ a.createdBy || '-' }}</td>
          </tr>
        </tbody>
      </table>
    </section>

    <div class="adm-grid-2" style="margin-top:20px">
      <form class="panel" style="display:grid;gap:14px;margin-top:0" novalidate @submit.prevent="createAccount">
        <div class="panel-head" style="margin:0"><h3>관리자 추가</h3></div>
        <div class="field"><label for="n-id">아이디</label><input id="n-id" v-model="add.userId" class="input" maxlength="16" autocomplete="off"></div>
        <div class="field"><label for="n-name">이름</label><input id="n-name" v-model="add.userName" class="input" maxlength="20" autocomplete="off"></div>
        <div class="field"><label for="n-email">이메일</label><input id="n-email" v-model="add.email" class="input" type="email" maxlength="60" autocomplete="off"></div>
        <div class="field"><label for="n-pw">임시 비밀번호</label><input id="n-pw" v-model="add.tempPassword" class="input" type="password" maxlength="64" autocomplete="new-password"></div>
        <span v-if="addError" class="hint err" role="alert">{{ addError }}</span>
        <div class="form-actions"><button class="btn btn-coral" type="submit" :disabled="addBusy">추가하기</button></div>
      </form>

      <form class="panel" style="display:grid;gap:14px;margin-top:0" novalidate @submit.prevent="changePassword">
        <div class="panel-head" style="margin:0"><h3>내 비밀번호 변경</h3></div>
        <div class="field"><label for="p-cur">현재 비밀번호</label><input id="p-cur" v-model="pw.current" class="input" type="password" maxlength="64" autocomplete="current-password"></div>
        <div class="field"><label for="p-new">새 비밀번호</label><input id="p-new" v-model="pw.next" class="input" type="password" maxlength="64" autocomplete="new-password"></div>
        <div class="field"><label for="p-again">새 비밀번호 확인</label><input id="p-again" v-model="pw.again" class="input" type="password" maxlength="64" autocomplete="new-password"></div>
        <span v-if="pwError" class="hint err" role="alert">{{ pwError }}</span>
        <div class="form-actions"><button class="btn btn-coral" type="submit" :disabled="pwBusy">바꾸기</button></div>
      </form>
    </div>
  </div>
</template>
