<script setup>
import ToastHost from '@/components/common/ToastHost.vue';
import ConfirmModal from '@/components/common/ConfirmModal.vue';
</script>

<template>
  <RouterView />
  <ToastHost />
  <ConfirmModal />
</template>
