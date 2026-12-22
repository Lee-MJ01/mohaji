<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { tasteApi } from '@/api/taste';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import { barPercent, fromAnswerString, leanText, pickedCount, toAnswerString } from '@/utils/taste';
import { keepTasteAnswers, savePendingTaste } from '@/utils/tastePending';
import EmptyBox from '@/components/common/EmptyBox.vue';
import MascotDog from '@/components/common/MascotDog.vue';
import { useCheer, useMascotMotion } from '@/composables/useMascotMotion';

// 여행 취향 밸런스 게임 : 한 문제씩 둘 중 하나 → 6개 축 점수와 유형 이름.
// 결과는 친구·여행방에서 취향을 맞출 때 쓴다.
const confirm = useConfirmStore();
const toast = useToastStore();
const auth = useAuthStore();
const route = useRoute();
const router = useRouter();

const meta = ref(null); // 질문 목록
const profile = ref(null); // 미리보기 또는 저장된 결과
const tastePrompt = computed(() => {
  if (!profile.value) return '';
  const { typeName, tags } = profile.value;
  const tagText = (tags || []).filter(Boolean).join(', ');
  return ("내 여행 취향은 '" + typeName + "' 유형" + (tagText ? '(' + tagText + ')' : '')
    + '이에요. 이 취향에 맞는 국내 여행지 세 곳과 어울리는 일정 아이디어를 추천해 줘').slice(0, 500);
});
const error = ref('');
const mode = ref('loading'); // loading | intro | play | result
const step = ref(0);
const answers = ref([]);
const saving = ref(false);

const questions = computed(() => meta.value?.questions || []);
const q = computed(() => questions.value[step.value]);
const axisOf = (key) => meta.value?.axes.find((a) => a.key === key);
const picked = computed(() => pickedCount(answers.value));
const needMore = computed(() => Math.max(0, (meta.value?.minPicked || 0) - picked.value));
const progress = computed(() => ((step.value + 1) / (questions.value.length || 1)) * 100);
// 뭉치: 이전 문제로 가면 왼쪽을 보고, 결과가 나오면 폴짝 뛴 뒤 앉는다
const facing = ref(1);
watch(step, (now, before) => { facing.value = now < before ? -1 : 1; });
const { cheering, cheer } = useCheer();
const { still } = useMascotMotion();
watch(mode, (value) => { if (value === 'result') cheer(); });

async function load() {
  error.value = '';
  mode.value = 'loading';
  try {
    meta.value = await tasteApi.questions();
    if (auth.isLoggedIn) {
      if (route.query.save === '1') {
        profile.value = await savePendingTaste(tasteApi.save);
        if (profile.value) toast.show('취향 결과를 저장했어요 ✨', 'ok');
        const query = { ...route.query };
        delete query.save;
        if (route.name === 'taste') await router.replace({ query, hash: route.hash });
      }
      if (!profile.value) profile.value = await tasteApi.mine();
    }
    mode.value = profile.value ? 'result' : 'intro';
  } catch (e) {
    if (e.status === 401) { handleApiError(e); return; }
    error.value = e.message || '잠시 후 다시 시도해 주세요.';
  }
}
onMounted(load);

function loginAndSave() {
  try {
    keepTasteAnswers(profile.value.answers);
    router.push({ name: 'login', query: { redirect: '/taste?save=1' } });
  } catch {
    toast.show('이 브라우저에서는 답을 잠시 저장할 수 없어요.', 'err');
  }
}

function start(keep = false) {
  answers.value = keep && profile.value ? fromAnswerString(profile.value.answers) : [];
  step.value = 0;
  mode.value = 'play';
}

async function choose(v) {
  if (saving.value) return;
  answers.value[step.value] = v;
  if (step.value < questions.value.length - 1) { step.value += 1; return; }
  if (needMore.value > 0) {
    toast.show(`${needMore.value}개만 더 골라 주세요. '상관없어요'가 너무 많아요.`, 'err');
    step.value = answers.value.findIndex((a) => a !== 'A' && a !== 'B');
    return;
  }
  saving.value = true;
  try {
    const payload = toAnswerString(answers.value, questions.value.length);
    profile.value = await (auth.isLoggedIn ? tasteApi.save(payload) : tasteApi.preview(payload));
    mode.value = 'result';
  } catch (e) {
    handleApiError(e);
  } finally {
    saving.value = false;
  }
}

