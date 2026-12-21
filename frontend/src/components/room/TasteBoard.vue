<script setup>
/*
 * 여행방 "취향" 탭 : 멤버들의 밸런스 게임 결과를 합쳐 같은 편·갈리는 축·조언을 보여 주고,
 * 합친 취향에 맞는 여행지를 추천한다 (누르면 방 찜에 담김).
 */
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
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
const ALL = 'ALL'; // 전국
const sido = ref(ALL);
const gugun = ref('');
const recs = ref(null);
const recError = ref('');
const loadingRecs = ref(false);
const adding = ref(0);
const phase = ref(0); // AI 추천 단계 애니메이션 (0~2)
const isAll = computed(() => sido.value === ALL);
// 결과가 너무 빨리 나와도 AI 가 일하는 모습을 보여 주려고 최소 이만큼은 단계 애니메이션을 보여 준다
const MIN_ANIM_MS = 1800;
const STEP_MS = 650;
const phaseTexts = computed(() => [
  '멤버들의 취향을 모으는 중이에요',
  isAll.value ? '전국 5만 곳과 맞춰 보는 중이에요' : '이 지역의 장소와 맞춰 보는 중이에요',
  '추천하는 이유를 쓰는 중이에요',
]);
let phaseTimer = null;
const wait = (ms) => new Promise((r) => { setTimeout(r, ms); });
onBeforeUnmount(() => clearInterval(phaseTimer));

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
  } catch (e) {
    error.value = e.message;
  }
}

async function loadRecs() {
  if (!sido.value || loadingRecs.value) return;
  loadingRecs.value = true;
  recError.value = '';
  recs.value = null;
  phase.value = 0;
  clearInterval(phaseTimer);
  phaseTimer = setInterval(() => { if (phase.value < 2) phase.value += 1; }, STEP_MS);
  try {
    const [res] = await Promise.all([
      roomsApi.tasteRecommendations(roomId.value, sido.value, gugun.value),
      wait(MIN_ANIM_MS),
    ]);
    recs.value = res;
  } catch (e) {
    recError.value = e.message;
  } finally {
    clearInterval(phaseTimer);
    loadingRecs.value = false;
  }
}

