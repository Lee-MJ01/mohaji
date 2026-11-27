<script setup>
import { computed, onMounted, reactive, ref } from 'vue';
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router';
import { qnaApi } from '@/api/qna';
import { NO_VIEW } from '@/api/views';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';

const MAX_TITLE = 100;
const MAX_CONTENT = 3000;

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const confirm = useConfirmStore();
const toast = useToastStore();

const id = computed(() => (route.params.id ? Number(route.params.id) : null));
const form = reactive({ title: '', content: '', secret: false });
const titleError = ref('');
const dirty = ref(false);
const submitting = ref(false);

onMounted(async () => {
  if (!id.value) return;
  try {
    const q = await qnaApi.get(id.value, NO_VIEW);
    if (q.userId !== auth.user?.userId) {
      toast.show('작성자만 수정할 수 있어요.', 'err');
      router.replace(`/qna/${id.value}`);
      return;
    }
    if (q.answerCount > 0) {
      toast.show('답변이 달린 질문은 수정할 수 없어요.', 'err');
      router.replace(`/qna/${id.value}`);
      return;
    }
    Object.assign(form, { title: q.title, content: q.content, secret: !!q.isSecret });
    dirty.value = false;
  } catch (e) {
    handleApiError(e);
  }
});

const touch = () => { dirty.value = true; titleError.value = ''; };

// 작성 중 이탈 확인 (등록·저장 성공 뒤에는 묻지 않는다)
onBeforeRouteLeave(async () => {
  if (!dirty.value || submitting.value) return true;
  return confirm.ask({ title: '작성을 그만할까요?', message: '쓰던 내용이 사라져요.', okText: '나가기', danger: true });
});

async function submit() {
  const title = form.title.trim();
  const content = form.content.trim();
  if (!title) { titleError.value = '제목을 입력해 주세요.'; return; }
  if (!content) { toast.show('내용을 입력해 주세요.', 'err'); return; }
  submitting.value = true;
  try {
    const body = { title, content, secret: form.secret };
    if (id.value) {
      await qnaApi.update(id.value, body);
      toast.show('수정했어요', 'ok');
      router.replace(`/qna/${id.value}`);
    } else {
      const res = await qnaApi.create(body);
      toast.show('등록했어요', 'ok');
      router.replace(`/qna/${res.qnaId}`);
    }
  } catch (e) {
    submitting.value = false;
    handleApiError(e); // 409(답변 달림)·403 도 서버 문구 그대로 토스트
  }
}
</script>

<template>
  <main id="write" class="wrap" style="max-width:820px">
    <div class="page-head">
      <div><h1 class="title"><span class="hand">무엇이 궁금하세요?</span>{{ id ? '질문 수정' : '질문하기' }}</h1></div>
    </div>
    <form class="panel" style="display:grid;gap:16px" novalidate @submit.prevent="submit">
      <div class="field">
        <label for="f-title">제목 <span class="req">*</span></label>
        <input id="f-title" v-model="form.title" class="input" :class="{ invalid: titleError }" :maxlength="MAX_TITLE" @input="touch">
        <span v-if="titleError" class="hint err">{{ titleError }}</span>
      </div>
      <div class="field">
        <label for="f-content">내용 <span class="req">*</span></label>
        <textarea id="f-content" v-model="form.content" class="textarea" :maxlength="MAX_CONTENT" style="min-height:280px" @input="touch"></textarea>
        <div class="counter">{{ form.content.length }} / {{ MAX_CONTENT }}</div>
      </div>
      <label class="check"><input v-model="form.secret" type="checkbox" @change="touch"> 🔒 비밀 질문 (작성자와 관리자만 볼 수 있어요)</label>
      <div class="form-actions">
        <RouterLink class="btn btn-ghost" :to="id ? `/qna/${id}` : '/qna'">취소</RouterLink>
        <button class="btn btn-coral" type="submit" :disabled="submitting">{{ id ? '저장하기' : '등록하기' }}</button>
      </div>
    </form>
  </main>
</template>
