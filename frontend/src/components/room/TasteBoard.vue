<script setup>
/*
 * 여행방 "취향" 탭 : 멤버들의 밸런스 게임 결과를 합쳐 같은 편·갈리는 축·조언을 보여 주고,
 * 합친 취향에 맞는 여행지를 추천한다 (누르면 방 찜에 담김).
 */
import { computed, onMounted, ref, watch } from 'vue';
import { regionsApi } from '@/api/regions';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { barPercent } from '@/utils/taste';
import { avatarColor, avatarLabel } from '@/utils/avatar';

const room = useRoomStore();
const toast = useToastStore();
const roomId = computed(() => room.snapshot.room.roomId);

const summary = ref(null);
const error = ref('');
const sidos = ref([]);
const guguns = ref([]);
const sido = ref('');
const gugun = ref('');
const recs = ref(null);
const recError = ref('');
const loadingRecs = ref(false);
const adding = ref(0);

const me = computed(() => summary.value?.members.find((m) => m.userId === room.myId));
const done = computed(() => summary.value?.members.filter((m) => m.done) || []);
const STATE = { AGREE: '같은 편', SPLIT: '갈려요', MIXED: '반반' };
/** 축 문구 : 앞에 이미 "갈려요" 가 붙으므로 문구 끝의 같은 말은 떼고 보여 준다 (옛 서버 응답 대비) */
const axisText = (a) => String(a.text || '').replace(/\s*갈려요$/, '');
const axisLabel = (a) => {
  const head = STATE[a.state] || '';
  const body = axisText(a);
  return body && body !== head ? `${head} · ${body}` : head;
};
const initial = (name) => avatarLabel(name);

async function load(sidoPromise = null) {
  error.value = '';
  try {
    // 시도 목록과 취향 요약을 함께 받되, option 이 먼저 그려지도록 sidos 를 먼저 반영한다
    const [sum, list] = await Promise.all([
      roomsApi.taste(roomId.value),
      sidoPromise || Promise.resolve(null),
    ]);
    if (list) sidos.value = list;
    summary.value = sum;
    if (!sido.value && summary.value.defaultSido) sido.value = String(summary.value.defaultSido);
    if (sido.value && done.value.length) loadRecs();
  } catch (e) {
    error.value = e.message;
  }
}

async function loadRecs() {
  if (!sido.value) { recs.value = null; return; }
  loadingRecs.value = true;
  recError.value = '';
  try {
    recs.value = await roomsApi.tasteRecommendations(roomId.value, sido.value, gugun.value);
  } catch (e) {
    recError.value = e.message;
  } finally {
    loadingRecs.value = false;
  }
}

watch(sido, async (v) => {
  gugun.value = '';
  guguns.value = v ? await regionsApi.guguns(v).catch(() => []) : [];
});
// 찜이 늘면(다른 탭에서 방금 담은 경우 포함) 가장 많이 찜한 지역으로 시도를 다시 맞춘다
watch(() => room.snapshot?.wishes?.length, () => { if (!sido.value && summary.value) load(); });

async function addWish(p) {
  adding.value = p.no;
  try {
    const wish = await roomsApi.addWish(roomId.value, p.no, '취향 추천');
    room.applyEvent({ type: 'WISH_ADDED', roomId: roomId.value, payload: { wish: { ...wish, likedByMe: false } } });
    recs.value.items = recs.value.items.filter((x) => x.no !== p.no);
    toast.show(`${p.title} 을(를) 찜에 담았어요`, 'ok');
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    adding.value = 0;
  }
}

onMounted(() => {
  load(regionsApi.sidos().catch(() => []));
});
</script>

