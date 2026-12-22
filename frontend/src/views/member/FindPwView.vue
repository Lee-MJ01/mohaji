<script setup>
import { useAuthStore } from '@/stores/auth';

const auth = useAuthStore();
</script>

<template>
  <main class="wrap auth-page">
    <div class="auth-card">
      <h1><span class="mark">비밀번호</span> 찾기</h1>
      <p class="desc">지금은 비밀번호 찾기 기능을 제공하지 않아요.</p>

      <div class="auth-form">
        <div class="result-box notice-box">
          <h2>왜 제공하지 않나요?</h2>
          <p>이메일 인증 기능이 없어서, 이름과 이메일만 알면 다른 사람이 비밀번호를 바꿀 수 있기 때문이에요.</p>
        </div>

        <div class="result-box notice-box">
          <h2>지금 할 수 있는 일</h2>
          <ul>
            <li>
              로그인한 상태라면
              <RouterLink class="inline-link" to="/members/modify">마이페이지(내 정보 수정)</RouterLink>에서
              비밀번호를 바꿀 수 있어요.
            </li>
            <li>
              비밀번호가 기억나지 않으면
              <RouterLink class="inline-link" to="/members/join">새로 가입</RouterLink>해
              이용해 주세요.
            </li>
          </ul>
        </div>

        <RouterLink v-if="auth.isLoggedIn" class="btn btn-coral btn-lg btn-block" to="/members/modify">
          내 정보 수정으로 가기
        </RouterLink>
        <RouterLink v-else class="btn btn-coral btn-lg btn-block" to="/members/join">
          새로 가입하기
        </RouterLink>

        <div class="auth-links">
          <RouterLink to="/members/login">로그인</RouterLink>
          <RouterLink to="/members/find-id">아이디 찾기</RouterLink>
        </div>
      </div>
    </div>
  </main>
</template>

<style scoped>
.notice-box { display: grid; gap: 6px; font-size: 14px; line-height: 1.65; }
.notice-box h2 { font-size: 15px; font-weight: 800; color: var(--navy); }
.notice-box ul { margin: 0; padding-left: 18px; display: grid; gap: 4px; }
.inline-link { color: var(--case); font-weight: 700; text-decoration: underline; text-underline-offset: 3px; }
</style>