function back() {
  if (step.value > 0) step.value -= 1;
  else mode.value = profile.value ? 'result' : 'intro';
}

async function reset() {
  const ok = await confirm.ask({ title: '취향 결과를 지울까요?', message: '친구·여행방에서도 내 취향이 빠져요.', okText: '지우기', danger: true });
  if (!ok) return;
  try {
    await tasteApi.reset();
    profile.value = null;
    mode.value = 'intro';
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <main id="taste" class="wrap">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">둘 중 하나!</span>여행 취향 테스트</h1>
        <p>밸런스 게임 {{ questions.length || 12 }}문제로 내 여행 스타일을 알아봐요. 친구와 여행을 짤 때 서로의 취향을 맞추는 데 써요.</p>
      </div>
      <RouterLink v-if="typeof route.query.roomId === 'string' && route.query.roomId"
                  class="btn" :to="{ name: 'room', params: { id: route.query.roomId }, query: { tab: 'taste' } }">
        여행방 취향으로 돌아가기
      </RouterLink>
    </div>

    <EmptyBox v-if="error" em="😢" title="취향 테스트를 불러오지 못했어요" :desc="error">
      <button class="btn" type="button" @click="load">다시 시도</button>
    </EmptyBox>
    <div v-else-if="mode === 'loading'" class="skeleton" style="height:320px;border-radius:var(--r-lg)"></div>

    <section v-else-if="mode === 'intro'" class="panel intro">
      <MascotDog pose="wave" :size="96" />
      <b class="big">🎯 나는 어떤 여행자일까?</b>
      <p class="muted">고민하지 말고 먼저 끌리는 쪽을 골라 주세요. 정말 둘 다 좋으면 "상관없어요"도 괜찮아요.</p>
      <button class="btn btn-coral" type="button" @click="start()">시작하기</button>
    </section>

    <section v-else-if="mode === 'play' && q" class="panel play" aria-live="polite">
      <div class="trail" aria-hidden="true">
        <span class="trail-dog" :class="{ still }" :style="{ left: `${progress}%`, transform: `translateX(-${progress}%) scaleX(${facing})` }">
          <MascotDog pose="walk" :size="48" />
        </span>
      </div>
      <div class="progress" :aria-label="`${step + 1} / ${questions.length}`">
        <span :style="{ width: `${progress}%` }"></span>
      </div>
      <small class="muted">{{ step + 1 }} / {{ questions.length }}</small>
      <b class="ask">여행 가서 더 끌리는 쪽은?</b>
      <div class="vs">
        <button type="button" class="pick" :class="{ on: answers[step] === 'A' }" :disabled="saving" @click="choose('A')">
          <span class="em" aria-hidden="true">{{ q.emojiA }}</span>{{ q.a }}
        </button>
        <span class="vs-mark" aria-hidden="true">VS</span>
        <button type="button" class="pick" :class="{ on: answers[step] === 'B' }" :disabled="saving" @click="choose('B')">
          <span class="em" aria-hidden="true">{{ q.emojiB }}</span>{{ q.b }}
        </button>
      </div>
      <div class="play-foot">
        <button class="link" type="button" :disabled="saving" @click="back">← 이전</button>
        <button class="link" type="button" :class="{ on: answers[step] === '-' }" :disabled="saving" @click="choose('-')">상관없어요</button>
      </div>
      <p v-if="saving" class="muted" role="status">결과를 계산하는 중…</p>
    </section>

    <section v-else-if="mode === 'result' && profile" class="result">
      <div v-if="!auth.isLoggedIn" class="panel card guest-save">
        <p>로그인하면 결과를 저장하고 친구·여행방에서 취향을 맞춰 볼 수 있어요.</p>
        <button class="btn btn-coral" type="button" @click="loginAndSave">로그인하고 저장하기</button>
      </div>
      <div class="panel card">
        <MascotDog :pose="cheering && !still ? 'jump' : 'sit'" :size="96" />
        <small class="muted">나의 여행 유형</small>
        <b class="type">{{ profile.typeName }}</b>
        <div class="tags"><span v-for="t in profile.tags" :key="t" class="tag">{{ t }}</span></div>
      </div>
      <div class="panel axes">
        <div v-for="a in meta.axes" :key="a.key" class="axis">
          <div class="axis-head">
            <span>{{ a.left }}</span>
            <b>{{ leanText(a, profile.scores[a.key]) }}</b>
            <span>{{ a.right }}</span>
          </div>
          <div class="track"><span class="dot" :style="{ left: `${barPercent(profile.scores[a.key])}%` }"></span></div>
        </div>
      </div>
      <div class="result-acts">
        <RouterLink class="btn btn-coral" :to="{ path: '/ai', query: { q: tastePrompt, send: '1' } }">🧭 이 취향으로 여행 추천받기</RouterLink>
        <button class="btn" type="button" @click="start(true)">다시 하기</button>
        <template v-if="auth.isLoggedIn">
          <RouterLink class="btn btn-yellow" to="/friends">👥 친구</RouterLink>
          <RouterLink v-if="typeof route.query.roomId === 'string' && route.query.roomId" class="btn btn-yellow"
                      :to="{ name: 'room', params: { id: route.query.roomId }, query: { tab: 'taste' } }">이 여행방 취향으로 돌아가기</RouterLink>
          <RouterLink v-else class="btn btn-yellow" to="/rooms">여행방에서 같이 짜기</RouterLink>
          <button class="link danger" type="button" @click="reset">결과 지우기</button>
        </template>
      </div>
    </section>
  </main>
</template>

<style scoped>
.guest-save { justify-items: start; }
.intro { display: grid; gap: 12px; justify-items: start; padding: 28px; }
.big { font-family: var(--disp); font-weight: 400; font-size: 26px; }
.play { display: grid; gap: 10px; padding: 24px; max-width: 760px; margin: 0 auto; }
.trail { position: relative; height: 48px; margin-bottom: -8px; }
.trail-dog { position: absolute; bottom: 0; line-height: 0; transition: left .25s, transform .25s; }
.trail-dog.still { transition: none; }
.progress { height: 10px; border: var(--bd); border-radius: 999px; background: var(--white); overflow: hidden; }
.progress span { display: block; height: 100%; background: var(--mustard); transition: width .25s; }
.ask { font-family: var(--disp); font-weight: 400; font-size: 24px; text-align: center; margin-top: 8px; }
.vs { display: grid; grid-template-columns: 1fr auto 1fr; gap: 14px; align-items: stretch; }
.pick { display: grid; gap: 10px; place-items: center; min-height: 170px; padding: 18px; border: var(--bd); border-radius: var(--r-lg); background: var(--white); box-shadow: var(--sh-sm); font: inherit; font-weight: 700; font-size: 18px; cursor: pointer; transition: translate var(--t) var(--spring); text-align: center; }
.pick:hover:not(:disabled) { translate: 0 -3px; background: var(--mustard-s); }
.pick.on { background: var(--mustard); }
.pick .em { font-size: 44px; line-height: 1; }
.vs-mark { align-self: center; font-family: var(--disp); font-size: 22px; color: var(--coral); }
.play-foot { display: flex; justify-content: space-between; }
.link { border: 0; background: none; color: var(--muted); text-decoration: underline; cursor: pointer; font: inherit; font-size: 14px; }
.link.on { color: var(--ink); font-weight: 700; }
.link.danger { color: var(--danger); }
.result { display: grid; gap: 18px; max-width: 760px; margin: 0 auto; }
.card { display: grid; gap: 6px; justify-items: center; text-align: center; padding: 26px; }
.type { font-family: var(--disp); font-weight: 400; font-size: clamp(26px, 4vw, 36px); color: var(--ink); }
.tags { display: flex; gap: 6px; flex-wrap: wrap; justify-content: center; }
.axes { display: grid; gap: 16px; padding: 22px; }
.axis-head { display: flex; justify-content: space-between; align-items: baseline; font-size: 13px; color: var(--muted); }
.axis-head b { color: var(--ink); font-size: 14px; }
.track { position: relative; height: 10px; margin-top: 6px; border: var(--bd); border-radius: 999px; background: linear-gradient(90deg, var(--sky-s), var(--white) 50%, var(--case-s)); }
.dot { position: absolute; top: 50%; width: 20px; height: 20px; border: var(--bd); border-radius: 50%; background: var(--mustard); transform: translate(-50%, -50%); }
.result-acts { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; justify-content: center; }
@media (prefers-reduced-motion: reduce) {
  .pick:hover:not(:disabled) { translate: none; }
  .trail-dog { transition: none; }
}
@media (max-width: 560px) {
  .vs { grid-template-columns: 1fr; }
  .vs-mark { justify-self: center; }
  .pick { min-height: 120px; font-size: 16px; }
}
</style>
