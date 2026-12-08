<script setup>
/*
 * 계획안 탭: 구역 A(새 계획안 만들기) / 구역 B(올라온 계획안 카드) / 구역 C(확정된 계획).
 * 선택된 카드 바로 아래에 공동 편집기가 펼쳐진다.
 */
import { computed, onMounted, ref, useId, watch } from 'vue';
import { useRouter } from 'vue-router';
import http from '@/api/http';
import { useRoomStore } from '@/stores/room';
import { useConfirmStore } from '@/stores/confirm';
import ProposalEditor from './ProposalEditor.vue';
import MemberActionBar from './MemberActionBar.vue';

const props = defineProps({ roomId: String, revision: Number, budget: Number });
// 함께 편집 중이면 true : 방 화면이 대화를 접고 편집기를 넓게 보여 준다
const emit = defineEmits(['editing']);
const router = useRouter();
const room = useRoomStore();
const confirm = useConfirmStore();

const titleId = `${useId()}-proposal-title`;
const copyId = `${useId()}-proposal-copy`;

const board = ref(null);
const selected = ref(null);
const openMenuId = ref(null);
const originals = ref([]);
const originalsLoaded = ref(false);
const original = ref('');
const title = ref('');
const error = ref('');
const busy = ref(false);

const memberCount = computed(() => Math.max(1, room.snapshot?.members?.length || 1));
const confirmedProposal = computed(() => {
  if (!board.value || board.value.status !== 'CONFIRMED') return null;
  return board.value.proposals.find((p) => p.proposalId === board.value.confirmedProposalId) || null;
});

const base = () => `/rooms/${props.roomId}`;
let generation = 0;

async function loadOriginals() {
  if (originalsLoaded.value) return;
  try {
    originals.value = (await http.get('/plans/me')).data || [];
    originalsLoaded.value = true;
  } catch (e) {
    error.value = e.message;
  }
}

async function removeProposal(p) {
  openMenuId.value = null;
  const ok = await confirm.ask({
    title: '계획안을 삭제할까요?',
    message: `'${p.title}' 계획안과 받은 표가 모두 지워져요.`,
    okText: '삭제하기',
    danger: true,
  });
  if (ok) act('delete', '/proposals/' + p.proposalId);
}

async function confirmProposal(p) {
  openMenuId.value = null;
  await act('post', '/confirm', { proposalId: p.proposalId });
}

async function copyProposal() {
  if (!original.value) return;
  await act('post', '/proposals', { planId: Number(original.value) });
  original.value = '';
}

async function reload() {
  const current = ++generation;
  try {
    const { data } = await http.get(`${base()}/proposals`);
    if (current === generation) {
      board.value = data;
      if (!data.proposals.some((p) => p.proposalId === selected.value)) selected.value = null;
    }
  } catch (e) {
    if (current === generation) error.value = e.message;
  }
}

onMounted(() => {
  if (board.value?.status === 'PLANNING') loadOriginals();
});
watch(() => board.value?.status, (status) => {
  if (status === 'PLANNING') loadOriginals();
});
watch(() => [props.roomId, props.revision], reload, { immediate: true });
watch(() => Boolean(selected.value && board.value?.status === 'PLANNING'), (v) => emit('editing', v), { immediate: true });

async function act(method, path, data) {
  if (busy.value) return;
  busy.value = true;
  error.value = '';
  try {
    const result = await http.request({ method, url: base() + path, data });
    if (path === '/proposals') title.value = '';
    if (path === '/takeaway') await router.push({ name: 'plan-view', params: { id: result.data.planId } });
  } catch (e) {
    error.value = e.message;
  } finally {
    await reload();
    busy.value = false;
  }
}

function toggleSelect(id) {
  selected.value = selected.value === id ? null : id;
}

function votePercent(votes) {
  return Math.min(100, Math.round((Number(votes || 0) / memberCount.value) * 100));
}

function isOverBudget(cost) {
  return props.budget != null && Number(cost || 0) > props.budget;
}
</script>

