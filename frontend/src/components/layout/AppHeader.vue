<script setup>
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import NotificationBell from '@/components/layout/NotificationBell.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const drawer = ref(false);
const active = (key) => route.meta.nav === key;
const MORE = [
  { to: '/taste', label: '여행 취향 테스트' },
  { to: '/hotplaces', label: '핫플레이스' },
  { to: '/news', label: '여행 뉴스' },
  { to: '/chargers', label: '충전소' },
  { to: '/notices', label: '공지사항' },
  { to: '/boards', label: '자유게시판' },
  { to: '/qna', label: 'QnA' },
];
const MORE_ITEMS = computed(() => (
  auth.isLoggedIn
    ? MORE
    : [{ to: '/rooms', label: '함께 짜는 여행방' }, ...MORE]
));
const moreActive = computed(() => ['hotplaces', 'chargers', 'community'].includes(route.meta.nav));
const authQuery = computed(() => {
  const redirect = ['login', 'join', 'find-id', 'find-pw'].includes(route.name)
    ? route.query.redirect
    : route.fullPath;
  return redirect ? { redirect } : {};
});

// 화면을 옮기면 모바일 메뉴를 닫는다
watch(() => route.fullPath, () => { drawer.value = false; });

async function logout() {
  try {
    await auth.logout();
  } catch (e) {
    toast.show(e.message, 'err');
  }
  router.push('/');
}
</script>

<template>
  <header class="site-header">
    <div class="wrap bar">
      <RouterLink class="logo" to="/" aria-label="뭐하지 홈">
        <svg class="logo-mark" viewBox="0 0 44 44" width="39" height="40" aria-hidden="true">
          <path d="M16 13V7q0-3 3-3h6q3 0 3 3v6M11 35v5m22-5v5" stroke="var(--navy)" stroke-width="5" fill="none" stroke-linecap="round" />
          <rect x="2" y="10" width="40" height="28" rx="8" fill="var(--case)" />
          <path d="M11 11v26m22-26v26" stroke="var(--case-s)" stroke-width="3" />
          <path d="m24 14 1 6 6 2-6 3-2 7-2-6-7-2 7-3z" fill="var(--go)" />
        </svg>
        뭐하지
      </RouterLink>
      <nav class="menu" aria-label="주 메뉴">
        <RouterLink :to="auth.isLoggedIn ? '/plans' : '/plans/new'" :class="{ active: active('plans') }">여행 계획</RouterLink>
        <RouterLink v-if="auth.isLoggedIn" to="/rooms" :class="{ active: active('rooms') }">여행방</RouterLink>
        <RouterLink to="/attractions" :class="{ active: active('attractions') }">여행지 찾기</RouterLink>
        <RouterLink to="/ai" :class="{ active: active('ai') }">AI 도우미</RouterLink>
        <div class="dd" :class="{ active: moreActive }">
          <button type="button" aria-haspopup="true">더보기 ▾</button>
          <div class="dd-panel"><div>
            <RouterLink v-for="m in MORE_ITEMS" :key="m.to" :to="m.to">{{ m.label }}</RouterLink>
          </div></div>
        </div>
      </nav>
      <div class="user">
        <template v-if="!auth.isLoggedIn">
          <RouterLink class="btn btn-sm btn-ghost" :to="{ name: 'login', query: authQuery }">로그인</RouterLink>
          <RouterLink class="btn btn-sm btn-coral user-desktop-only" :to="{ name: 'join', query: authQuery }">회원가입</RouterLink>
        </template>
        <template v-else>
          <span class="hello"><b>{{ auth.user.userName }}</b> 님</span>
          <NotificationBell />
          <RouterLink class="btn btn-sm" to="/members/mypage">내 정보</RouterLink>
          <a class="btn btn-sm btn-ghost user-desktop-only" href="#" @click.prevent="logout">로그아웃</a>
        </template>
        <button class="menu-toggle" type="button" aria-label="메뉴 열기" @click="drawer = true">☰</button>
      </div>
    </div>
    <div class="drawer" :class="{ open: drawer }" @click.self="drawer = false">
      <nav aria-label="모바일 메뉴">
        <RouterLink :to="auth.isLoggedIn ? '/plans' : '/plans/new'">여행 계획</RouterLink>
        <RouterLink v-if="auth.isLoggedIn" to="/rooms">여행방</RouterLink>
        <RouterLink to="/attractions">여행지 찾기</RouterLink>
        <RouterLink to="/ai">AI 도우미</RouterLink>
        <small class="drawer-label">더보기</small>
        <RouterLink v-for="m in MORE_ITEMS" :key="m.to" :to="m.to">{{ m.label }}</RouterLink>
        <template v-if="auth.isLoggedIn">
          <RouterLink to="/bookmarks">🔖 내 찜 폴더</RouterLink>
          <RouterLink to="/friends">친구</RouterLink>
          <RouterLink to="/members/mypage">내 정보</RouterLink>
          <a href="#" @click.prevent="logout">로그아웃</a>
        </template>
        <template v-else>
          <RouterLink :to="{ name: 'login', query: authQuery }">로그인</RouterLink>
          <RouterLink :to="{ name: 'join', query: authQuery }">회원가입</RouterLink>
        </template>
      </nav>
    </div>
  </header>
</template>

<style scoped>
.drawer-label { display: block; padding: 10px 12px 2px; font-size: 12px; font-weight: 700; color: var(--muted); }
</style>
