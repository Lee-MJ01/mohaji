<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { noticesApi } from '@/api/community';
import { NO_VIEW } from '@/api/views';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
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
    const n = await noticesApi.get(id.value, NO_VIEW);
    initial.value = { title: n.title, content: n.content, pinned: n.pinned };
  } catch (e) {
    handleApiError(e);
  }
});

async function submit(body) {
  busy.value = true;
  try {
    let target;
    if (id.value) { await noticesApi.update(id.value, body); target = id.value; toast.show('수정했어요', 'ok'); }
    else { target = (await noticesApi.create(body)).id; toast.show('등록했어요', 'ok'); }
    form.value.done();
    router.replace(`/notices/${target}`);
  } catch (e) {
    busy.value = false;
    handleApiError(e);
  }
}
</script>

<template>
  <PostForm ref="form" hand="모두에게 알려요" :heading="id ? '공지 수정' : '공지 쓰기'" :submit-text="id ? '저장하기' : '등록하기'"
            :cancel-to="id ? `/notices/${id}` : '/notices'" pinnable :initial="initial" :busy="busy" @submit="submit" />
</template>
