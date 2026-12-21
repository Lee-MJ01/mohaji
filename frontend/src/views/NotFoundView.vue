<script setup>
import { useRouter } from 'vue-router';
import MascotDog from '@/components/common/MascotDog.vue';

const router = useRouter();
</script>

<template>
  <main class="wrap error-page">
    <div class="empty">
      <MascotDog pose="lost" :size="144" />
      <span class="hand big-code">404</span>
      <b>뭉치도 길을 잃었어요</b>
      <p>찾으시는 페이지가 없거나 주소가 바뀌었어요.</p>
      <div style="display:flex;gap:8px;justify-content:center">
        <button type="button" class="btn" @click="router.back()">이전으로</button>
        <RouterLink class="btn btn-coral" to="/">홈으로</RouterLink>
      </div>
    </div>
  </main>
</template>
