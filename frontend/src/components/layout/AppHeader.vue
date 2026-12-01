<script setup>
import { ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const drawer = ref(false);
const active = (key) => route.meta.nav === key;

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
  <header class="wrap site-header">
    <div class="bar">
      <RouterLink class="logo" to="/" aria-label="EnjoyTrip 홈"><span>Enjoy</span>Trip</RouterLink>
      <nav class="menu" aria-label="주 메뉴">
        <RouterLink to="/attractions" :class="{ active: active('attractions') }">관광지</RouterLink>
        <RouterLink to="/plans" :class="{ active: active('plans') }">여행 계획</RouterLink>
        <RouterLink v-if="auth.isLoggedIn" to="/rooms" :class="{ active: active('rooms') }">여행방</RouterLink>
        <RouterLink to="/hotplaces" :class="{ active: active('hotplaces') }">핫플레이스</RouterLink>
        <div class="dd" :class="{ active: active('community') }">
          <button type="button" aria-haspopup="true">커뮤니티 ▾</button>
          <div class="dd-panel"><div>
            <RouterLink to="/notices">공지사항</RouterLink>
            <RouterLink to="/boards">자유게시판</RouterLink>
            <RouterLink to="/qna">QnA</RouterLink>
            <RouterLink to="/news">여행 뉴스</RouterLink>
          </div></div>
        </div>
        <RouterLink to="/chargers" :class="{ active: active('chargers') }">충전소</RouterLink>
        <RouterLink to="/ai" :class="{ active: active('ai') }">AI 도우미</RouterLink>
      </nav>
      <div class="user">
        <template v-if="!auth.isLoggedIn">
          <RouterLink class="btn btn-sm" to="/members/login">로그인</RouterLink>
          <RouterLink class="btn btn-sm btn-coral" to="/members/join">회원가입</RouterLink>
        </template>
        <template v-else>
          <span class="hello"><b>{{ auth.user.userName }}</b> 님</span>
          <RouterLink class="btn btn-sm" to="/members/mypage">내 정보</RouterLink>
          <a class="btn btn-sm btn-coral" href="#" @click.prevent="logout">로그아웃</a>
        </template>
        <button class="menu-toggle" type="button" aria-label="메뉴 열기" @click="drawer = true">☰</button>
      </div>
    </div>
    <div class="drawer" :class="{ open: drawer }" @click.self="drawer = false">
      <nav aria-label="모바일 메뉴">
        <RouterLink to="/attractions">관광지</RouterLink>
        <RouterLink to="/plans">여행 계획</RouterLink>
        <RouterLink v-if="auth.isLoggedIn" to="/rooms">여행방</RouterLink>
        <RouterLink to="/hotplaces">핫플레이스</RouterLink>
        <RouterLink to="/notices">공지사항</RouterLink>
        <RouterLink to="/boards">자유게시판</RouterLink>
        <RouterLink to="/qna">QnA</RouterLink>
        <RouterLink to="/news">여행 뉴스</RouterLink>
        <RouterLink to="/chargers">충전소</RouterLink>
        <RouterLink to="/ai">AI 도우미</RouterLink>
        <template v-if="auth.isLoggedIn">
          <RouterLink to="/members/mypage">내 정보</RouterLink>
          <a href="#" @click.prevent="logout">로그아웃</a>
        </template>
        <template v-else>
          <RouterLink to="/members/login">로그인</RouterLink>
          <RouterLink to="/members/join">회원가입</RouterLink>
        </template>
      </nav>
    </div>
  </header>
</template>
