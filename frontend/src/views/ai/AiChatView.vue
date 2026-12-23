<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { aiApi, streamChat } from '@/api/ai';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import { cleanAnswer } from '@/utils/aiText';
import { TRIP_MESSAGE_MAX } from '@/utils/tripRequest';
import ConversationList from '@/components/ai/ConversationList.vue';
import StepPanel from '@/components/ai/StepPanel.vue';
import DraftCard from '@/components/ai/DraftCard.vue';
import TripRequestForm from '@/components/ai/TripRequestForm.vue';
import MascotStroll from '@/components/common/MascotStroll.vue';
import MascotDog from '@/components/common/MascotDog.vue';
import { useCheer } from '@/composables/useMascotMotion';

// AI 여행 도우미 : 지난 대화 + 대화 창. 답변·초안은 모두 텍스트 바인딩으로만 보여 준다
const EXAMPLES = ['부산 2박 3일 짜 줘', '이번 주말 강릉 날씨 어때?', '제주 비 오는 날 갈 곳', '여수 맛집 추천해 줘'];
const MAX_LEN = TRIP_MESSAGE_MAX;
const GUEST_CONVERSATION_KEY = 'enjoytrip.aiGuestConv';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const conversations = ref([]);
const conversationId = ref('');
const turns = ref([]); // { role: 'user'|'assistant', text, steps, draft, running, offTopic }
const message = ref(String(route.query.q || '').slice(0, MAX_LEN));
const sending = ref(false);
const { cheering, cheer, stop: stopCheer } = useCheer(); // 일정 초안이 새로 완성되면 잠깐 폴짝
const cheerTurn = shallowRef(null); // 초안을 받은 그 답변
function clearCheer() {
  stopCheer();
  cheerTurn.value = null;
}
const msgEl = ref(null);
const logEl = ref(null);
const mode = ref(route.query.mode === 'form' ? 'form' : 'chat');
const openedForm = ref(mode.value === 'form');
const formSource = ref('');
const lastUserText = computed(() => [...turns.value].reverse().find((turn) => turn.role === 'user')?.text || '');
const tabs = [{ id: 'chat', label: '💬 대화로 물어보기' }, { id: 'form', label: '📝 양식으로 물어보기' }];
const tablist = ref(null);
const roomId = computed(() => String(route.query.roomId || '').trim());
const briefingLoading = ref(false);
const pendingGreeting = ref('');
const messagePlaceholder = computed(() => (roomId.value ? '예) 바다 보면서 쉬는 느낌이요' : '예) 부산 2박 3일 둘이서 짜 줘'));
let controller = null;
let briefingController = null;

function selectMode(value) {
  mode.value = value;
  if (value === 'form') {
    formSource.value = message.value.trim() || lastUserText.value;
    openedForm.value = true;
  }
  // 대화로 바꾸면 주소의 mode=form 을 지워 새로고침해도 대화 화면이 유지되게 한다
  if (value === 'chat' && route.query.mode) {
    const { mode: _drop, ...rest } = route.query;
    router.replace({ query: rest });
  }
}

function moveTab(event) {
  const id = event.key === 'Home' ? 'chat' : event.key === 'End' ? 'form' : mode.value === 'chat' ? 'form' : 'chat';
  selectMode(id);
  tablist.value?.querySelector(`#ai-tab-${id}`)?.focus();
}

watch(() => route.query.mode, (value) => selectMode(value === 'form' ? 'form' : 'chat'));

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
    await selectConversation(id, { toChat: false });
    if (id !== conversationId.value) return;
  }
  try {
    sessionStorage.removeItem(GUEST_CONVERSATION_KEY);
  } catch { /* 저장소를 쓸 수 없는 브라우저 */ }
}