<template>
  <section class="pb" aria-label="여행 계획안">
    <div v-if="error" class="pb-alert" role="alert">{{ error }}</div>

    <template v-if="board">
      <!-- 구역 C: 확정된 계획 (CONFIRMED) -->
      <section v-if="board.status === 'CONFIRMED'" class="pb-section pb-confirmed-zone" aria-label="확정된 계획">
        <div class="pb-sec-head">
          <h2>✅ 확정된 계획</h2>
        </div>
        <article class="pb-card pb-card-confirmed" :class="{ selected: confirmedProposal && selected === confirmedProposal.proposalId }">
          <div class="pb-card-head">
            <div class="pb-title-row">
              <h3>{{ confirmedProposal?.title || '확정된 여행 계획' }}</h3>
              <span class="tag forest">확정</span>
              <span v-if="confirmedProposal" class="tag plain">{{ confirmedProposal.dayCount }}일</span>
              <span v-if="confirmedProposal?.createdByName" class="pb-creator">만든 사람: {{ confirmedProposal.createdByName }}</span>
            </div>
          </div>
          <p v-if="confirmedProposal && budget != null" class="pb-budget" :class="{ over: isOverBudget(confirmedProposal.estimatedCost) }">
            예상 1인 경비 ₩{{ Number(confirmedProposal.estimatedCost).toLocaleString('ko-KR') }} / 예산 ₩{{ budget.toLocaleString('ko-KR') }}
          </p>
          <div class="pb-actions">
            <button
              v-if="confirmedProposal" class="btn btn-sm" type="button"
              @click="toggleSelect(confirmedProposal.proposalId)"
            >
              {{ selected === confirmedProposal.proposalId ? '닫기' : '일정 보기' }}
            </button>
            <button class="btn btn-sm btn-coral" type="button" :disabled="busy" @click="act('post', '/takeaway')">
              내 계획으로 가져가기
            </button>
            <button v-if="board.owner" class="btn btn-sm btn-ghost" type="button" :disabled="busy" @click="act('delete', '/confirm')">
              확정 풀기
            </button>
          </div>
          <div v-if="confirmedProposal && selected === confirmedProposal.proposalId" class="pb-editor-slot">
            <ProposalEditor
              :key="confirmedProposal.proposalId" :room-id="roomId" :proposal-id="confirmedProposal.proposalId"
              :revision="revision" :locked="true"
            />
          </div>
        </article>
      </section>

      <!-- 구역 A: 새 계획안 만들기 (PLANNING) -->
      <section v-if="board.status === 'PLANNING'" class="pb-section pb-create-card" aria-label="새 계획안 만들기">
        <h2>새 계획안 만들기</h2>
        <div class="pb-create-grid">
          <form class="pb-create-col" @submit.prevent="act('post', '/proposals', { title })">
            <h3>✏️ 빈 계획안</h3>
            <label :for="titleId" class="pb-lbl">계획안 제목</label>
            <input
              :id="titleId" v-model.trim="title" name="proposalTitle" class="input"
              maxlength="100" required placeholder="예) 부산 2박 3일 코스"
            >
            <button class="btn btn-sm btn-coral" type="submit" :disabled="busy">만들기</button>
          </form>

          <div class="pb-create-col">
            <h3>📋 내 계획 복사</h3>
            <label :for="copyId" class="pb-lbl">내 여행 계획</label>
            <select :id="copyId" v-model="original" name="originalPlan" class="select" @focus="loadOriginals">
              <option value="">계획을 골라 주세요</option>
              <option v-for="p in originals" :key="p.planId" :value="p.planId">{{ p.title }}</option>
            </select>
            <button class="btn btn-sm" type="button" :disabled="busy || !original" @click="copyProposal">
              복사해서 올리기
            </button>
          </div>

          <div class="pb-create-col pb-ai-col">
            <h3>✨ AI로 만들기</h3>
            <p class="pb-ai-desc">우리 방 상황을 보고 AI가 먼저 말을 걸어요</p>
            <RouterLink class="btn btn-sm btn-yellow" :to="{ name: 'ai', query: { roomId } }">
              AI로 계획안 만들기
            </RouterLink>
          </div>
        </div>
      </section>

      <!-- 구역 B: 올라온 계획안 N -->
      <section class="pb-section" aria-label="올라온 계획안">
        <div class="pb-sec-head">
          <h2>올라온 계획안 <span class="pb-count">{{ board.proposals.length }}</span></h2>
          <MemberActionBar
            v-if="board.status === 'PLANNING' && !board.owner && board.proposals.length"
            topic="CONFIRM" nudge-label="🔔 확정 재촉하기" :show-request="false"
          />
        </div>

        <p v-if="!board.proposals.length" class="pb-empty muted">
          아직 계획안이 없어요. 위에서 하나 만들어 볼까요? 🙂
        </p>

        <div v-else class="pb-list">
          <article
            v-for="p in board.proposals" :key="p.proposalId" class="pb-card"
            :class="{ selected: selected === p.proposalId, confirmed: p.proposalId === board.confirmedProposalId }"
          >
            <div class="pb-card-head">
              <div class="pb-title-row">
                <h3>{{ p.title }}</h3>
                <span v-if="p.proposalId === board.confirmedProposalId" class="tag forest">확정</span>
                <span class="tag plain">{{ p.dayCount }}일</span>
                <span v-if="p.createdByName" class="pb-creator">{{ p.createdByName }}</span>
              </div>
            </div>

            <div class="pb-vote-row">
              <div class="pb-vote-track" aria-hidden="true">
                <span class="pb-vote-fill" :style="{ width: `${votePercent(p.votes)}%` }"></span>
              </div>
              <span class="pb-vote-text">
                <b>{{ p.votes }}표</b>
                <span v-if="p.myVote" class="pb-my-vote">내 표 ✓</span>
              </span>
            </div>

            <p v-if="budget != null" class="pb-budget" :class="{ over: isOverBudget(p.estimatedCost) }">
              예상 1인 경비 ₩{{ Number(p.estimatedCost).toLocaleString('ko-KR') }} / 예산 ₩{{ budget.toLocaleString('ko-KR') }}
            </p>

            <div class="pb-actions">
              <button
                class="btn btn-sm" :class="board.status === 'PLANNING' ? 'btn-coral' : ''" type="button"
                @click="toggleSelect(p.proposalId)"
              >
                {{ selected === p.proposalId ? '닫기' : board.status === 'PLANNING' ? '함께 편집' : '일정 보기' }}
              </button>

              <template v-if="board.status === 'PLANNING'">
                <button
                  class="btn btn-sm" :class="p.myVote ? 'btn-yellow' : ''" type="button"
                  :disabled="busy || Boolean(p.myVote)" @click="act('put', '/vote', { proposalId: p.proposalId })"
                >
                  {{ p.myVote ? '내 표 ✓' : '투표하기' }}
                </button>

                <div class="pb-more-wrap">
                  <button
                    class="btn btn-sm btn-ghost pb-more-btn" type="button" aria-label="계획안 더보기"
                    aria-haspopup="menu" :aria-expanded="openMenuId === p.proposalId"
                    @click="openMenuId = openMenuId === p.proposalId ? null : p.proposalId"
                  >⋯</button>
                  <template v-if="openMenuId === p.proposalId">
                    <div class="pb-menu-back" @click="openMenuId = null"></div>
                    <div class="pb-menu-panel" role="menu" @keydown.esc="openMenuId = null">
                      <button
                        v-if="board.owner" role="menuitem" type="button" :disabled="busy"
                        @click="confirmProposal(p)"
                      >이 안으로 확정</button>
                      <button
                        role="menuitem" type="button" class="danger" :disabled="busy"
                        @click="removeProposal(p)"
                      >계획안 삭제</button>
                    </div>
                  </template>
                </div>
              </template>
            </div>

            <div v-if="selected === p.proposalId && !(board.status === 'CONFIRMED' && confirmedProposal && confirmedProposal.proposalId === p.proposalId)" class="pb-editor-slot">
              <ProposalEditor
                :key="p.proposalId" :room-id="roomId" :proposal-id="p.proposalId"
                :revision="revision" :locked="board.status === 'CONFIRMED'"
              />
            </div>
          </article>
        </div>
      </section>
    </template>
  </section>
