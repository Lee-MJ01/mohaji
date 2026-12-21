<script setup>
/*
 * 방 대화. 처음 50개는 방 상태에 들어 있고, 맨 위까지 올리면 이전 대화를 50개씩 더 불러온다.
 * 새 메시지는 맨 아래를 보고 있을 때(또는 내가 보낸 것일 때)만 따라 내려간다.
 * 내용은 항상 글자 그대로 보여 준다(HTML로 해석하지 않는다).
 */
import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { isNearBottom } from '@/utils/room';

const props = defineProps({ sheet: { type: Boolean, default: false } }); // 모바일에서 아래 창으로 쓰는 중
const emit = defineEmits(['close']);

const MAX = 500;
const room = useRoomStore();
const toast = useToastStore();

const listEl = ref(null);
const text = ref('');
const sending = ref(false);
const loadingOlder = ref(false);

const messages = computed(() => room.snapshot?.messages ?? []);
const hasMore = computed(() => !!room.snapshot?.hasMoreMessages);
const trimmed = computed(() => text.value.trim());
const canSend = computed(() => trimmed.value.length > 0 && text.value.length <= MAX && !sending.value);

const scrollBottom = () => { if (listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight; };

// 새 메시지 : DOM 이 바뀌기 전에 "맨 아래였는지" 보고, 맞으면 바뀐 뒤 따라 내려간다
watch(() => messages.value.at(-1)?.messageId, async (id, oldId) => {
  if (id == null || oldId == null || id < oldId) return;
  const last = messages.value.at(-1);
  const follow = isNearBottom(listEl.value) || last.userId === room.myId;
  await nextTick();
  if (follow) scrollBottom();
}, { flush: 'pre' });

onMounted(scrollBottom);
watch(() => props.sheet, async (v) => { if (v) { await nextTick(); scrollBottom(); } });

async function loadOlder() {
  if (loadingOlder.value || !hasMore.value || !messages.value.length) return;
  loadingOlder.value = true;
  const el = listEl.value;
  const prevHeight = el.scrollHeight;
  const prevTop = el.scrollTop;
  try {
    const page = await roomsApi.messages(room.snapshot.room.roomId, messages.value[0].messageId);
    room.prependMessages(page.messages, page.hasMore);
    await nextTick();
    el.scrollTop = el.scrollHeight - prevHeight + prevTop; // 보던 자리를 그대로 유지
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    loadingOlder.value = false;
  }
}
const onScroll = () => { if (listEl.value && listEl.value.scrollTop < 30) loadOlder(); };

async function send() {
  if (!canSend.value) return;
  sending.value = true;
  try {
    const msg = await roomsApi.send(room.snapshot.room.roomId, trimmed.value);
    room.applyEvent({ type: 'CHAT', roomId: room.snapshot.room.roomId, payload: msg });
    text.value = '';
  } catch (e) {
    toast.show(e.message, 'err'); // 실패하면 쓰던 글은 그대로 둔다
  } finally {
    sending.value = false;
  }
}

function onKeydown(e) {
  // 한글 조합 중 Enter 는 글자 확정이므로 보내지 않는다
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault();
    send();
  }
}

const time = (s) => (s ? String(s).slice(11, 16) : '');
const nameOf = (m) => m.userName || '탈퇴한 회원';
</script>

<template>
  <section class="chat" :class="{ sheet }" aria-label="대화">
    <div class="chat-head">
      <b>대화</b>
      <button class="btn btn-sm btn-ghost close" type="button" aria-label="대화 닫기" @click="emit('close')">닫기 ✕</button>
    </div>

    <div ref="listEl" class="msgs" @scroll.passive="onScroll">
      <p v-if="loadingOlder" class="sys">이전 대화를 불러오는 중…</p>
      <p v-else-if="hasMore" class="sys more"><button type="button" @click="loadOlder">이전 대화 더 보기</button></p>
      <p v-if="!messages.length" class="empty">아직 대화가 없어요. 먼저 인사해 볼까요?</p>
      <template v-for="m in messages" :key="m.messageId">
        <p v-if="m.kind === 'SYSTEM'" class="sys">{{ m.content }}</p>
        <div v-else class="msg" :class="{ mine: m.userId === room.myId }">
          <span v-if="m.userId !== room.myId" class="who">{{ nameOf(m) }}</span>
          <div class="bubble-row">
            <span class="bubble">{{ m.content }}</span>
            <time class="at">{{ time(m.createdAt) }}</time>
          </div>
        </div>
      </template>
    </div>

    <form class="compose" @submit.prevent="send">
      <textarea
        v-model="text" class="textarea" rows="2" placeholder="메시지를 입력해요 (Shift+Enter는 줄바꿈)"
        aria-label="메시지" @keydown="onKeydown"
      ></textarea>
      <div class="compose-foot">
        <span class="counter" :class="{ over: text.length > MAX }">{{ text.length }} / {{ MAX }}</span>
        <button class="btn btn-sm btn-coral" type="submit" :disabled="!canSend">보내기</button>
      </div>
    </form>
  </section>
</template>

<style scoped>
.chat { display: flex; flex-direction: column; height: 100%; min-height: 0; background: var(--lining); border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--ledge); overflow: hidden; }
.chat-head { display: flex; justify-content: space-between; align-items: center; padding: 10px 14px; border-bottom: 1.5px dashed var(--line); background: var(--case-s); }
.close { display: none; }
.msgs { flex: 1; min-height: 0; overflow-y: auto; padding: 12px; display: flex; flex-direction: column; gap: 8px; overscroll-behavior: contain; }
.empty { margin: auto; color: var(--muted); font-size: 14px; text-align: center; }
.sys { align-self: center; max-width: 90%; text-align: center; color: var(--muted); font-size: 12px; background: var(--cream); border-radius: 999px; padding: 2px 12px; margin: 2px 0; }
.sys.more { background: none; }
.sys.more button { border: 0; background: none; color: var(--muted); text-decoration: underline; cursor: pointer; font-size: 12px; }
.msg { display: grid; gap: 2px; max-width: 86%; }
.msg.mine { align-self: flex-end; justify-items: end; }
.who { font-size: 12px; font-weight: 700; color: var(--muted); }
.bubble-row { display: flex; align-items: flex-end; gap: 6px; }
.msg.mine .bubble-row { flex-direction: row-reverse; }
.bubble { background: var(--white); border: 1.5px solid var(--line); border-radius: var(--r); padding: 6px 11px; white-space: pre-wrap; overflow-wrap: anywhere; }
.msg.mine .bubble { background: var(--case-s); }
.at { font-size: 11px; color: var(--muted); flex: none; }
.compose { border-top: var(--bd); padding: 10px; display: grid; gap: 6px; background: var(--white); }
.compose .textarea { min-height: 0; height: 56px; resize: none; padding: 8px 12px; }
.compose-foot { display: flex; justify-content: space-between; align-items: center; }
.counter.over { color: var(--danger); font-weight: 700; }

@media (max-width: 767px) {
  .chat.sheet { border-radius: var(--r-xl) var(--r-xl) 0 0; }
  .close { display: inline-flex; }
}
</style>