async function loadRoomBriefing() {
  if (!roomId.value || !auth.isLoggedIn || conversationId.value || turns.value.length || sending.value) return;
  briefingController?.abort();
  const current = new AbortController();
  briefingController = current;
  briefingLoading.value = true;
  try {
    const res = await aiApi.roomBriefing(roomId.value, { signal: current.signal });
    if (briefingController !== current || current.signal.aborted) return;
    if (!conversationId.value && !turns.value.length && res?.greeting) {
      pendingGreeting.value = res.greeting;
      turns.value.push({ role: 'assistant', text: res.greeting, steps: [], draft: null, running: false });
      await scrollToEnd();
    }
  } catch (e) {
    if (e?.name === 'AbortError' || current.signal.aborted) return;
    if (e?.status === 403) toast.show(e.message || '들어갈 수 없는 방이에요.', 'err');
  } finally {
    if (briefingController === current) {
      briefingController = null;
      briefingLoading.value = false;
    }
  }
}

onMounted(async () => {
  const query = route.query;
  const hasAutoQuestion = query.send === '1' && message.value.trim();
  await restoreGuestConversation();
  if (route.query !== query) return;
  if (!hasAutoQuestion) {
    await loadRoomBriefing();
    return;
  }
  selectMode('chat');
  const pending = send();
  const { q, send: autoSend, mode: initialMode, ...rest } = query;
  await router.replace({ query: rest });
  await pending;
});
watch(() => auth.isLoggedIn, (on) => {
  if (on) restoreGuestConversation().then(() => loadRoomBriefing());
  else { // 로그아웃하면 이전 사용자의 대화를 화면에서 치운다
    conversations.value = [];
    controller?.abort();
    briefingController?.abort();
    briefingLoading.value = false;
    pendingGreeting.value = '';
    sending.value = false;
    clearCheer();
    conversationId.value = '';
    turns.value = [];
  }
});
onBeforeUnmount(() => {
  controller?.abort();
  briefingController?.abort();
});

function newConversation() {
  if (sending.value) return;
  briefingController?.abort();
  briefingLoading.value = false;
  pendingGreeting.value = '';
  clearCheer();
  conversationId.value = '';
  turns.value = [];
  msgEl.value?.focus();
}

