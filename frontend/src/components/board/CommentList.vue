<script setup>
import { onMounted, ref } from 'vue';
import { boardsApi } from '@/api/community';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import { fmtShort } from '@/utils/format';

// 게시글 댓글 (F110) : 삭제는 작성자·관리자에게만 보이되 서버가 다시 검사한다
const props = defineProps({ boardId: { type: Number, required: true } });

const auth = useAuthStore();
const confirm = useConfirmStore();
const toast = useToastStore();

const list = ref([]);
const text = ref('');
const busy = ref(false);
const time = (s) => `${fmtShort(s)} ${String(s).slice(11, 16)}`;
const canDelete = (c) => auth.isLoggedIn && (auth.user.userId === c.userId || auth.isAdmin);

async function load() {
  try {
    list.value = await boardsApi.comments(props.boardId);
  } catch (e) {
    toast.show(e.message, 'err');
  }
}
onMounted(load);

async function add() {
  if (!auth.isLoggedIn) { handleApiError({ status: 401 }); return; }
  const content = text.value.trim();
  if (!content) { toast.show('댓글을 입력해 주세요.', 'err'); return; }
  busy.value = true;
  try {
    await boardsApi.addComment(props.boardId, content);
    text.value = '';
    await load();
  } catch (e) {
    handleApiError(e);
  } finally {
    busy.value = false;
  }
}

async function remove(c) {
  const ok = await confirm.ask({ title: '댓글을 삭제할까요?', message: '삭제하면 되돌릴 수 없어요.', okText: '삭제', danger: true });
  if (!ok) return;
  try {
    await boardsApi.removeComment(c.commentId);
    toast.show('삭제했어요', 'ok');
    await load();
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <section class="panel comments">
    <div class="panel-head"><h3>댓글 {{ list.length }}</h3></div>
    <div>
      <p v-if="!list.length" class="muted" style="padding:12px 0">첫 댓글을 남겨 보세요.</p>
      <div v-for="c in list" :key="c.commentId" class="comment">
        <span class="avatar">{{ (c.userName || '?').charAt(0) }}</span>
        <div><b>{{ c.userName }}</b> <small class="muted">{{ time(c.createdAt) }}</small><p>{{ c.content }}</p></div>
        <button v-if="canDelete(c)" class="btn btn-ghost btn-sm" type="button" @click="remove(c)">삭제</button>
        <span v-else></span>
      </div>
    </div>
    <form class="comment-form" @submit.prevent="add">
      <input v-model="text" class="input" maxlength="500" placeholder="댓글을 남겨 주세요" aria-label="댓글">
      <button class="btn btn-coral" type="submit" :disabled="busy">등록</button>
    </form>
  </section>
</template>
