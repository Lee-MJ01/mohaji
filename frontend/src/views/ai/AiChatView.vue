<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { aiApi, streamChat } from '@/api/ai';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import { cleanAnswer } from '@/utils/aiText';
import ConversationList from '@/components/ai/ConversationList.vue';
import StepPanel from '@/components/ai/StepPanel.vue';
import DraftCard from '@/components/ai/DraftCard.vue';

// AI 여행 도우미 : 지난 대화 + 대화 창. 답변·초안은 모두 텍스트 바인딩으로만 보여 준다
const EXAMPLES = ['부산 2박 3일 짜 줘', '이번 주말 강릉 날씨 어때?', '제주 비 오는 날 갈 곳'];
const MAX_LEN = 500;
const GUEST_CONVERSATION_KEY = 'enjoytrip.aiGuestConv';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const conversations = ref([]);
const conversationId = ref('');
const turns = ref([]); // { role: 'user'|'assistant', text, steps, draft, running }
const message = ref(String(route.query.q || '').slice(0, MAX_LEN));
const sending = ref(false);
const msgEl = ref(null);
const logEl = ref(null);
let controller = null;

async function scrollToEnd() {
  await nextTick();
  if (logEl.value) logEl.value.scrollTop = logEl.value.scrollHeight;
}

async function loadConversations() {
  const userId = auth.user?.userId;
  if (!userId) { conversations.value = []; return; }
  try {
    const items = await aiApi.listConversations();
    if (auth.user?.userId !== userId) return;
    conversations.value = items;
    return true;
  } catch {
    if (auth.user?.userId === userId) conversations.value = [];
  }
}

async function restoreGuestConversation() {
  const loaded = await loadConversations();
  if (!loaded || !auth.isLoggedIn || sending.value) return;
  let id;
  try {
    id = sessionStorage.getItem(GUEST_CONVERSATION_KEY);
  } catch { return; }
  if (!id) return;
  if (id !== conversationId.value && conversations.value.some((c) => c.conversationId === id)) {
    await selectConversation(id);
    if (id !== conversationId.value) return;
  }
  try {
    sessionStorage.removeItem(GUEST_CONVERSATION_KEY);
  } catch { /* 저장소를 쓸 수 없는 브라우저 */ }
}

onMounted(async () => {
  const query = route.query;
  const hasAutoQuestion = query.send === '1' && message.value.trim();
  await restoreGuestConversation();
  if (route.query !== query || !hasAutoQuestion) return;
  const pending = send();
  await router.replace({ query: {} });
  await pending;
});
watch(() => auth.isLoggedIn, (on) => {
  if (on) restoreGuestConversation();
  else { // 로그아웃하면 이전 사용자의 대화를 화면에서 치운다
    conversations.value = [];
    controller?.abort();
    sending.value = false;
    conversationId.value = '';
    turns.value = [];
  }
});
onBeforeUnmount(() => controller?.abort());

function newConversation() {
  if (sending.value) return;
  conversationId.value = '';
  turns.value = [];
  msgEl.value?.focus();
}

async function selectConversation(id) {
  if (sending.value || id === conversationId.value) return;
  const userId = auth.user?.userId;
  try {
    const detail = await aiApi.getConversation(id);
    if (auth.user?.userId !== userId || sending.value) return;
    const drafts = new Map((detail.drafts || []).map((d) => [d.draftId, d]));
    conversationId.value = id;
    turns.value = (detail.messages || []).map((m) => {
      if (m.role === 'user') return { role: 'user', text: m.content };
      const draft = (m.draftId && drafts.get(m.draftId)) || null;
      return { role: 'assistant', text: cleanAnswer(m.content, m.draftId ?? undefined), steps: [], draft, running: false };
    });
    await scrollToEnd();
  } catch (e) {
    handleApiError(e);
  }
}

async function removeConversation(id) {
  if (sending.value) return;
  if (!window.confirm('이 대화를 지울까요?')) return;
  try {
    await aiApi.deleteConversation(id);
    if (id === conversationId.value) newConversation();
    await loadConversations();
  } catch (e) {
    handleApiError(e);
  }
}

function pickExample(q) {
  message.value = q;
  msgEl.value?.focus();
}