async function selectConversation(id, { toChat = true } = {}) {
  if (sending.value || id === conversationId.value) return;
  const userId = auth.user?.userId;
  try {
    const detail = await aiApi.getConversation(id);
    if (auth.user?.userId !== userId || sending.value) return;
    const drafts = new Map((detail.drafts || []).map((d) => [d.draftId, d]));
    clearCheer();
    conversationId.value = id;
    if (toChat) selectMode('chat');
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
  selectMode('chat');
  message.value = q;
  nextTick(() => msgEl.value?.focus());
}

function submitTrip(text) {
  if (sending.value) return;
  selectMode('chat');
  message.value = text;
  send();
}

function send() {
  if (sending.value) return;
  const text = message.value.trim();
  if (!text) { toast.show('질문을 입력해 주세요.', 'err'); msgEl.value?.focus(); return; }
  if (text.length > MAX_LEN) { toast.show('질문은 500자까지 보낼 수 있어요.', 'err'); return; }

  message.value = '';
  const initialRoomId = !conversationId.value && roomId.value ? roomId.value : '';
  const initialGreeting = initialRoomId && pendingGreeting.value ? pendingGreeting.value : '';
  if (initialGreeting) pendingGreeting.value = '';
  turns.value.push({ role: 'user', text });
  turns.value.push({ role: 'assistant', text: '', steps: [], draft: null, running: true, retry: null });
  const turn = turns.value[turns.value.length - 1]; // 반응형 프록시

  const req = { conversationId: conversationId.value, message: text };
  if (initialRoomId) req.roomId = initialRoomId;
  if (initialGreeting) req.greeting = initialGreeting;
  runRequest(req, turn);
}

function retryLast(turn) {
  if (sending.value || turn !== turns.value.at(-1) || !turn.retry) return;
  runRequest(turn.retry, turn);
}

async function runRequest(req, turn) {
  sending.value = true;
  clearCheer();
  let drafted = false;
  Object.assign(turn, { text: '', steps: [], draft: null, running: true, retry: null, offTopic: false });
  controller = new AbortController();
  const { signal } = controller;
  scrollToEnd();

  try {
    await streamChat(req, (name, data) => {
      if (name === 'conversation' && data.id) {
        conversationId.value = data.id;
        if (!auth.isLoggedIn) {
          try {
            sessionStorage.setItem(GUEST_CONVERSATION_KEY, data.id);
          } catch { /* 저장소를 쓸 수 없는 브라우저 */ }
        }
      }
      else if (name === 'step') turn.steps.push(data.text);
      else if (name === 'draft') { turn.draft = data; drafted = true; }
      else if (name === 'answer') {
        turn.text = cleanAnswer(data.text || '', null);
        turn.offTopic = data.offTopic === true; // 여행과 무관한 질문이면 예시 질문을 함께 보여 준다
      }
      else if (name === 'error') {
        turn.text = turn.text || data.message || '문제가 생겼어요. 잠시 후 다시 시도해 주세요.';
        turn.retry = { ...req, conversationId: conversationId.value };
        toast.show(data.message || '문제가 생겼어요.', 'err');
      } else if (name === 'done') turn.running = false;
      scrollToEnd();
    }, signal);
  } catch (e) {
    if (e && e.name === 'AbortError') return;
    turn.text = e?.message || '요청을 보내지 못했어요.';
    turn.retry = { ...req, conversationId: conversationId.value };
    handleApiError(e);
  } finally {
    turn.running = false;
    sending.value = false;
    controller = null;
    // 진행 중에는 StepPanel 뭉치가 움직이므로, 스트림이 끝난 뒤에 뛴다
    if (drafted && !signal.aborted && turns.value.includes(turn)) {
      cheerTurn.value = turn;
      cheer();
      scrollToEnd(); // 뭉치가 붙어 늘어난 만큼
    }
    if (!signal.aborted && !turn.text && !turn.draft && turns.value.includes(turn)) {
      turn.text = '답변을 받지 못했어요. 다시 물어봐 주세요.';
      turn.retry = { ...req, conversationId: conversationId.value };
    }
    restoreGuestConversation();
  }
}
</script>

<template>
  <main id="ai" class="wrap">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">여행이라면 물어봐요</span>AI 여행 도우미</h1>
        <p>가고 싶은 여행을 알려 주면 날짜가 미정이어도 일정을 짜 드려요</p>
      </div>
      <MascotStroll page="ai" :lines="['여행 얘기 물어봐!', '멍! 같이 짜 보자', '바다? 산? 골라 줘']" />
    </div>

    <div class="ai-layout">
      <ConversationList :items="conversations" :active-id="conversationId" :logged-in="auth.isLoggedIn" :disabled="sending"
                        @select="selectConversation" @remove="removeConversation" @create="newConversation" />

      <section class="ai-main" aria-label="대화">
        <div ref="logEl" class="ai-log" :class="{ 'is-compact': !turns.length && !briefingLoading && mode === 'form' }">
          <div v-if="briefingLoading && !turns.length" class="ai-msg bot" role="status">
            <p class="muted">방 상황을 살펴보는 중이에요… 👀</p>
          </div>
          <div v-else-if="!turns.length && mode === 'chat'" class="ai-empty">
            <MascotDog pose="wave" :size="96" />
            <p class="ai-intro"><b>안녕하세요! 여행 질문에 답하는 AI 도우미예요.</b>
              여행지 추천, 일정 짜기, 맛집·숙소, 날씨, 전기차 충전소를 물어보세요. 여행과 관련된 질문만 받을 수 있어요.</p>
            <p class="label">이렇게 물어볼 수 있어요</p>
            <div class="stickers">
              <button v-for="q in EXAMPLES" :key="q" type="button" class="sticker" @click="pickExample(q)">{{ q }}</button>
            </div>
          </div>
          <div v-else-if="!turns.length && mode === 'form'" class="muted ai-empty-form">
            <MascotDog pose="wave" :size="96" />
            <p>아래 양식을 채워 보내면 여기에서 일정이 만들어져요.</p>
          </div>
          <template v-for="(t, i) in turns" :key="i">
            <div v-if="t.role === 'user'" class="ai-msg user"><p>{{ t.text }}</p></div>
            <div v-else class="ai-msg bot">
              <StepPanel :steps="t.steps" :running="t.running" />
              <DraftCard v-if="t.draft" :key="t.draft.draftId" :draft="t.draft" @update:draft="t.draft = $event" />
              <p v-if="t.text" class="ai-answer-text">{{ t.text }}</p>
              <!-- 단계가 뜨면 StepPanel 의 뭉치가 이어받는다 -->
              <p v-else-if="t.running && !t.steps.length" class="muted ai-thinking"><MascotDog pose="think" :size="56" /> 생각하고 있어요…</p>
              <div v-if="t.offTopic" class="stickers" role="group" aria-label="물어볼 수 있는 예시">
                <button v-for="q in EXAMPLES" :key="q" type="button" class="sticker" @click="pickExample(q)">{{ q }}</button>
              </div>
              <MascotDog v-if="cheering && t === cheerTurn" pose="jump" :size="64" />
              <button v-if="t.retry && i === turns.length - 1" type="button" class="btn btn-sm" :disabled="sending"
                      @click="retryLast(t)">같은 조건으로 다시 시도</button>
            </div>
          </template>
        </div>

        <div ref="tablist" class="ai-tabs" role="tablist" aria-label="질문 방법"
             @keydown.left.prevent="moveTab" @keydown.right.prevent="moveTab"
             @keydown.home.prevent="moveTab" @keydown.end.prevent="moveTab">
          <button v-for="tab in tabs" :id="`ai-tab-${tab.id}`" :key="tab.id" type="button" class="btn"
                  role="tab" :aria-selected="mode === tab.id" :aria-controls="`ai-panel-${tab.id}`"
                  :tabindex="mode === tab.id ? 0 : -1" @click="selectMode(tab.id)">{{ tab.label }}</button>
        </div>
        <div id="ai-panel-chat" v-show="mode === 'chat'" role="tabpanel" aria-labelledby="ai-tab-chat">
          <form class="ai-form" @submit.prevent="send">
            <label class="label" for="ai-message">질문</label>
            <textarea id="ai-message" ref="msgEl" v-model="message" class="textarea" name="message" rows="2" :maxlength="MAX_LEN" :disabled="sending"
                      :placeholder="messagePlaceholder"
                      @keydown.enter="if (!$event.shiftKey && !$event.isComposing) { $event.preventDefault(); send(); }"></textarea>
            <div class="ai-form-foot">
              <span class="muted">{{ message.length }} / {{ MAX_LEN }} · Enter 로 보내기 · Shift+Enter 줄바꿈</span>
              <button class="btn btn-coral" type="submit" :disabled="sending">{{ sending ? '답하는 중…' : '보내기' }}</button>
            </div>
          </form>
        </div>
        <div id="ai-panel-form" v-show="mode === 'form'" role="tabpanel" aria-labelledby="ai-tab-form">
          <TripRequestForm v-if="openedForm" :disabled="sending" :chat-request="formSource" @submit="submitTrip" />
        </div>
      </section>
    </div>
  </main>
</template>

<style scoped>
.ai-tabs { display: flex; flex-wrap: wrap; gap: 8px; }
#ai .ai-tabs .btn { font-size: .875rem; padding: 7px 10px; }
.ai-tabs [aria-selected="true"] { background: var(--mustard-s); }
#ai .ai-log.is-compact { min-height: 0; padding: 6px 2px; }
.ai-empty-form { margin: 0; font-size: 14px; }
.ai-intro { max-width: 40em; margin: 4px 0 14px; line-height: 1.6; word-break: keep-all; }
.ai-intro b { display: block; }
.ai-thinking { display: flex; align-items: center; gap: 8px; margin: 0; }
</style>
