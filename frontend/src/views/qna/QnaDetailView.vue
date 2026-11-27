<script setup>
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { qnaApi } from '@/api/qna';
import { useEngagedView } from '@/composables/useEngagedView';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import { fmtDate } from '@/utils/format';
import EmptyBox from '@/components/common/EmptyBox.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const confirm = useConfirmStore();
const toast = useToastStore();

const q = ref(null);
const error = ref(null); // { title, desc }
const newAnswer = ref('');
const editingId = ref(null);
const editText = ref('');
const busy = ref(false);

const id = computed(() => Number(route.params.id));
const mine = computed(() => auth.isLoggedIn && q.value && auth.user.userId === q.value.userId);
const time = (s) => `${fmtDate(s)} ${String(s).slice(11, 16)}`;

async function load() {
  q.value = null;
  error.value = null;
  editingId.value = null;
  try {
    q.value = await qnaApi.get(id.value);
    document.title = `${q.value.title} · EnjoyTrip`;
  } catch (e) {
    if (e.status === 403) {
      // 비밀 질문 : 안내 후 목록으로
      toast.show('비밀 질문이에요. 작성자와 관리자만 볼 수 있어요.', 'err');
      router.replace('/qna');
      return;
    }
    error.value = {
      title: e.status === 404 ? '질문을 찾을 수 없어요' : '질문을 불러오지 못했어요', desc: e.message,
    };
  }
}

// /qna/1 → /qna/2 처럼 같은 화면에서 파라미터만 바뀌어도 다시 불러온다
watch(id, () => { if (route.name === 'qna-detail') load(); }, { immediate: true });
useEngagedView('qna', id, computed(() => q.value?.qnaId === id.value));

async function remove() {
  const ok = await confirm.ask({
    title: '질문을 삭제할까요?', message: '삭제하면 답변도 함께 사라지고 되돌릴 수 없어요.', okText: '삭제', danger: true,
  });
  if (!ok) return;
  try {
    await qnaApi.remove(id.value);
    toast.show('삭제했어요', 'ok');
    router.replace('/qna');
  } catch (e) {
    handleApiError(e);
  }
}

async function addAnswer() {
  const text = newAnswer.value.trim();
  if (!text) { toast.show('답변을 입력해 주세요.', 'err'); return; }
  busy.value = true;
  try {
    await qnaApi.addAnswer(id.value, text);
    newAnswer.value = '';
    toast.show('답변을 등록했어요', 'ok');
    await load();
  } catch (e) {
    handleApiError(e);
  } finally {
    busy.value = false;
  }
}

function startEdit(a) { editingId.value = a.answerId; editText.value = a.content; }

async function saveEdit(a) {
  const text = editText.value.trim();
  if (!text) { toast.show('답변을 입력해 주세요.', 'err'); return; }
  try {
    await qnaApi.updateAnswer(a.answerId, text);
    toast.show('수정했어요', 'ok');
    await load();
  } catch (e) {
    handleApiError(e);
  }
}

async function removeAnswer(a) {
  const ok = await confirm.ask({ title: '답변을 삭제할까요?', message: '삭제하면 되돌릴 수 없어요.', okText: '삭제', danger: true });
  if (!ok) return;
  try {
    await qnaApi.removeAnswer(a.answerId);
    toast.show('삭제했어요', 'ok');
    await load();
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <main id="article" class="wrap">
    <EmptyBox v-if="error" em="🧭" :title="error.title" :desc="error.desc">
      <RouterLink class="btn btn-coral" to="/qna">목록으로</RouterLink>
    </EmptyBox>

    <template v-else-if="q">
      <div style="padding-top:32px"><RouterLink class="link-arrow" to="/qna">← 목록으로</RouterLink></div>
      <article class="article" style="margin-top:14px">
        <div class="article-head">
          <span class="tag" :class="q.status === 'ANSWERED' ? 'forest' : 'coral'">{{ q.status === 'ANSWERED' ? '답변 완료' : '답변 대기' }}</span>
          <span v-if="q.isSecret" class="tag plain" style="margin-left:6px">🔒 비밀 질문</span>
          <h1>{{ q.title }}</h1>
          <div class="article-meta">
            <span>✍ {{ q.userName }}</span><span>🕑 {{ time(q.createdAt) }}</span><span>👀 {{ q.hit }}</span>
          </div>
        </div>
        <div class="article-body">{{ q.content }}</div>
        <div class="article-foot">
          <RouterLink class="btn btn-sm" to="/qna">목록</RouterLink>
          <div style="display:flex;gap:8px">
            <RouterLink v-if="mine && !q.answerCount" class="btn btn-sm" :to="`/qna/${id}/edit`">수정</RouterLink>
            <button v-if="mine || auth.isAdmin" class="btn btn-sm btn-danger" type="button" @click="remove">삭제</button>
          </div>
        </div>
      </article>

      <section class="panel comments">
        <div class="panel-head"><h3>답변 {{ q.answers.length }}</h3></div>

        <p v-if="!q.answers.length" class="muted" style="padding:12px 0">아직 답변이 없어요. 관리자가 확인하는 대로 답변해 드려요.</p>
        <div v-for="a in q.answers" :key="a.answerId" class="comment">
          <span class="avatar">{{ (a.userName || '?').charAt(0) }}</span>
          <div>
            <b>{{ a.userName }}</b> <span class="tag coral" style="margin-left:4px">관리자</span>
            <small class="muted"> {{ time(a.createdAt) }}</small>
            <template v-if="editingId === a.answerId">
              <textarea v-model="editText" class="textarea" maxlength="3000" style="margin-top:8px;min-height:120px" aria-label="답변 수정"></textarea>
              <div style="display:flex;gap:8px;margin-top:8px">
                <button class="btn btn-coral btn-sm" type="button" @click="saveEdit(a)">저장</button>
                <button class="btn btn-ghost btn-sm" type="button" @click="editingId = null">취소</button>
              </div>
            </template>
            <p v-else>{{ a.content }}</p>
          </div>
          <div v-if="auth.isAdmin && editingId !== a.answerId" style="display:flex;gap:6px">
            <button class="btn btn-ghost btn-sm" type="button" @click="startEdit(a)">수정</button>
            <button class="btn btn-ghost btn-sm" type="button" @click="removeAnswer(a)">삭제</button>
          </div>
          <span v-else></span>
        </div>

        <form v-if="auth.isAdmin" class="field" style="margin-top:16px" @submit.prevent="addAnswer">
          <label for="answer">관리자 답변</label>
          <textarea id="answer" v-model="newAnswer" class="textarea" maxlength="3000" placeholder="답변을 입력해 주세요" style="min-height:120px"></textarea>
          <div class="counter">{{ newAnswer.length }} / 3000</div>
          <div class="form-actions"><button class="btn btn-coral" type="submit" :disabled="busy">답변 등록</button></div>
        </form>
      </section>
    </template>
  </main>
</template>
