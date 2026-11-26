<script setup>
import { useRouter } from 'vue-router';

const router = useRouter();
</script>

<template>
  <main class="wrap error-page">
    <div class="empty">
      <span class="em">🧭</span>
      <span class="hand big-code">404</span>
      <b>길을 잃었어요</b>
      <p>찾으시는 페이지가 없거나 주소가 바뀌었어요.</p>
      <div style="display:flex;gap:8px;justify-content:center">
        <button type="button" class="btn" @click="router.back()">이전으로</button>
        <RouterLink class="btn btn-coral" to="/">홈으로</RouterLink>
      </div>
    </div>
  </main>
</template>
