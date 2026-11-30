<script setup>
import { useRoute, useRouter } from 'vue-router';
import { useAdminAuthStore } from '../stores/adminAuth';
import { useToastStore } from '@/stores/toast';

const auth = useAdminAuthStore();
const route = useRoute();
const router = useRouter();
const toast = useToastStore();

const MENU = [
  { to: '/', label: '대시보드', key: 'dashboard', exact: true },
  { to: '/notices', label: '공지 관리', key: 'notice' },
  { to: '/qna', label: 'QnA 답변', key: 'qna' },
  { to: '/contents', label: '콘텐츠 관리', key: 'contents' },
  { to: '/attractions', label: '관광지 관리', key: 'attraction' },
  { to: '/news', label: '뉴스 수집', key: 'news' },
  { to: '/accounts', label: '관리자 계정', key: 'accounts' },
];
const on = (m) => String(route.name || '').startsWith(m.key);

async function logout() {
  try {
    await auth.logout();
  } catch (e) {
    toast.show(e.message, 'err');
  }
  router.replace({ name: 'login' });
}
</script>

<template>
  <div class="adm">
    <aside class="adm-side">
      <RouterLink to="/" class="adm-brand"><span>관리실</span><b>EnjoyTrip 관리</b></RouterLink>
      <nav class="adm-menu" aria-label="관리자 메뉴">
        <RouterLink v-for="m in MENU" :key="m.key" :to="m.to" :class="{ active: on(m) }">{{ m.label }}</RouterLink>
      </nav>
      <div class="adm-user">
        <small><b style="color:var(--ink)">{{ auth.user?.userName }}</b> 님 ({{ auth.user?.userId }})</small>
        <button class="btn btn-sm" type="button" @click="logout">로그아웃</button>
      </div>
    </aside>
    <div class="adm-main">
      <RouterView />
    </div>
  </div>
</template>