watch(sido, async (v) => {
  gugun.value = '';
  guguns.value = v && v !== ALL ? await regionsApi.guguns(v).catch(() => []) : [];
});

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
        <RouterLink v-if="me && !me.done" class="btn btn-coral" :to="{ path: '/taste', query: { roomId } }">🎯 나도 테스트하기</RouterLink>
        <RouterLink v-else class="btn btn-sm" :to="{ path: '/taste', query: { roomId } }">내 결과 다시 하기</RouterLink>
      </div>

      <ul class="people">
        <li v-for="m in summary.members" :key="m.userId" :class="{ wait: !m.done }">
          <span class="avatar" :style="m.done ? { background: avatarColor(m.userId || m.userName) } : {}" aria-hidden="true">{{ Array.from(initial(m.userName))[0] }}</span>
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
            <b>✨ AI가 고른 우리 취향 여행지</b>
            <div class="pick-region">
              <select v-model="sido" class="input" aria-label="시도">
                <option :value="ALL">🇰🇷 전국</option>
                <option v-for="s in sidos" :key="s.sidoCode" :value="String(s.sidoCode)">{{ s.sidoName }}</option>
              </select>
              <select v-model="gugun" class="input" aria-label="구군" :disabled="!guguns.length">
                <option value="">전체</option>
                <option v-for="g in guguns" :key="g.gugunCode" :value="String(g.gugunCode)">{{ g.gugunName }}</option>
              </select>
              <button class="btn btn-sm btn-yellow" type="button" :disabled="loadingRecs" @click="loadRecs">
                {{ recs ? '다시 추천받기' : 'AI에게 추천받기' }}
              </button>
            </div>
          </div>
          <p v-if="recError" class="err" role="alert">{{ recError }}</p>
          <ol v-else-if="loadingRecs" class="ai-steps" aria-live="polite" aria-label="AI 추천 진행 단계">
            <li v-for="(t, i) in phaseTexts" :key="t" :class="{ now: i === phase, done: i < phase, todo: i > phase }">
              <span class="ai-dot" aria-hidden="true">{{ i < phase ? '✓' : '' }}</span>{{ t }}<span v-if="i === phase" class="ai-dots" aria-hidden="true">…</span>
            </li>
          </ol>
          <p v-else-if="!recs" class="muted">지역을 고르고 버튼을 누르면 AI가 우리 방 취향에 맞는 여행지를 골라 줘요. 기본은 전국이에요.</p>
          <template v-else>
            <div v-if="recs.aiSummary" class="ai-card">
              <span class="ai-badge" :class="{ plain: !recs.aiGenerated }">{{ recs.aiGenerated ? '✨ AI 분석' : '취향 분석' }}</span>
              <p>{{ recs.aiSummary }}</p>
            </div>
          <ul class="rec-list">
            <li v-for="p in recs.items" :key="p.no">
              <img v-if="p.firstImage1" :src="p.firstImage1" alt="" width="64" height="64" loading="lazy">
              <div class="rec-body">
                <RouterLink :to="`/attractions/${p.no}`"><b>{{ p.title }}</b></RouterLink>
                <small class="muted"><span v-if="p.sidoName" class="sido-name">{{ p.sidoName }}</span>{{ p.addr1 }}</small>
                <p v-if="p.aiReason" class="ai-reason">{{ recs.aiGenerated ? '✨ ' : '' }}{{ p.aiReason }}</p>
                <div class="tags"><span v-for="r in p.reasons" :key="r" class="tag plain">{{ r }}</span></div>
              </div>
              <button class="btn btn-sm" type="button" :disabled="adding === p.no" @click="addWish(p)">＋ 찜</button>
            </li>
            <li v-if="!recs.items.length" class="muted">이 지역엔 추천할 곳이 더 없어요.</li>
          </ul>
          </template>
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
.people { list-style: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 8px; }
.people li { display: flex; align-items: center; gap: 8px; padding: 4px 12px 4px 6px; max-width: 100%; border: 1.5px solid var(--line); border-radius: 999px; background: var(--white); overflow-wrap: anywhere; }
.people li > span:last-child { display: grid; font-size: 14px; }
.people small { color: var(--muted); font-size: 12px; }
.avatar { display: grid; place-items: center; width: 28px; height: 28px; flex: none; border-radius: 50%; background: var(--case-s); font-weight: 800; font-size: 14px; color: var(--navy); }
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
.ai-steps { list-style: none; margin: 0; padding: 14px 16px; display: grid; gap: 10px; background: var(--lining); border: 1.5px dashed var(--line); border-radius: var(--r); }
.ai-steps li { display: flex; align-items: center; gap: 10px; font-weight: 700; font-size: 14px; color: var(--muted); }
.ai-steps li.now { color: var(--ink); }
.ai-steps li.done { color: var(--forest); }
.ai-dot { display: grid; place-items: center; width: 20px; height: 20px; border-radius: 50%; border: 1.5px solid currentColor; font-size: 11px; flex: none; }
.ai-steps li.now .ai-dot { border-style: dashed; animation: aiSpin 1.2s linear infinite; }
.ai-steps li.done .ai-dot { background: var(--forest); color: #fff; }
.ai-dots { animation: aiBlink 1s steps(2, start) infinite; }
@keyframes aiSpin { to { transform: rotate(360deg); } }
@keyframes aiBlink { to { visibility: hidden; } }
.ai-card { position: relative; padding: 14px 16px 12px; border-radius: var(--r-lg); background: var(--white); border: 2px solid transparent;
  background-image: linear-gradient(var(--white), var(--white)), linear-gradient(120deg, var(--coral), var(--mustard), var(--forest)); background-origin: border-box; background-clip: padding-box, border-box; display: grid; gap: 6px; }
.ai-card p { margin: 0; font-size: 15px; line-height: 1.55; }
.ai-badge { justify-self: start; padding: 1px 10px; border-radius: 999px; background: var(--ink); color: #fff; font-size: 12px; font-weight: 800; }
.ai-badge.plain { background: var(--case-s); color: var(--case-d); }
.ai-reason { margin: 2px 0 0; font-size: 13.5px; color: var(--ink); }
.sido-name { display: inline-block; margin-right: 6px; padding: 0 7px; border-radius: 8px; background: var(--case-s); color: var(--case-d); font-size: 11.5px; font-weight: 700; }
.empty-note { text-align: center; padding: 20px; }
.note { text-align: center; }
</style>