</template>

<style scoped>
.pb { display: grid; gap: 18px; }
.pb-alert { background: #fff0ee; border: 2px solid var(--danger); color: var(--danger); border-radius: var(--r); padding: 10px 14px; font-weight: 700; font-size: 14px; }
.pb-section { display: grid; gap: 12px; }
.pb-sec-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.pb-section > h2, .pb-sec-head h2 { font-size: 17px; margin: 0; display: flex; align-items: center; gap: 6px; }
.pb-count { display: inline-grid; place-items: center; min-width: 24px; padding: 0 7px; border-radius: 999px; background: var(--mustard-s); border: 1.5px solid var(--ink); font-size: 13px; }

.pb-create-card { background: var(--white); border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--sh-sm); padding: 16px; }
.pb-create-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.pb-create-col { background: var(--paper); border: 1.5px solid var(--line); border-radius: var(--r); padding: 12px; display: grid; gap: 8px; align-content: start; }
.pb-create-col h3 { font-size: 14px; margin: 0; }
.pb-create-col .btn { justify-self: start; }
.pb-create-col .input, .pb-create-col .select { width: 100%; height: 38px; min-width: 0; }
.pb-lbl { font-size: 12px; font-weight: 700; color: var(--muted); }
.pb-ai-col { background: var(--mustard-s); border-color: var(--ink); }
.pb-ai-desc { margin: 0; font-size: 13px; color: var(--ink); line-height: 1.45; }

