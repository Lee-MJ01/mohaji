<script setup>
/*
 * 우리 성향 탭: 멤버별 취향·궁합·조율 팁(기본 표시, AI 호출 없음).
 * "✨ 우리에게 맞는 여행지 추천받기"를 누를 때만 공용 AiAssistPanel(inline)을 열어 추천을 받는다.
 */
import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { barPercent } from '@/utils/taste';
import { formatWon, shortDay } from '@/utils/room';
import AiAssistPanel from '@/components/ai/AiAssistPanel.vue';

const DEFAULT_QUERY = '우리 성향에 모두 잘 맞는 여행지와 활동';
const ROOM_CHIPS = [
  '우리 성향에 모두 잘 맞는 여행지와 활동',
  '다 같이 가기 좋은 맛집·카페',
  '여유롭게 쉬기 좋은 명소',
  '사진 찍기 좋은 핫플',
];

const room = useRoomStore();
const toast = useToastStore();

const snap = computed(() => room.snapshot);
const r = computed(() => snap.value.room);
const roomId = computed(() => r.value.roomId);

const loading = ref(true);
const error = ref('');
const data = ref(null);
const nudging = ref(false);
const showRecommend = ref(false);
const panelRef = ref(null);
const addingWishNo = ref(null);

const memberKey = computed(() => (snap.value?.members || []).map((m) => m.userId).join(','));
const typedMembers = computed(() => (data.value?.members || []).filter((m) => !!m.typeName));
const axes = computed(() => data.value?.axes || [
  { key: 'pace', left: '여유', right: '빡빡', label: '일정 속도' },
  { key: 'active', left: '힐링', right: '액티브', label: '활동 강도' },
  { key: 'nature', left: '도시', right: '자연', label: '여행 배경' },
  { key: 'food', left: '구경', right: '먹방', label: '식도락 비중' },
  { key: 'culture', left: '트렌드', right: '역사·문화', label: '관심 테마' },
  { key: 'budget', left: '가성비', right: '플렉스', label: '소비 성향' },
]);

const wishedNos = computed(() => (snap.value?.wishes || []).map((w) => w.attractionNo));

const missingNotice = computed(() => {
  const noRegion = !data.value?.region?.sidoCode;
  const noBudget = r.value.budgetPerPerson == null;
  if (noRegion && noBudget) return '지역·예산이 아직 없어서 전국에서 골랐어요.';
  if (noRegion) return '지역이 아직 없어서 전국에서 골랐어요.';
  if (noBudget) return '1인 예산이 아직 미정이라 예산 제한 없이 골랐어요.';
  return '';
});

