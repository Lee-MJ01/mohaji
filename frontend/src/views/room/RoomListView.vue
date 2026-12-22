<script setup>
import { nextTick, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { roomsApi } from '@/api/rooms';
import { handleApiError } from '@/utils/apiError';
import { fmtShort } from '@/utils/format';
import EmptyBox from '@/components/common/EmptyBox.vue';
import MascotStroll from '@/components/common/MascotStroll.vue';

const router = useRouter();
const rooms = ref(null);
const error = ref('');

const showNew = ref(false);
const title = ref('');
const creating = ref(false);
const titleInput = ref(null);
const titleError = ref('');

async function load() {
  error.value = '';
  try {
    rooms.value = await roomsApi.mine();
  } catch (e) {
    if (e.status === 401) { handleApiError(e); return; }
    error.value = e.message;
  }
}
onMounted(load);

async function openNew() {
  title.value = '';
  titleError.value = '';
  showNew.value = true;
  await nextTick();
  titleInput.value?.focus();
}

async function create() {
  if (creating.value) return;
  const t = title.value.trim();
  if (!t) { titleError.value = '방 이름을 적어 주세요.'; return; }
  if (t.length > 40) { titleError.value = '방 이름은 40자까지 쓸 수 있어요.'; return; }
  creating.value = true;
  try {
    const snap = await roomsApi.create(t);
    await router.push(`/rooms/${snap.room.roomId}`);
    showNew.value = false;
  } catch (e) {
    titleError.value = e.message;
  } finally {
    creating.value = false;
  }
}

const dates = (r) => (r.tripStart && r.tripEnd ? `${fmtShort(r.tripStart)} – ${fmtShort(r.tripEnd)}` : '날짜는 아직 안 정했어요');
const confirmed = (r) => r.status === 'CONFIRMED';
</script>

<template>
  <main id="rooms" class="wrap">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">같이 정해요</span>여행방</h1>
        <p>친구들과 날짜·장소·할 일을 한곳에서 맞춰 보세요.</p>
      </div>
      <MascotStroll page="rooms" :lines="['친구들이랑 같이 가자!', '멍! 누구랑 갈까?', '날짜부터 맞춰 볼까?']" />
      <div class="head-acts">
        <RouterLink class="btn" to="/taste">🎯 여행 취향</RouterLink>
        <RouterLink class="btn" to="/friends">👥 친구</RouterLink>
        <button class="btn btn-coral" type="button" @click="openNew">+ 새 방 만들기</button>
      </div>
    </div>

    <div v-if="!rooms && !error" class="room-grid">
      <div v-for="n in 4" :key="n" class="sk-card skeleton" style="height:130px"></div>
    </div>
    <EmptyBox v-else-if="error" em="😢" title="방 목록을 불러오지 못했어요" :desc="error">
      <button class="btn" type="button" @click="load">다시 불러오기</button>
    </EmptyBox>
    <EmptyBox v-else-if="!rooms.length" em="🧳" title="아직 들어간 방이 없어요" desc="새 방을 만들어 친구를 초대하거나, 친구가 보내 준 초대 링크로 들어와 보세요.">
      <button class="btn btn-coral" type="button" @click="openNew">+ 첫 방 만들기</button>
    </EmptyBox>
    <div v-else class="room-grid">
      <RouterLink v-for="r in rooms" :key="r.roomId" class="room-card" :to="`/rooms/${r.roomId}`">
        <div class="top">
          <span class="tag" :class="{ forest: confirmed(r) }">
            <span v-if="confirmed(r)" aria-hidden="true">✓</span>
            {{ confirmed(r) ? '확정' : '계획 중' }}
          </span>
          <span v-if="r.hasNews" class="news-dot" title="새 소식이 있어요"><span class="sr-only">새 소식이 있어요</span></span>
        </div>
        <b>{{ r.title }}</b>
        <div class="meta">
          <span>👥 {{ r.memberCount }}명</span>
          <span>📅 {{ dates(r) }}</span>
          <span v-if="r.role === 'OWNER'" class="role-badge"><span aria-hidden="true">★</span> 내가 방장</span>
        </div>
      </RouterLink>
    </div>

    <div v-if="showNew" class="modal-backdrop" @click.self="showNew = false" @keydown.esc="showNew = false">
      <form class="modal" role="dialog" aria-modal="true" aria-labelledby="new-room-title" @submit.prevent="create">
        <h3 id="new-room-title">새 방 만들기</h3>
        <div class="field" style="margin-bottom:14px">
          <label for="room-title">방 이름</label>
          <input id="room-title" name="title" ref="titleInput" v-model="title" class="input" :class="{ invalid: titleError }"
                 maxlength="40" placeholder="예) 제주 가족 여행" autocomplete="off"
                 @keydown.enter="if (!$event.isComposing) { $event.preventDefault(); $event.currentTarget.form.requestSubmit(); }">
          <small v-if="titleError" style="color:var(--danger)">{{ titleError }}</small>
        </div>
        <div class="form-actions">
          <button type="button" class="btn btn-ghost" @click="showNew = false">취소</button>
          <button type="submit" class="btn btn-coral" :disabled="creating">{{ creating ? '만드는 중…' : '만들기' }}</button>
        </div>
      </form>
    </div>
  </main>
</template>

<style scoped>
.head-acts { display: flex; gap: 8px; flex-wrap: wrap; }
.room-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 22px; }
.room-card { display: grid; gap: 8px; padding: 18px 20px; background: var(--lining); border: var(--bd); border-radius: var(--r-xl); box-shadow: var(--ledge); transition: translate var(--t-fast) var(--ease), border-color var(--t-fast); }
.room-card:hover { border-color: var(--case); }
.room-card .top { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 6px; }
.room-card b { font-family: var(--disp); font-weight: 400; font-size: 22px; color: var(--ink); overflow-wrap: anywhere; }
.room-card .meta { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; font-size: 13px; color: var(--muted); }
.role-badge { display: inline-flex; align-items: center; gap: 4px; padding: 2px 7px; border-radius: 8px; font-size: 11px; font-weight: 800; color: var(--navy); background: var(--go); }
.news-dot { width: 12px; height: 12px; border-radius: 50%; background: var(--case); border: 2px solid var(--case-s); }
@media (prefers-reduced-motion: no-preference) { .room-card:hover { translate: 0 var(--lift); } }
@media (max-width: 720px) { .room-grid { grid-template-columns: 1fr; } }
</style>
