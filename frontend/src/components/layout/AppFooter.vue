<script setup>
import { computed, inject } from 'vue';
import { routeLocationKey } from 'vue-router';
import MascotDog from '@/components/common/MascotDog.vue';
import { useMascotMotion } from '@/composables/useMascotMotion';

const route = inject(routeLocationKey, null);
const { rest, reduced, toggleRest } = useMascotMotion();
const hideGreeting = computed(() => route && (!route.matched.length || route.meta.hideFooterGreeting));
</script>

<template>
  <footer class="site-footer">
    <div class="wrap">
      <span class="logo">
        <svg class="logo-mark" viewBox="0 0 44 44" width="30" height="30" aria-hidden="true">
          <path d="M16 13V7q0-3 3-3h6q3 0 3 3v6M11 35v5m22-5v5" stroke="var(--navy)" stroke-width="5" fill="none" stroke-linecap="round" />
          <rect x="2" y="10" width="40" height="28" rx="8" fill="var(--case)" />
          <path d="M11 11v26m22-26v26" stroke="var(--case-s)" stroke-width="3" />
          <path d="m24 14 1 6 6 2-6 3-2 7-2-6-7-2 7-3z" fill="var(--go)" />
        </svg>
        뭐하지
      </span>
      <nav aria-label="하단 메뉴">
        <RouterLink to="/notices">공지사항</RouterLink>
        <RouterLink to="/boards">자유게시판</RouterLink>
        <RouterLink to="/qna">QnA</RouterLink>
        <RouterLink to="/terms">이용약관</RouterLink>
        <RouterLink to="/privacy">개인정보 처리방침</RouterLink>
        <a href="https://www.data.go.kr/data/15101578/openapi.do" target="_blank" rel="noopener noreferrer">데이터 출처</a>
      </nav>
      <span class="footer-greeting" :class="{ 'footer-greeting-hidden': hideGreeting }">
        <MascotDog pose="wave" :size="40" />
        뭉치랑 같이 떠나요
      </span>
      <!-- OS 에서 동작 줄이기를 켰으면 이미 멈춰 있어 버튼이 필요 없다 -->
      <button v-if="!reduced" type="button" class="btn btn-sm mascot-rest" @click="toggleRest">
        {{ rest ? '뭉치 다시 놀기' : '뭉치 쉬게 하기' }}
      </button>
      <span>© 2026 뭐하지 · SSAFY Spring PJT</span>
    </div>
  </footer>
</template>

<style scoped>
.footer-greeting {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.footer-greeting-hidden {
  visibility: hidden;
}
</style>
