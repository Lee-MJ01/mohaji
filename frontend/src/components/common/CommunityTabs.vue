<script setup>
// 커뮤니티 스티커 탭 (공지·자유게시판·QnA·뉴스) — active 는 현재 라우트 이름 앞부분으로 판단
import { useRoute } from 'vue-router';

const route = useRoute();
const tabs = [
  { to: '/notices', label: '📢 공지사항', key: 'notice' },
  { to: '/boards', label: '💬 자유게시판', key: 'board' },
  { to: '/qna', label: '❓ QnA', key: 'qna' },
  { to: '/news', label: '📰 여행 뉴스', key: 'news' },
];
const on = (key) => String(route.name || '').startsWith(key);
</script>

<template>
  <div class="stickers" style="margin-bottom:18px">
    <RouterLink v-for="t in tabs" :key="t.key" class="sticker" :class="{ on: on(t.key) }" :to="t.to">{{ t.label }}</RouterLink>
  </div>
</template>
