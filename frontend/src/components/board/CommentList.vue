<script setup>
import { onMounted, ref } from 'vue';
import { boardsApi } from '@/api/community';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { handleApiError, requireLogin } from '@/utils/apiError';
import { fmtShort } from '@/utils/format';

// 게시글 댓글 (F110) : 수정·삭제는 작성자에게만 보이되 서버가 다시 검사한다
const props = defineProps({ boardId: { type: Number, required: true } });

const auth = useAuthStore();
const confirm = useConfirmStore();
const toast = useToastStore();

const list = ref([]);
const text = ref('');
const busy = ref(false);
const editingId = ref(null);
const editText = ref('');
const savingEdit = ref(false);
const time = (s) => `${fmtShort(s)} ${String(s).slice(11, 16)}`;
const isMine = (c) => auth.isLoggedIn && (auth.user.userId === c.userId);

async function load() {
  try {
    list.value = await boardsApi.comments(props.boardId);
  } catch (e) {
    toast.show(e.message, 'err');
  }
}
onMounted(load);

async function add() {
  if (!requireLogin('댓글을 남기려면 로그인이 필요해요. 로그인 화면으로 이동할게요.')) return;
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

function startEdit(c) {
  editingId.value = c.commentId;
  editText.value = c.content;
}

function cancelEdit() {
  editingId.value = null;
  editText.value = '';
}

async function saveEdit(c) {
  const content = editText.value.trim();
  if (!content) { toast.show('댓글 내용을 입력해 주세요.', 'err'); return; }
  savingEdit.value = true;
  try {
    await boardsApi.updateComment(c.commentId, content);
    editingId.value = null;
    toast.show('댓글을 수정했어요', 'ok');
    await load();
  } catch (e) {
    handleApiError(e);
  } finally {
    savingEdit.value = false;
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

function goLogin() {
  requireLogin('로그인하면 댓글을 남길 수 있어요. 로그인 화면으로 이동할게요.');
}
</script>

<template>
  <section class="panel comments">
    <div class="panel-head"><h3>댓글 {{ list.length }}</h3></div>
    <div>
      <p v-if="!list.length" class="muted" style="padding:12px 0">첫 댓글을 남겨 보세요.</p>
      <div v-for="c in list" :key="c.commentId" class="comment">
        <span class="avatar">{{ (c.userName || '?').charAt(0) }}</span>
        <div class="comment-body">
          <b>{{ c.userName }}</b> <small class="muted">{{ time(c.createdAt) }}</small>
          <form v-if="editingId === c.commentId" class="comment-edit" @submit.prevent="saveEdit(c)">
            <input :name="'edit-comment-' + c.commentId" v-model="editText" class="input" maxlength="500" aria-label="댓글 수정 내용">
            <button class="btn btn-coral btn-sm" type="submit" :disabled="savingEdit">저장</button>
            <button class="btn btn-ghost btn-sm" type="button" @click="cancelEdit">취소</button>
          </form>
          <p v-else>{{ c.content }}</p>
        </div>
        <div v-if="isMine(c) && editingId !== c.commentId" class="comment-acts">
          <button class="btn btn-ghost btn-sm" type="button" @click="startEdit(c)">수정</button>
          <button class="btn btn-ghost btn-sm" type="button" @click="remove(c)">삭제</button>
        </div>
        <span v-else></span>
      </div>
    </div>
    <form v-if="auth.isLoggedIn" class="comment-form" @submit.prevent="add">
      <input name="new-comment" v-model="text" class="input" maxlength="500" placeholder="댓글을 남겨 주세요" aria-label="댓글">
      <button class="btn btn-coral" type="submit" :disabled="busy">등록</button>
    </form>
    <div v-else class="comment-locked">
      <span class="muted">로그인하면 댓글을 남길 수 있어요.</span>
      <button class="btn btn-coral btn-sm" type="button" @click="goLogin">로그인하러 가기</button>
    </div>
  </section>
</template>

<style scoped>
.comment-body { min-width: 0; }
.comment-acts { display: inline-flex; gap: 2px; align-items: center; }
.comment-edit { display: flex; gap: 6px; margin-top: 6px; flex-wrap: wrap; }
.comment-edit .input { height: 36px; flex: 1; min-width: 180px; }
.comment-locked { margin-top: 14px; padding: 14px 16px; border: 2px dashed var(--line, #d8cfc2); border-radius: var(--r); background: var(--paper); display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
</style>