const recommendContext = computed(() => {
  const parts = [];
  const count = snap.value?.members?.length || 0;
  if (count) parts.push(`멤버 ${count}명.`);
  if (typedMembers.value.length) {
    const tasteList = typedMembers.value.map((m) => {
      const tags = (m.tags || []).slice(0, 2).map((t) => String(t).replace(/^#/, ''));
      return `${m.userName}(${tags.length ? tags.join('·') : m.typeName})`;
    });
    parts.push(`성향: ${tasteList.join(', ')}.`);
  }
  const conflicts = data.value?.conflicts || [];
  if (conflicts.length) {
    parts.push(`갈리는 점: ${conflicts.map((c) => c.label).join('·')}.`);
  }
  if (r.value.budgetPerPerson != null) {
    parts.push(`1인 예산 ${formatWon(r.value.budgetPerPerson)}.`);
  }
  if (r.value.tripStart) {
    const dt = r.value.tripStart === r.value.tripEnd
      ? shortDay(r.value.tripStart)
      : `${shortDay(r.value.tripStart)}~${shortDay(r.value.tripEnd)}`;
    parts.push(`날짜 ${dt}.`);
  }
  return {
    sidoCode: data.value?.region?.sidoCode ?? null,
    excludeNos: wishedNos.value,
    contextNote: parts.join(' ').slice(0, 300),
    limit: 6,
  };
});

async function load() {
  loading.value = true;
  error.value = '';
  try {
    data.value = await roomsApi.tastes(roomId.value);
  } catch (e) {
    error.value = e?.message || '성향 정보를 불러오지 못했어요.';
  } finally {
    loading.value = false;
  }
}

onMounted(load);
watch(memberKey, (next, prev) => {
  if (prev && next !== prev) load();
});

async function nudgeTaste() {
  if (nudging.value) return;
  nudging.value = true;
  try {
    await roomsApi.nudge(roomId.value, 'TASTE');
    toast.show('아직 테스트를 안 한 분들께 살짝 부탁했어요!', 'ok');
  } catch (e) {
    toast.show(e?.message || '잠시 뒤에 다시 눌러 주세요.', 'err');
  } finally {
    nudging.value = false;
  }
}

async function requestRecommend() {
  showRecommend.value = true;
  await nextTick();
  panelRef.value?.ask(DEFAULT_QUERY);
}

async function addWish(item) {
  if (addingWishNo.value != null) return;
  addingWishNo.value = item.attractionNo;
  try {
    const memo = item.reason ? String(item.reason).slice(0, 100) : null;
    const wish = await roomsApi.addWish(roomId.value, item.attractionNo, memo);
    room.applyEvent({ type: 'WISH_ADDED', roomId: roomId.value, payload: { wish } });
    toast.show(`'${item.name}'을(를) 찜에 담았어요!`, 'ok');
  } catch (e) {
    toast.show(e?.message || '찜에 담지 못했어요.', 'err');
  } finally {
    addingWishNo.value = null;
  }
}

const levelTone = (level) => {
  if (level === '찰떡') return 'forest';
  if (level === '잘 맞음') return 'yellow';
  if (level === '조율 필요') return 'coral';
  return 'plain';
};
</script>

<template>
  <div class="tm">
    <div v-if="loading" class="sk-card skeleton" style="height:180px"></div>

    <section v-else-if="error" class="tm-box" role="alert">
      <p class="err">{{ error }}</p>
      <button class="btn btn-sm" type="button" @click="load">다시 불러오기</button>
    </section>

    <template v-else-if="data">
      <!-- 맨 위 큰 카드: 방 궁합 점수 + 조율 팁 -->
      <section class="tm-hero" aria-label="우리 방 성향 궁합">
        <div class="tm-score-wrap">
          <div class="tm-circle" :class="levelTone(data.overall?.level)">
            <b v-if="data.overall?.score != null" class="tm-num">{{ data.overall.score }}<small>점</small></b>
            <b v-else class="tm-num tm-empty-num">?</b>
          </div>
          <div class="tm-hero-info">
            <div class="tm-hero-head">
              <h2>우리 방 궁합</h2>
              <span class="tag" :class="levelTone(data.overall?.level)">{{ data.overall?.level }}</span>
            </div>
            <p class="muted tm-sub">
              {{ typedMembers.length }} / {{ data.members.length }}명이 취향 테스트를 완료했어요.
            </p>
            <div v-if="data.agreements?.length || data.conflicts?.length" class="tm-badges">
              <span v-for="a in data.agreements" :key="`a-${a.axis}`" class="tm-pill good">
                ✓ 잘 맞음 · {{ a.label }}
              </span>
              <span v-for="c in data.conflicts" :key="`c-${c.axis}`" class="tm-pill diff">
                ⚡ 조율 필요 · {{ c.label }} ({{ c.lowName }} ↔ {{ c.highName }})
              </span>
            </div>
          </div>
        </div>

        <ul v-if="data.tips?.length" class="tm-tips">
          <li v-for="(tip, idx) in data.tips" :key="idx">💡 {{ tip }}</li>
        </ul>
      </section>

      <!-- 멤버 카드 격자 -->
      <section class="tm-sec" aria-label="멤버별 취향">
        <h3>멤버별 취향</h3>
        <div class="tm-grid">
          <article v-for="m in data.members" :key="m.userId" class="tm-card">
            <header class="tm-card-head">
              <b>{{ m.userName }}</b>
              <span v-if="m.userId === room.myId" class="tag plain">나</span>
            </header>

            <template v-if="m.typeName">
              <p class="tm-type">{{ m.typeName }}</p>
              <div v-if="m.tags?.length" class="tm-tags">
                <span v-for="t in m.tags" :key="t" class="tag">{{ t }}</span>
              </div>
              <div class="tm-axes">
                <div v-for="a in axes" :key="a.key" class="tm-axis">
                  <div class="tm-axis-lbl">
                    <span>{{ a.left }}</span>
                    <span>{{ a.right }}</span>
                  </div>
                  <div class="tm-track" :title="`${a.label}: ${a.left} ↔ ${a.right}`">
                    <span class="tm-mid" aria-hidden="true"></span>
                    <span class="tm-dot" :style="{ left: `${barPercent(m.scores?.[a.key] ?? 0)}%` }"></span>
                  </div>
                </div>
              </div>
            </template>

            <div v-else class="tm-none">
              <p class="muted">아직 취향 테스트를 안 했어요</p>
              <RouterLink v-if="m.userId === room.myId" class="btn btn-sm btn-coral" to="/taste">
                지금 해 보기 →
              </RouterLink>
              <button
                v-else-if="!room.isOwner" class="btn btn-sm" type="button"
                :disabled="nudging" @click="nudgeTaste"
              >🔔 재촉하기</button>
            </div>
          </article>
        </div>
      </section>

      <!-- 3명 이상일 때 쌍 궁합 목록 -->
      <section v-if="typedMembers.length >= 3 && data.pairs?.length" class="tm-box" aria-label="둘씩 궁합">
        <h3>둘씩 궁합</h3>
        <ul class="tm-pairs">
          <li v-for="(p, i) in data.pairs" :key="i" class="tm-pair">
            <span>{{ p.a }} × {{ p.b }}</span>
            <b>{{ p.score }}점</b>
          </li>
        </ul>
      </section>

      <!-- 요청 시 여행지 추천 (버튼 누를 때만 호출) -->
      <section class="tm-box tm-rec" aria-label="우리에게 맞는 여행지 추천">
        <div class="tm-rec-head">
          <div>
            <h3>우리에게 맞는 여행지 추천</h3>
            <p class="muted">
              <template v-if="data.region?.sidoName">
                계획안 지역(<b>{{ data.region.sidoName }}</b>)과 우리 성향을 바탕으로 골라 드려요.
              </template>
              <template v-else>
                우리 성향과 예산을 바탕으로 어울리는 여행지를 골라 드려요.
              </template>
            </p>
          </div>
          <button class="btn btn-coral" type="button" @click="requestRecommend">
            ✨ 우리에게 맞는 여행지 추천받기
          </button>
        </div>

        <template v-if="showRecommend">
          <p v-if="missingNotice" class="tm-notice">{{ missingNotice }}</p>
          <AiAssistPanel
            ref="panelRef"
            page="room"
            :inline="true"
            title="우리 성향 맞춤 여행지"
            placeholder="예) 바다 보면서 맛집도 가는 코스"
            submit-label="✨ 다시 고르기"
            action-label="찜에 담기"
            :chips="ROOM_CHIPS"
            :context="recommendContext"
            :added-nos="wishedNos"
            @action="addWish"
          />
        </template>
      </section>
    </template>
  </div>
</template>

<style scoped>
.tm { display: grid; gap: 16px; }
.tm-hero, .tm-box { background: var(--white); border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--sh-sm); padding: 18px; display: grid; gap: 12px; }
.tm-score-wrap { display: flex; align-items: center; gap: 16px; flex-wrap: wrap; }
.tm-circle { width: 88px; height: 88px; border-radius: 50%; border: var(--bd); display: grid; place-items: center; background: var(--cream); flex: none; }
.tm-circle.forest { background: var(--forest-s); }
.tm-circle.yellow { background: var(--mustard-s); }
.tm-circle.coral { background: var(--coral-s); }
.tm-num { font-family: var(--disp); font-size: 28px; line-height: 1; color: var(--ink); }
.tm-num small { font-size: 14px; margin-left: 1px; }
.tm-empty-num { font-size: 30px; color: var(--muted); }
.tm-hero-info { flex: 1; min-width: 200px; display: grid; gap: 6px; }
.tm-hero-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.tm-hero-head h2 { margin: 0; font-size: 20px; }
.tm-sub { margin: 0; font-size: 13px; }
.tm-badges { display: flex; flex-wrap: wrap; gap: 6px; }
.tm-pill { display: inline-flex; align-items: center; padding: 2px 10px; border-radius: 999px; font-size: 12px; font-weight: 700; border: 1.5px solid var(--ink); }
.tm-pill.good { background: var(--forest-s); }
.tm-pill.diff { background: var(--coral-s); }
.tm-tips { list-style: none; margin: 0; padding: 12px 14px; background: var(--paper); border: 1.5px solid var(--line); border-radius: var(--r); display: grid; gap: 6px; font-size: 14px; line-height: 1.45; }

.tm-sec { display: grid; gap: 10px; }
.tm-sec h3, .tm-box h3 { margin: 0; font-size: 16px; }
.tm-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.tm-card { background: var(--white); border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--sh-sm); padding: 14px; display: grid; gap: 8px; align-content: start; }
.tm-card-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; font-size: 15px; }
.tm-type { margin: 0; font-family: var(--disp); font-size: 18px; color: var(--ink); }
.tm-tags { display: flex; flex-wrap: wrap; gap: 4px; }
.tm-axes { display: grid; gap: 8px; margin-top: 2px; }
.tm-axis { display: grid; gap: 3px; }
.tm-axis-lbl { display: flex; justify-content: space-between; font-size: 11px; color: var(--muted); font-weight: 700; }
.tm-track { position: relative; height: 8px; border: 1.5px solid var(--ink); border-radius: 999px; background: linear-gradient(90deg, var(--sky-s), var(--white) 50%, var(--coral-s, #ffd9cf)); }
.tm-mid { position: absolute; left: 50%; top: -2px; bottom: -2px; width: 1.5px; background: var(--line); transform: translateX(-50%); }
.tm-dot { position: absolute; top: 50%; width: 14px; height: 14px; border: 1.5px solid var(--ink); border-radius: 50%; background: var(--mustard); transform: translate(-50%, -50%); }

.tm-none { display: grid; gap: 8px; justify-items: start; padding: 10px 0 2px; font-size: 13px; }
.tm-none p { margin: 0; }

.tm-pairs { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(160px, 1fr)); gap: 8px; }
.tm-pair { display: flex; justify-content: space-between; align-items: center; gap: 8px; background: var(--paper); border: 1.5px solid var(--line); border-radius: var(--r); padding: 8px 12px; font-size: 13px; }

.tm-rec-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
.tm-rec-head p { margin: 4px 0 0; font-size: 13px; }
.tm-notice { margin: 0; font-size: 13px; color: var(--muted); background: var(--cream); padding: 6px 10px; border-radius: var(--r); }

@media (max-width: 640px) {
  .tm-grid { grid-template-columns: 1fr; }
}
</style>
