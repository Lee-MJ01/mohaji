<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { adminApi } from '../api/adminApi';
import { handleAdminError } from '../utils';
import { useToastStore } from '@/stores/toast';
import PostForm from '@/components/common/PostForm.vue';

const route = useRoute();
const router = useRouter();
const toast = useToastStore();

const id = computed(() => (route.params.id ? Number(route.params.id) : null));
const initial = ref(null);
const busy = ref(false);
const form = ref(null);

onMounted(async () => {
  if (!id.value) return;
  try {
    const n = await adminApi.notice(id.value);
    initial.value = { title: n.title, content: n.content, pinned: n.pinned };
  } catch (e) {
    handleAdminError(e);
  }
});

async function submit(body) {
  busy.value = true;
  try {
    if (id.value) { await adminApi.updateNotice(id.value, body); toast.show('수정했어요', 'ok'); }
    else { await adminApi.createNotice(body); toast.show('등록했어요', 'ok'); }
    form.value.done();
    router.replace('/notices');
  } catch (e) {
    busy.value = false;
    handleAdminError(e);
  }
}
</script>

<template>
  <PostForm ref="form" hand="모두에게 알려요" :heading="id ? '공지 수정' : '공지 쓰기'" :submit-text="id ? '저장하기' : '등록하기'"
            cancel-to="/notices" pinnable :initial="initial" :busy="busy" @submit="submit" />
</template>
