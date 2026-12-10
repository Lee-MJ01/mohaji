<script setup>
/* 헤더 알림 종 버튼 + 드롭다운 알림 센터 (F8·D7: 페이지 이동 + 60초 주기 개수 조회) */
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import { useNotificationsStore } from '@/stores/notifications';
import { useKeepInViewport } from '@/composables/useKeepInViewport';

const POLL_MS = 60_000;

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const store = useNotificationsStore();

const open = ref(false);
const panelEl = ref(null);
useKeepInViewport(panelEl, open, { top: 84 });
const rootEl = ref(null);
let timer = null;

const badgeText = computed(() => (store.unreadCount > 99 ? '99+' : String(store.unreadCount)));
const ariaLabel = computed(() => (
  store.unreadCount > 0 ? `알림, 안 읽은 알림 ${store.unreadCount}개` : '알림'
));

const ICONS = {
  FRIEND_REQUEST: '👥',
  FRIEND_ACCEPTED: '🤝',
  ROOM_INVITE: '🧳',
  ROOM_PERMISSION_REQUEST: '🙋',
  ROOM_PERMISSION_DECIDED: '✅',
  ROOM_NUDGE: '⏰',
  QNA_ANSWER: '❓',
  BOARD_COMMENT: '💬',
};

function iconOf(type) {
  return ICONS[type] || '🔔';
}

function relativeTime(iso) {
  if (!iso) return '';
  const dt = new Date(iso);
  if (Number.isNaN(dt.getTime())) return '';
  const diffMin = Math.floor((Date.now() - dt.getTime()) / 60000);
  if (diffMin < 1) return '방금 전';
  if (diffMin < 60) return `${diffMin}분 전`;
  const diffHr = Math.floor(diffMin / 60);
  if (diffHr < 24) return `${diffHr}시간 전`;
  const diffDay = Math.floor(diffHr / 24);
  if (diffDay < 7) return `${diffDay}일 전`;
  return `${dt.getMonth() + 1}/${dt.getDate()}`;
}

function startPolling() {
  stopPolling();
  if (!auth.isLoggedIn) return;
  store.fetchUnreadCount();
  timer = setInterval(() => {
    if (auth.isLoggedIn) store.fetchUnreadCount();
  }, POLL_MS);
}

function stopPolling() {
  if (timer) {
    clearInterval(timer);
    timer = null;
  }
}

function onDocClick(e) {
  if (open.value && rootEl.value && !rootEl.value.contains(e.target)) {
    open.value = false;
  }
}

function onKeyDown(e) {
  if (open.value && e.key === 'Escape') {
    open.value = false;
  }
}

onMounted(() => {
  if (auth.isLoggedIn) startPolling();
  document.addEventListener('click', onDocClick);
  window.addEventListener('keydown', onKeyDown);
});

onBeforeUnmount(() => {
  stopPolling();
  document.removeEventListener('click', onDocClick);
  window.removeEventListener('keydown', onKeyDown);
});

watch(() => auth.isLoggedIn, (loggedIn) => {
  if (loggedIn) startPolling();
  else {
    stopPolling();
    open.value = false;
    store.reset();
  }
});

// D7: 페이지 이동마다 안 읽은 개수 조회 + 드롭다운 닫기
watch(() => route.fullPath, () => {
  open.value = false;
  if (auth.isLoggedIn) store.fetchUnreadCount();
});

async function toggle() {
  open.value = !open.value;
  if (open.value) {
    await store.fetchList(store.unreadOnly);
  }
}

async function openItem(n) {
  if (!n.read) await store.markRead(n.notificationId);
  open.value = false;
  if (n.link && n.link.startsWith('/') && !n.link.startsWith('//')) {
    router.push(n.link);
  }
}
</script>