<template>
  <section class="taste-board" aria-label="우리 방 취향">
    <p v-if="error" class="err" role="alert">{{ error }}</p>
    <div v-else-if="!summary" class="skeleton" style="height:220px;border-radius:var(--r-lg)"></div>
    <template v-else>
      <div class="panel head">
        <div>
          <small class="muted">우리 방 여행 취향 · {{ summary.members.length }}명 중 {{ done.length }}명 참여</small>
          <b class="type">{{ summary.group.typeName || '아직 아무도 안 했어요' }}</b>
          <div class="tags"><span v-for="t in summary.group.tags" :key="t" class="tag">{{ t }}</span></div>
        </div>
        <RouterLink v-if="me && !me.done" class="btn btn-coral" to="/taste">🎯 나도 테스트하기</RouterLink>
        <RouterLink v-else class="btn btn-sm" to="/taste">내 결과 다시 하기</RouterLink>
      </div>

      <ul class="people">
        <li v-for="m in summary.members" :key="m.userId" :class="{ wait: !m.done }">
          <span class="avatar" :style="m.done ? { background: avatarColor(m.userId || m.userName) } : {}">{{ initial(m.userName) }}</span>
          <span><b>{{ m.userName }}</b><small>{{ m.done ? m.typeName : '아직 안 했어요' }}</small></span>
        </li>
      </ul>

      <template v-if="done.length">
        <div class="panel axes">
          <div v-for="a in summary.group.axes" :key="a.key" class="axis">
            <div class="axis-head">
              <span>{{ a.left }}</span>
              <span class="state" :class="a.state.toLowerCase()">{{ axisLabel(a) }}</span>
              <span>{{ a.right }}</span>
            </div>
            <div class="track">
              <span class="mean" :style="{ left: `${barPercent(a.mean)}%` }" title="평균"></span>
              <span v-for="(m, i) in done" :key="m.userId" class="dot"
                    :style="{ left: `${barPercent(m.scores[a.key])}%`, top: `${50 + (i % 3 - 1) * 9}%`, background: avatarColor(m.userId || m.userName) }"
                    :title="`${m.userName} : ${m.scores[a.key]}`">{{ initial(m.userName) }}</span>
            </div>
          </div>
        </div>

        <div class="panel tips">
          <b>이렇게 맞춰 봐요</b>
          <ul>
            <li>🕒 {{ summary.group.perDay }}</li>
            <li v-for="t in summary.group.tips" :key="t">🤝 {{ t }}</li>
            <li v-if="!summary.group.tips.length && done.length > 1">👍 크게 갈리는 취향이 없어요. 같은 편인 쪽으로 밀고 가요.</li>
          </ul>
        </div>

        <div class="panel recs">
          <div class="recs-head">
            <b>우리 취향 맞춤 여행지</b>
            <div class="pick-region">
              <select v-model="sido" class="input" aria-label="시도">
                <option value="">시도 선택</option>
                <option v-for="s in sidos" :key="s.sidoCode" :value="String(s.sidoCode)">{{ s.sidoName }}</option>
              </select>
              <select v-model="gugun" class="input" aria-label="구군" :disabled="!guguns.length">
                <option value="">전체</option>
                <option v-for="g in guguns" :key="g.gugunCode" :value="String(g.gugunCode)">{{ g.gugunName }}</option>
              </select>
              <button class="btn btn-sm btn-yellow" type="button" :disabled="!sido || loadingRecs" @click="loadRecs">추천받기</button>
            </div>
          </div>
          <p v-if="!sido" class="muted">어디로 갈지 시도를 골라 주세요. 찜이 있으면 그 지역으로 시작해요.</p>
          <p v-else-if="recError" class="err">{{ recError }}</p>
          <p v-else-if="loadingRecs" class="muted">고르는 중…</p>
          <ul v-else-if="recs" class="rec-list">
            <li v-for="p in recs.items" :key="p.no">
              <img v-if="p.firstImage1" :src="p.firstImage1" alt="" loading="lazy">
              <div class="rec-body">
                <RouterLink :to="`/attractions/${p.no}`"><b>{{ p.title }}</b></RouterLink>
                <small class="muted">{{ p.addr1 }}</small>
                <div class="tags"><span v-for="r in p.reasons" :key="r" class="tag plain">{{ r }}</span></div>
              </div>
              <button class="btn btn-sm" type="button" :disabled="adding === p.no" @click="addWish(p)">＋ 찜</button>
            </li>
            <li v-if="!recs.items.length" class="muted">이 지역엔 추천할 곳이 더 없어요.</li>
          </ul>
        </div>
      </template>
      <p v-else class="muted empty-note">한 명이라도 취향 테스트를 하면 우리 방 취향과 맞춤 여행지가 보여요.</p>
      <small class="muted note">방 멤버에게는 서로의 취향 결과(유형·점수)가 보여요.</small>
    </template>
  </section>
</template>

<style scoped>
.taste-board { display: grid; gap: 16px; margin-top: 16px; }
.err { color: var(--danger); }
.panel { margin: 0; }
.head { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
.head > div { display: grid; gap: 4px; }
.type { font-family: var(--disp); font-weight: 400; font-size: 26px; color: var(--ink); }
.tags { display: flex; gap: 6px; flex-wrap: wrap; }
.people { list-style: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 8px 18px; }
.people li { display: flex; align-items: center; gap: 8px; }
.people li > span:last-child { display: grid; font-size: 14px; }
.people small { color: var(--muted); font-size: 12px; }
.people li.wait .avatar { background: var(--white); }
.avatar { display: grid; place-items: center; width: 32px; height: 32px; border-radius: 50%; background: var(--mustard); border: var(--bd); font-weight: 800; font-size: 11.5px; color: var(--ink); letter-spacing: -0.02em; }
.axes { display: grid; gap: 18px; }
.axis-head { display: flex; justify-content: space-between; align-items: baseline; font-size: 13px; color: var(--muted); gap: 8px; }
.state { color: var(--ink); font-weight: 700; font-size: 13px; }
.state.split { color: var(--coral); }
.state.agree { color: var(--forest); }
.track { position: relative; height: 12px; margin: 10px 0 6px; border: var(--bd); border-radius: 999px; background: linear-gradient(90deg, var(--sky-s), var(--white) 50%, var(--coral-s)); }
.mean { position: absolute; top: -6px; bottom: -6px; width: 3px; background: var(--ink); transform: translateX(-50%); border-radius: 2px; }
.dot { position: absolute; display: grid; place-items: center; width: 26px; height: 26px; border: var(--bd); border-radius: 50%; background: var(--mustard); font-size: 10px; font-weight: 800; color: var(--ink); transform: translate(-50%, -50%); }
.tips ul { margin: 8px 0 0; padding-left: 4px; list-style: none; display: grid; gap: 6px; }
.recs { display: grid; gap: 10px; }
.recs-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.pick-region { display: flex; gap: 6px; flex-wrap: wrap; }
.pick-region .input { width: auto; padding: 6px 10px; }
.rec-list { list-style: none; padding: 0; margin: 0; display: grid; gap: 10px; }
.rec-list li { display: flex; gap: 12px; align-items: center; padding-bottom: 10px; border-bottom: 1px dashed var(--line); }
.rec-list li:last-child { border-bottom: 0; }
.rec-list img { width: 64px; height: 64px; object-fit: cover; border-radius: 10px; border: var(--bd); flex: none; }
.rec-body { display: grid; gap: 2px; flex: 1; min-width: 0; }
.rec-body small { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.empty-note { text-align: center; padding: 20px; }
.note { text-align: center; }
</style>
