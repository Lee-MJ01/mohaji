<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { boardsApi } from '@/api/community';
import { NO_VIEW } from '@/api/views';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import PostForm from '@/components/common/PostForm.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const id = computed(() => (route.params.id ? Number(route.params.id) : null));
const initial = ref(null);
const busy = ref(false);
const form = ref(null);

onMounted(async () => {
  if (!id.value) return;
  try {
    const b = await boardsApi.get(id.value, NO_VIEW);
    if (b.userId !== auth.user?.userId) {
      toast.show('작성자만 수정할 수 있어요.', 'err');
      router.replace(`/boards/${id.value}`);
      return;
    }
    initial.value = { title: b.title, content: b.content };
  } catch (e) {
    handleApiError(e);
  }
});

async function submit(body) {
  busy.value = true;
  try {
    let target;
    if (id.value) { await boardsApi.update(id.value, body); target = id.value; toast.show('수정했어요', 'ok'); }
    else { target = (await boardsApi.create(body)).id; toast.show('등록했어요', 'ok'); }
    form.value.done();
    router.replace(`/boards/${target}`);
  } catch (e) {
    busy.value = false;
    handleApiError(e);
  }
}
</script>

<template>
  <PostForm ref="form" hand="이야기 들려주세요" :heading="id ? '글 수정' : '글쓰기'" :submit-text="id ? '저장하기' : '등록하기'"
            :cancel-to="id ? `/boards/${id}` : '/boards'" :initial="initial" :busy="busy" @submit="submit" />
</template>
