<script setup>
import { computed, onMounted, ref } from 'vue';
import { friendsApi } from '@/api/friends';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import { freshSuggestions } from '@/utils/friends';
import { fmtDate } from '@/utils/format';
import EmptyBox from '@/components/common/EmptyBox.vue';

// 가벼운 친구 기능 : 아이디로 요청 · 받은 요청 수락/거절 · 보낸 요청 취소 · 친구 끊기.
// 친구가 되면 여행방에서 링크 없이 바로 넣을 수 있다.
const confirm = useConfirmStore();
const toast = useToastStore();

const list = ref(null);
const suggestions = ref([]);
const error = ref('');
const busy = ref(''); // 처리 중인 userId (버튼 두 번 누르기 막기)

const userId = ref('');
const formError = ref('');
const sending = ref(false);

const shownSuggestions = computed(() => (list.value ? freshSuggestions(suggestions.value, list.value) : []));

async function load() {
  error.value = '';
  try {
    list.value = await friendsApi.list();
    friendsApi.suggestions().then((s) => { suggestions.value = s; }).catch(() => {});
  } catch (e) {
    if (e.status === 401) { handleApiError(e); return; }
    error.value = e.message;
  }
}
onMounted(load);

async function send(target = userId.value) {
  const id = target.trim();
  formError.value = '';
  if (!id) { formError.value = '친구의 아이디를 써 주세요.'; return; }
  sending.value = true;
  try {
    const res = await friendsApi.request(id);
    toast.show(res.message, 'ok');
    if (target === userId.value) userId.value = '';
    await load();
  } catch (e) {
    if (target === userId.value) formError.value = e.message;
    else toast.show(e.message, 'err');
  } finally {
    sending.value = false;
  }
}

async function act(id, fn, okMsg) {
  busy.value = id;
  try {
    await fn(id);
    if (okMsg) toast.show(okMsg, 'ok');
    await load();
  } catch (e) {
    handleApiError(e);
  } finally {
    busy.value = '';
  }
}

const accept = (f) => act(f.userId, friendsApi.accept, `${f.userName}님과 친구가 됐어요`);
const decline = (f) => act(f.userId, friendsApi.dismiss);
const cancel = (f) => act(f.userId, friendsApi.dismiss);

async function unfriend(f) {
  const ok = await confirm.ask({
    title: `${f.userName}님과 친구를 끊을까요?`,
    message: '이미 같이 있는 여행방은 그대로예요. 다시 친구가 되려면 요청을 새로 보내야 해요.',
    okText: '끊기', danger: true,
  });
  if (ok) act(f.userId, friendsApi.unfriend, '친구를 끊었어요');
}
</script>