<template>
  <div v-if="auth.isLoggedIn" ref="rootEl" class="notif-wrap">
    <button class="btn btn-sm notif-btn" type="button" :aria-label="ariaLabel"
            :aria-expanded="open" aria-haspopup="dialog" @click.stop="toggle">
      <span aria-hidden="true">🔔</span>
      <span v-if="store.unreadCount > 0" class="notif-badge">{{ badgeText }}</span>
    </button>

    <div v-if="open" ref="panelEl" class="notif-panel" role="dialog" aria-label="알림 목록">
      <div class="notif-head">
        <b>알림 <span v-if="store.unreadCount > 0" class="muted">({{ store.unreadCount }})</span></b>
        <div class="notif-head-acts">
          <button v-if="store.unreadCount > 0" type="button" class="linkish" @click="store.markAllRead()">모두 읽음</button>
          <button type="button" class="notif-close" aria-label="알림 창 닫기" @click="open = false">×</button>
        </div>
      </div>

      <div class="notif-tabs" role="tablist" aria-label="알림 보기">
        <button type="button" role="tab" :class="{ on: !store.unreadOnly }" :aria-selected="!store.unreadOnly"
                @click="store.fetchList(false)">전체</button>
        <button type="button" role="tab" :class="{ on: store.unreadOnly }" :aria-selected="store.unreadOnly"
                @click="store.fetchList(true)">안 읽음</button>
      </div>

      <div class="notif-body">
        <p v-if="store.loading && !store.loaded" class="muted notif-empty">알림을 불러오는 중…</p>
        <p v-else-if="!store.items.length" class="muted notif-empty">
          {{ store.unreadOnly ? '안 읽은 알림이 없어요.' : '도착한 알림이 아직 없어요.' }}
        </p>
        <ul v-else class="notif-list">
          <li v-for="n in store.items" :key="n.notificationId" class="notif-item" :class="{ unread: !n.read }">
            <button type="button" class="notif-go" @click="openItem(n)">
              <span class="notif-ic" aria-hidden="true">{{ iconOf(n.type) }}</span>
              <span class="notif-txt">
                <b class="notif-ttl">{{ n.title }}</b>
                <span v-if="n.body" class="notif-msg">{{ n.body }}</span>
                <small class="muted">{{ relativeTime(n.createdAt) }}</small>
              </span>
              <span v-if="!n.read" class="unread-dot" aria-label="안 읽음"></span>
            </button>
            <button type="button" class="notif-del" aria-label="알림 지우기" title="알림 지우기"
                    @click.stop="store.remove(n.notificationId)">×</button>
          </li>
        </ul>
      </div>
    </div>
  </div>
</template>

<style scoped>
.notif-wrap { position: relative; display: inline-flex; align-items: center; }
.notif-btn { position: relative; padding: 0 10px; min-width: 36px; display: inline-flex; align-items: center; justify-content: center; }
.notif-badge { position: absolute; top: -6px; right: -6px; min-width: 18px; height: 18px; padding: 0 5px; border-radius: 999px; background: var(--coral); color: var(--white); border: 1.5px solid var(--ink); font-size: 11px; font-weight: 800; line-height: 15px; text-align: center; }
.notif-panel { position: absolute; right: 0; top: calc(100% + 10px); width: min(360px, calc(100vw - 24px)); max-height: min(460px, 72vh); display: flex; flex-direction: column; background: var(--white); border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--sh); z-index: calc(var(--z-modal, 100) + 5); overflow: hidden; }
.notif-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 12px 14px; border-bottom: 1.5px solid var(--line); background: var(--paper); }
.notif-head-acts { display: inline-flex; align-items: center; gap: 10px; }
.notif-close { border: 0; background: none; font-size: 20px; line-height: 1; cursor: pointer; padding: 2px 6px; color: var(--ink); }
.notif-tabs { display: grid; grid-template-columns: 1fr 1fr; border-bottom: 1px solid var(--line); }
.notif-tabs button { border: 0; background: var(--white); padding: 8px; font-size: 13px; font-weight: 700; cursor: pointer; color: var(--muted); }
.notif-tabs button.on { background: var(--mustard-s); color: var(--ink); }
.notif-body { overflow: auto; flex: 1; }
.notif-empty { padding: 28px 16px; text-align: center; font-size: 13.5px; }
.notif-list { list-style: none; margin: 0; padding: 0; }
.notif-item { display: flex; align-items: stretch; border-bottom: 1px solid var(--line); }
.notif-item.unread { background: #fff9eb; }
.notif-go { flex: 1; min-width: 0; display: flex; gap: 10px; align-items: flex-start; padding: 11px 12px; border: 0; background: none; text-align: left; cursor: pointer; }
.notif-go:hover { background: rgba(43, 33, 24, 0.04); }
.notif-ic { font-size: 18px; line-height: 1.2; flex: none; margin-top: 2px; }
.notif-txt { flex: 1; min-width: 0; display: grid; gap: 2px; }
.notif-ttl { font-size: 13.5px; color: var(--ink); }
.notif-msg { font-size: 12.5px; color: var(--text); line-height: 1.4; overflow-wrap: anywhere; }
.unread-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--coral); flex: none; margin-top: 6px; }
.notif-del { border: 0; background: none; padding: 0 10px; font-size: 16px; color: var(--muted); cursor: pointer; }
.notif-del:hover { color: var(--danger); }
@media (max-width: 520px) {
  .notif-panel { position: fixed; left: 12px; right: 12px; top: calc(var(--header-h, 64px) + 6px); width: auto; }
}
</style>
