<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { membersApi } from '@/api/members';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { handleApiError } from '@/utils/apiError';
import { fmtDate } from '@/utils/format';
import MascotStroll from '@/components/common/MascotStroll.vue';

const router = useRouter();
const auth = useAuthStore();
const confirm = useConfirmStore();

const member = ref(null);
const stats = ref(null);

const region = computed(() => [member.value?.sidoName, member.value?.gugunName].filter(Boolean).join(' ') || '선택하지 않음');
const joined = computed(() => (member.value?.joinDate ? fmtDate(member.value.joinDate) : '-'));
const rows = computed(() => !member.value ? [] : [
  ['아이디', member.value.userId], ['이름', member.value.userName],
  ['이메일', `${member.value.emailId}@${member.value.emailDomain}`],
  ['관심 지역', region.value], ['가입일', joined.value],
]);

onMounted(async () => {
  try {
    member.value = await membersApi.me();
    membersApi.stats().then((c) => { stats.value = c; }).catch(() => {});
  } catch (e) {
    handleApiError(e);
  }
});

async function withdraw() {
  const ok = await confirm.ask({
    title: '정말 탈퇴할까요?', message: '회원 정보가 모두 삭제되고 되돌릴 수 없어요.', okText: '탈퇴하기', danger: true,
  });
  if (!ok) return;
  try {
    await membersApi.withdraw();
    try { localStorage.removeItem('savedUserId'); } catch { /* 무시 */ }
    await auth.completeWithdraw();
    router.push('/');
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <main id="mypage" class="wrap">
    <div class="page-head"><div><h1 class="title"><span class="hand">나의 여행 여권</span>내 정보</h1></div>
      <MascotStroll page="mypage" :lines="['여권 챙겼어?', '멍! 반가워', '오늘도 좋은 날이야']" />
    </div>
    <div class="profile">
      <div class="id-card">
        <span class="avatar">{{ member ? (member.userName || '?').charAt(0) : '·' }}</span>
        <b style="font-size:20px;color:var(--ink)">{{ member?.userName }}&nbsp;</b>
        <p class="muted">{{ member ? `${member.userId} · ${joined} 가입` : '' }}</p>
        <div style="display:flex;gap:6px;justify-content:center;margin-top:12px;flex-wrap:wrap">
          <template v-if="stats">
            <RouterLink class="tag" to="/plans">계획 {{ stats.plans }}</RouterLink>
            <RouterLink class="tag" to="/bookmarks">🔖 내 찜 폴더</RouterLink>
            <RouterLink class="tag forest" :to="{ path: '/hotplaces', query: { mine: '1' } }">내 핫플 {{ stats.hotplaces }}</RouterLink>
            <RouterLink class="tag sky" :to="{ path: '/boards', query: { mine: '1' } }">내 글 {{ stats.boards }}</RouterLink>
            <RouterLink class="tag coral" to="/friends">친구</RouterLink>
            <RouterLink class="tag plain" to="/taste">🎯 여행 취향</RouterLink>
          </template>
        </div>
      </div>
      <div>
        <div class="panel">
          <div class="panel-head"><h3>기본 정보</h3><RouterLink class="btn btn-sm" to="/members/modify">수정</RouterLink></div>
          <dl class="kv">
            <template v-for="[k, v] in rows" :key="k"><dt>{{ k }}</dt><dd>{{ v }}</dd></template>
          </dl>
        </div>
        <div class="panel" style="border-color:var(--risk)">
          <div class="panel-head"><h3 style="color:var(--danger)">회원 탈퇴</h3>
            <button class="btn btn-danger btn-sm" type="button" @click="withdraw">탈퇴하기</button></div>
          <p class="muted">계획·핫플·게시글이 모두 삭제되고 되돌릴 수 없어요.</p>
        </div>
      </div>
    </div>
  </main>
</template>