<template>
  <main id="friends" class="wrap">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">같이 떠나요</span>친구</h1>
        <p>친구가 되면 여행방에 링크 없이 바로 초대할 수 있어요.</p>
      </div>
      <div class="head-acts">
        <RouterLink class="btn btn-yellow" to="/taste">🎯 내 여행 취향</RouterLink>
        <RouterLink class="btn" to="/rooms">여행방으로</RouterLink>
      </div>
    </div>

    <form class="panel add" @submit.prevent="send()">
      <label for="friend-id"><b>아이디로 친구 요청</b></label>
      <div class="add-row">
        <input id="friend-id" v-model="userId" class="input" :class="{ invalid: formError }" maxlength="20"
               placeholder="친구의 아이디" autocomplete="off" @input="formError = ''">
        <button class="btn btn-coral" type="submit" :disabled="sending">{{ sending ? '보내는 중…' : '요청 보내기' }}</button>
      </div>
      <small v-if="formError" class="err" role="alert">{{ formError }}</small>
      <div v-if="shownSuggestions.length" class="suggest">
        <small class="muted">같은 여행방에 있는 사람</small>
        <div class="chips">
          <button v-for="s in shownSuggestions" :key="s.userId" class="chip" type="button" :disabled="sending"
                  :title="`${s.userId} · 같은 방 ${s.rooms}개`" @click="send(s.userId)">
            ＋ {{ s.userName }}
          </button>
        </div>
      </div>
    </form>

    <div v-if="!list && !error" class="cols">
      <div v-for="n in 2" :key="n" class="skeleton" style="height:160px;border-radius:var(--r-lg)"></div>
    </div>
    <EmptyBox v-else-if="error" em="😢" title="친구 목록을 불러오지 못했어요" :desc="error">
      <button class="btn" type="button" @click="load">다시 불러오기</button>
    </EmptyBox>
    <template v-else>
      <section v-if="list.received.length" class="panel received" aria-labelledby="h-received">
        <div class="panel-head"><h3 id="h-received">받은 요청 <span class="tag coral">{{ list.received.length }}</span></h3></div>
        <ul class="people">
          <li v-for="f in list.received" :key="f.userId">
            <span class="avatar">{{ f.userName?.[0] }}</span>
            <span class="who"><b>{{ f.userName }}</b><small>{{ f.userId }} · {{ fmtDate(f.at) }}</small></span>
            <span class="acts">
              <button class="btn btn-sm btn-forest" type="button" :disabled="busy === f.userId" @click="accept(f)">수락</button>
              <button class="btn btn-sm btn-ghost" type="button" :disabled="busy === f.userId" @click="decline(f)">거절</button>
            </span>
          </li>
        </ul>
      </section>

      <div class="cols">
        <section class="panel" aria-labelledby="h-friends">
          <div class="panel-head"><h3 id="h-friends">내 친구 <span class="tag">{{ list.friends.length }}</span></h3></div>
          <p v-if="!list.friends.length" class="muted none">아직 친구가 없어요. 위에서 아이디로 요청해 보세요.</p>
          <ul v-else class="people">
            <li v-for="f in list.friends" :key="f.userId">
              <span class="avatar">{{ f.userName?.[0] }}</span>
              <span class="who"><b>{{ f.userName }}</b><small>{{ f.userId }} · {{ fmtDate(f.at) }}부터</small></span>
              <span class="acts">
                <button class="btn btn-sm btn-ghost" type="button" :disabled="busy === f.userId" @click="unfriend(f)">끊기</button>
              </span>
            </li>
          </ul>
        </section>

        <section class="panel" aria-labelledby="h-sent">
          <div class="panel-head"><h3 id="h-sent">보낸 요청 <span class="tag">{{ list.sent.length }}</span></h3></div>
          <p v-if="!list.sent.length" class="muted none">수락을 기다리는 요청이 없어요.</p>
          <ul v-else class="people">
            <li v-for="f in list.sent" :key="f.userId">
              <span class="avatar wait">{{ f.userName?.[0] }}</span>
              <span class="who"><b>{{ f.userName }}</b><small>{{ f.userId }} · 수락 기다리는 중</small></span>
              <span class="acts">
                <button class="btn btn-sm btn-ghost" type="button" :disabled="busy === f.userId" @click="cancel(f)">취소</button>
              </span>
            </li>
          </ul>
        </section>
      </div>
    </template>
  </main>
</template>

<style scoped>
.head-acts { display: flex; gap: 8px; flex-wrap: wrap; }
.add { display: grid; gap: 8px; margin-bottom: 22px; }
.add-row { display: flex; gap: 8px; }
.add-row .input { flex: 1; min-width: 0; }
.err { color: var(--danger); }
.suggest { display: grid; gap: 6px; margin-top: 4px; }
.chips { display: flex; flex-wrap: wrap; gap: 6px; }
.chip { border: var(--bd); border-radius: 999px; background: var(--white); padding: 5px 12px; font-weight: 700; font-size: 13px; cursor: pointer; }
.chip:hover:not(:disabled) { background: var(--mustard-s); }
.received { margin-bottom: 22px; border-color: var(--coral); }
.cols { display: grid; grid-template-columns: 1fr 1fr; gap: 22px; align-items: start; }
.people { list-style: none; padding: 0; margin: 0; display: grid; gap: 4px; }
.people li { display: flex; align-items: center; gap: 10px; padding: 8px 0; border-bottom: 1px dashed var(--line, #e2d8c6); }
.people li:last-child { border-bottom: 0; }
.avatar { display: grid; place-items: center; flex: none; width: 36px; height: 36px; border-radius: 50%; background: var(--mustard); border: var(--bd); font-weight: 700; }
.avatar.wait { background: var(--white); }
.who { display: grid; flex: 1; min-width: 0; }
.who small { color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.acts { display: flex; gap: 6px; flex: none; }
.none { margin: 4px 0; }
.cols > .panel { margin: 0; }
@media (max-width: 720px) {
  .cols { grid-template-columns: 1fr; }
  .add-row { flex-direction: column; }
  .add-row .input { flex: none; } /* 세로로 쌓이면 flex: 1 이 높이를 0 으로 줄인다 */
}
</style>
