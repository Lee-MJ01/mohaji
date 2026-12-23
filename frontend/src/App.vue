<script setup>
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import AppHeader from '@/components/layout/AppHeader.vue';
import AppFooter from '@/components/layout/AppFooter.vue';
import ToastHost from '@/components/common/ToastHost.vue';
import ConfirmModal from '@/components/common/ConfirmModal.vue';
import PlanPickerModal from '@/components/common/PlanPickerModal.vue';
import BookmarkPickerModal from '@/components/common/BookmarkPickerModal.vue';

// 첫 화면이 준비되기 전에 푸터가 위쪽에 나타났다가 밀려나지 않게 한다
const ready = ref(false);
const show = () => { ready.value = true; };
useRouter().isReady().then(show, show);
</script>

<template>
  <AppHeader />
  <RouterView />
  <AppFooter v-if="ready" />
  <ToastHost />
  <ConfirmModal />
  <PlanPickerModal />
  <BookmarkPickerModal />
</template>