async function send() {
  if (sending.value) return;
  const text = message.value.trim();
  if (!text) { toast.show('질문을 입력해 주세요.', 'err'); msgEl.value?.focus(); return; }
  if (text.length > MAX_LEN) { toast.show('질문은 500자까지 보낼 수 있어요.', 'err'); return; }

  sending.value = true;
  message.value = '';
  turns.value.push({ role: 'user', text });
  turns.value.push({ role: 'assistant', text: '', steps: [], draft: null, running: true });
  const turn = turns.value[turns.value.length - 1]; // 반응형 프록시
  controller = new AbortController();
  scrollToEnd();

  try {
    await streamChat({ conversationId: conversationId.value, message: text }, (name, data) => {
      if (name === 'conversation' && data.id) {
        conversationId.value = data.id;
        if (!auth.isLoggedIn) {
          try {
            sessionStorage.setItem(GUEST_CONVERSATION_KEY, data.id);
          } catch { /* 저장소를 쓸 수 없는 브라우저 */ }
        }
      }
      else if (name === 'step') turn.steps.push(data.text);
      else if (name === 'draft') turn.draft = data;
      else if (name === 'answer') turn.text = cleanAnswer(data.text || '', null);
      else if (name === 'error') {
        turn.text = turn.text || data.message || '문제가 생겼어요. 잠시 후 다시 시도해 주세요.';
        toast.show(data.message || '문제가 생겼어요.', 'err');
      } else if (name === 'done') turn.running = false;
      scrollToEnd();
    }, controller.signal);
  } catch (e) {
    if (e && e.name === 'AbortError') return;
    // 스트림 전에 난 오류 : 방금 낸 질문을 입력창에 되돌린다
    turns.value.splice(turns.value.length - 2, 2);
    message.value = text;
    handleApiError(e);
  } finally {
    turn.running = false;
    sending.value = false;
    controller = null;
    if (!turn.text && !turn.draft && turns.value.includes(turn)) turn.text = '답변을 받지 못했어요. 다시 물어봐 주세요.';
    restoreGuestConversation();
  }
}
</script>

<template>
  <main id="ai" class="wrap">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">무엇이든 물어봐요</span>AI 여행 도우미</h1>
        <p>가고 싶은 곳과 날짜를 알려 주면 일정 초안을 만들어 드려요</p>
      </div>
    </div>

    <div class="ai-layout">
      <ConversationList :items="conversations" :active-id="conversationId" :logged-in="auth.isLoggedIn" :disabled="sending"
                        @select="selectConversation" @remove="removeConversation" @create="newConversation" />

      <section class="ai-main" aria-label="대화">
        <div ref="logEl" class="ai-log">
          <div v-if="!turns.length" class="ai-empty">
            <p class="label">이렇게 물어볼 수 있어요</p>
            <div class="stickers">
              <button v-for="q in EXAMPLES" :key="q" type="button" class="sticker" @click="pickExample(q)">{{ q }}</button>
            </div>
          </div>
          <template v-for="(t, i) in turns" :key="i">
            <div v-if="t.role === 'user'" class="ai-msg user"><p>{{ t.text }}</p></div>
            <div v-else class="ai-msg bot">
              <StepPanel :steps="t.steps" :running="t.running" />
              <DraftCard v-if="t.draft" :draft="t.draft" />
              <p v-if="t.text" class="ai-answer-text">{{ t.text }}</p>
              <p v-else-if="t.running && !t.steps.length" class="muted">생각하고 있어요…</p>
            </div>
          </template>
        </div>

        <form class="ai-form" @submit.prevent="send">
          <label class="label" for="ai-message">질문</label>
          <textarea id="ai-message" ref="msgEl" v-model="message" class="textarea" rows="2" :maxlength="MAX_LEN" :disabled="sending"
                    placeholder="예) 부산 12/20~22 둘이서 짜 줘" @keydown.ctrl.enter.prevent="send" @keydown.meta.enter.prevent="send"></textarea>
          <div class="ai-form-foot">
            <span class="muted">{{ message.length }} / {{ MAX_LEN }} · Ctrl+Enter 로 보내요</span>
            <button class="btn btn-coral" type="submit" :disabled="sending">{{ sending ? '답하는 중…' : '보내기' }}</button>
          </div>
        </form>
      </section>
    </div>
  </main>
</template>