.pb-empty { background: var(--cream); border: 2px dashed var(--line); border-radius: var(--r-lg); padding: 26px 16px; text-align: center; margin: 0; }
.pb-list { display: grid; gap: 12px; }

.pb-card { background: var(--white); border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--sh-sm); padding: 16px; display: grid; gap: 10px; }
.pb-card.selected { border-color: var(--coral); box-shadow: 0 0 0 3px var(--coral-s), var(--sh-sm); }
.pb-card.confirmed, .pb-card-confirmed { background: #f4fbf6; border-color: var(--forest); }
.pb-card-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 8px; flex-wrap: wrap; }
.pb-title-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.pb-title-row h3 { font-size: 17px; font-weight: 800; margin: 0; overflow-wrap: anywhere; }
.pb-creator { font-size: 12px; color: var(--muted); font-weight: 600; }

.pb-vote-row { display: flex; align-items: center; gap: 10px; }
.pb-vote-track { flex: 1; height: 10px; background: var(--cream); border: 1.5px solid var(--ink); border-radius: 999px; overflow: hidden; }
.pb-vote-fill { display: block; height: 100%; background: var(--forest); transition: width .2s; }
.pb-vote-text { display: inline-flex; align-items: center; gap: 6px; font-size: 13px; white-space: nowrap; }
.pb-my-vote { font-size: 12px; font-weight: 700; color: var(--forest); background: var(--forest-s); padding: 1px 7px; border-radius: 999px; }

.pb-budget { margin: 0; font-size: 13px; font-weight: 600; color: var(--ink); }
.pb-budget.over { color: var(--danger); }

.pb-actions { display: flex; justify-content: flex-end; align-items: center; gap: 8px; flex-wrap: wrap; }
.pb-more-wrap { position: relative; }
.pb-more-btn { min-width: 34px; padding: 4px 8px; }
.pb-menu-back { position: fixed; inset: 0; z-index: 20; }
.pb-menu-panel { position: absolute; right: 0; top: calc(100% + 4px); z-index: 21; min-width: 150px; display: grid; padding: 6px; background: var(--white); border: var(--bd); border-radius: var(--r); box-shadow: var(--sh-sm); }
.pb-menu-panel button { text-align: left; border: 0; background: none; padding: 8px 10px; border-radius: 8px; font-weight: 600; font-size: 13px; cursor: pointer; }
.pb-menu-panel button:hover:not(:disabled) { background: var(--mustard-s); }
.pb-menu-panel button.danger { color: var(--danger); }

.pb-editor-slot { margin-top: 6px; padding-top: 12px; border-top: 1.5px dashed var(--line); }

@media (max-width: 760px) {
  .pb-create-grid { grid-template-columns: 1fr; }
}
</style>
