<script setup>
import AppHeader from '@/components/layout/AppHeader.vue';
import AppFooter from '@/components/layout/AppFooter.vue';
import ToastHost from '@/components/common/ToastHost.vue';
import ConfirmModal from '@/components/common/ConfirmModal.vue';
import PlanPickerModal from '@/components/common/PlanPickerModal.vue';
</script>

<template>
  <AppHeader />
  <RouterView />
  <AppFooter />
  <ToastHost />
  <ConfirmModal />
  <PlanPickerModal />
</template>
