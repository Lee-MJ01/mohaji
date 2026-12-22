<script setup>
/*
 * 여행방 "계획안" 탭 : 계획안 카드(투표·확정·삭제) + 고른 안 함께 편집 / 확정된 안 일정·지도 보기.
 * 누가 어느 안을 보고 있는지(👀)는 실시간 연결의 PRESENCE 로 받고, 내가 보는 안은 'viewing' 으로 알린다.
 */
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import ProposalEditor from './ProposalEditor.vue';
import MemberActionBar from './MemberActionBar.vue';
import http from '@/api/http';
import { useRoomStore } from '@/stores/room';
import { useConfirmStore } from '@/stores/confirm';
import { won } from '@/utils/format';

// costRevision : 계획안 경비 값만 바뀜(PROPOSAL_COST) — 목록만 다시 받고 열린 편집기는 그대로 둔다
const props = defineProps({ roomId: String, revision: Number, costRevision: Number, budget: Number });
// editing : 함께 편집 중이면 true (방 화면이 대화를 접고 편집기를 넓게) · viewing : 지금 보는 계획안 번호(없으면 null)
const emit = defineEmits(['editing', 'viewing']);
const router = useRouter();
const room = useRoomStore();
const confirm = useConfirmStore();
const board = ref(null);
const selected = ref(null);
const originals = ref([]);
const original = ref('');
const title = ref('');
const error = ref('');
const busy = ref(false);
const base = () => `/rooms/${props.roomId}`;
let generation = 0;

// 방장·공동 방장은 확정·확정 풀기를 할 수 있다 (옛 응답은 owner 로 대신 판단)
const canManage = computed(() => board.value?.canManage ?? !!board.value?.owner);
const planning = computed(() => board.value?.status === 'PLANNING');
const memberCount = computed(() => room.snapshot?.members?.length || 1);
const wishes = computed(() => room.snapshot?.wishes || []);
const current = computed(() => board.value?.proposals.find((p) => p.proposalId === selected.value) || null);
const confirmed = computed(() => board.value?.proposals.find((p) => p.proposalId === board.value?.confirmedProposalId) || null);
const topVotes = computed(() => Math.max(0, ...(board.value?.proposals || []).map((p) => p.votes)));

/** 계획안 번호 → 지금 그 안을 보고 있는 다른 멤버 이름 */
const viewers = computed(() => {
  const out = {};
  const names = Object.fromEntries((room.snapshot?.members || []).map((m) => [m.userId, m.userName]));
  Object.entries(room.snapshot?.viewing || {}).forEach(([uid, pid]) => {
    if (uid === room.myId || !names[uid]) return;
    (out[pid] ||= []).push(names[uid]);
  });
  return out;
});

async function loadOriginals() {
  try { originals.value = (await http.get('/plans/me')).data; }
  catch (e) { error.value = e.message; }
}

async function reload() {
  const seq = ++generation;
  try {
    const { data } = await http.get(`${base()}/proposals`);
    if (seq === generation) {
      board.value = data;
      if (!data.proposals.some((p) => p.proposalId === selected.value)) selected.value = null;
      // 확정·확정 풀기 알림(PROPOSALS_CHANGED)은 내용이 비어 있어 방 머리글의 "계획 중/확정"을 여기서 맞춘다
      const r = room.snapshot?.room;
      if (r) { r.status = data.status; if ('confirmedProposalId' in r) r.confirmedProposalId = data.confirmedProposalId; }
    }
  } catch (e) {
    if (seq === generation) error.value = e.message;
  }
}
watch(() => [props.roomId, props.revision, props.costRevision], reload, { immediate: true });
watch(() => Boolean(selected.value && planning.value), (v) => emit('editing', v), { immediate: true });
watch(selected, (v) => emit('viewing', v ?? null), { immediate: true });
onBeforeUnmount(() => { emit('viewing', null); emit('editing', false); });

async function act(method, path, data) {
  if (busy.value) return;
  busy.value = true;
  error.value = '';
  try {
    const result = await http.request({ method, url: base() + path, data });
    if (path === '/proposals') { title.value = ''; original.value = ''; }
    if (path === '/takeaway') await router.push({ name: 'plan-view', params: { id: result.data.planId } });
  } catch (e) {
    error.value = e.message;
  } finally {
    await reload();
    busy.value = false;
  }
}
async function removeProposal(p) {
  const ok = await confirm.ask({ title: `'${p.title}' 계획안을 지울까요?`, message: '받은 표도 함께 사라지고 되돌릴 수 없어요.', okText: '삭제', danger: true });
  if (ok) act('delete', '/proposals/' + p.proposalId);
}
const md = (d) => (d ? `${Number(String(d).slice(5, 7))}/${Number(String(d).slice(8, 10))}` : '');
const dateText = (p) => (p.startDate ? (p.endDate && p.endDate !== p.startDate ? `${md(p.startDate)}~${md(p.endDate)}` : md(p.startDate)) : '날짜 미정');
async function confirmProposal(p) {
  // 빈 안을 확정하면 일정·지도에서야 비어 있는 걸 알게 되니 미리 막는다 (서버도 막음)
  if (p.placeCount === 0) {
    error.value = `'${p.title}'에 담긴 장소가 없어 확정할 수 없어요. '함께 편집'에서 장소를 먼저 담아 주세요.`;
    return;
  }
  const summary = `여행 날짜 ${dateText(p)} · ${p.dayCount}일 · 장소 ${p.placeCount ?? '?'}곳`;
  const ok = await confirm.ask({ title: `'${p.title}' 안으로 확정할까요?`, message: `${summary}
확정하면 계획안 편집과 투표가 멈춰요. 방장이나 공동 방장은 언제든 확정을 풀 수 있어요.`, okText: '확정' });
  if (ok) act('post', '/confirm', { proposalId: p.proposalId });
}
const toggle = (p) => { selected.value = selected.value === p.proposalId ? null : p.proposalId; };
/** 1인 경비 = 장소 + 도시 간 교통 + 시내 교통 + 주차(추정) — 개인 계획과 같은 규칙 (utils/planCost) */
const costText = (p) => (Number(p.estimatedCost) > 0 ? `1인 경비 ${Number(p.parkingCost) > 0 ? '약 ' : ''}${won(Number(p.estimatedCost))}` : '경비 미입력');
</script>

<template>
  <section class="pb" aria-label="여행 계획안">
    <p v-if="error" class="pb-error" role="alert">{{ error }}</p>
    <div v-if="!board" class="sk-card skeleton" style="height:140px"></div>

    <!-- 고른 안 : 목록 대신 편집기(계획 중) 또는 일정·지도(확정) -->
    <template v-else-if="current">
      <div class="pb-bar">
        <button type="button" class="btn btn-sm" @click="selected = null">← 계획안 목록</button>
        <div class="pb-bar-title">
          <b>{{ current.title }}</b>
          <span class="tag" :class="{ forest: !planning }">
            <span v-if="!planning" aria-hidden="true">✓</span>
            {{ planning ? '함께 편집 중' : '확정' }}
          </span>
        </div>
        <span v-if="viewers[current.proposalId]" class="pb-viewers" :title="viewers[current.proposalId].join(', ') + '님도 이 안을 보고 있어요'">
          👀 {{ viewers[current.proposalId].join(', ') }}님도 보는 중
        </span>
        <span v-else class="pb-viewers muted">지금은 나만 보고 있어요</span>
      </div>
      <ProposalEditor :key="selected" :room-id="roomId" :proposal-id="selected" :revision="revision" :locked="!planning" :wishes="wishes" />
    </template>

    <template v-else>
      <!-- 확정 알림 -->
      <div v-if="!planning" class="pb-confirmed">
        <div>
          <p class="pb-kicker">✅ 일정이 확정됐어요</p>
          <h3>{{ confirmed?.title || '확정된 계획안' }}</h3>
          <p class="muted">이제 각자 내 계획으로 가져가 출발지·교통편을 더해 보세요.</p>
        </div>
        <div class="pb-actions">
          <button v-if="confirmed" type="button" class="btn btn-sm" @click="toggle(confirmed)">🗺️ 일정·지도 보기</button>
          <button type="button" class="btn btn-sm btn-coral" :disabled="busy" @click="act('post', '/takeaway')">내 계획으로 가져가기</button>
          <button v-if="canManage" type="button" class="btn btn-sm btn-danger" :disabled="busy" @click="act('delete', '/confirm')">확정 풀기</button>
        </div>
      </div>

      <!-- 새 계획안 -->
      <div v-if="planning" class="pb-new">
        <form class="pb-create" @submit.prevent="act('post', '/proposals', { title })">
          <input v-model.trim="title" class="input" maxlength="100" required placeholder="새 계획안 제목 (예: 바다 위주 A안)" aria-label="계획안 제목">
          <button class="btn btn-coral" :disabled="busy || !title">＋ 만들기</button>
        </form>
        <div class="pb-more">
          <details @toggle="($event.target.open && loadOriginals())">
            <summary>📋 내 계획에서 복사</summary>
            <div class="pb-copy">
              <select v-model="original" class="select" aria-label="복사할 내 여행 계획">
                <option value="">계획 고르기</option>
                <option v-for="p in originals" :key="p.planId" :value="p.planId">{{ p.title }}</option>
              </select>
              <button type="button" class="btn btn-sm" :disabled="busy || !original" @click="act('post', '/proposals', { planId: original })">복사해서 제안</button>
            </div>
          </details>
          <RouterLink class="pb-ai" :to="{ name: 'ai', query: { roomId } }">🤖 AI로 계획안 만들기</RouterLink>
        </div>
      </div>

      <div v-if="!board.proposals.length" class="pb-empty">
        <p class="em">🗺️</p>
        <p><b>아직 계획안이 없어요</b></p>
        <p class="muted">제목만 정해 빈 안을 만들거나, 내 계획·AI 초안을 복사해 제안해 보세요.</p>
      </div>

      <div v-else class="pb-grid">
        <article
          v-for="p in board.proposals" :key="p.proposalId" class="pb-card"
          :class="{ win: p.proposalId === board.confirmedProposalId, mine: p.myVote }"
        >
          <header>
            <h3>{{ p.title }}</h3>
            <span v-if="p.proposalId === board.confirmedProposalId" class="tag forest"><span aria-hidden="true">✓</span> 확정</span>
            <span v-else-if="planning && p.votes && p.votes === topVotes" class="tag">1위</span>
          </header>
          <p class="pb-meta"><template v-if="p.createdByName">{{ p.createdByName }} · </template>{{ p.dayCount }}일 · 장소 {{ p.placeCount ?? 0 }}곳 · {{ costText(p) }}<template v-if="budget != null"> · 1인 예산 {{ won(budget) }}</template></p>
          <div class="pb-votes" :aria-label="`${memberCount}명 중 ${p.votes}명 투표`">
            <div class="bar"><i :style="{ width: Math.min(100, (p.votes / memberCount) * 100) + '%' }"></i></div>
            <span>{{ p.votes }}/{{ memberCount }}표<template v-if="p.myVote"> · 내 표</template></span>
          </div>
          <p v-if="viewers[p.proposalId]" class="pb-viewers">👀 {{ viewers[p.proposalId].join(', ') }}님이 보는 중</p>
          <div class="pb-actions">
            <button type="button" class="btn btn-sm" :class="planning ? 'btn-yellow' : ''" @click="toggle(p)">{{ planning ? '✏️ 함께 편집' : '🗺️ 일정 보기' }}</button>
            <template v-if="planning">
              <button
                type="button" class="btn btn-sm" :class="{ 'btn-coral': Boolean(p.myVote) }"
                :aria-pressed="Boolean(p.myVote)" :disabled="busy"
                :title="p.myVote ? '다시 누르면 투표를 취소해요' : '이 계획안에 투표해요'"
                @click="p.myVote ? act('delete', '/vote') : act('put', '/vote', { proposalId: p.proposalId })"
              >{{ p.myVote ? '✓ 투표 취소' : '👍 투표' }}</button>
              <button v-if="canManage" type="button" class="btn btn-sm btn-forest" :disabled="busy" @click="confirmProposal(p)">확정</button>
              <button type="button" class="btn btn-sm btn-danger pb-del" :disabled="busy" :aria-label="`${p.title} 삭제`" title="계획안 삭제" @click="removeProposal(p)">🗑</button>
            </template>
          </div>
        </article>
      </div>
      <p v-if="planning && board.proposals.length" class="pb-hint muted">한 사람이 한 표 · 다시 누르면 투표 취소 · 다른 안에 투표하면 표가 옮겨가요{{ canManage ? ' · 확정하면 편집이 멈춰요' : '' }}</p>
      <MemberActionBar
        v-if="planning && !canManage && board.proposals.length" class="pb-nudge"
        topic="CONFIRM" nudge-label="🔔 확정 재촉하기" :show-request="false"
      />
    </template>
  </section>
</template>

<style scoped>
.pb { display: grid; gap: 14px; }
.pb-error { background: color-mix(in srgb, var(--risk) 8%, var(--white)); border: 1.5px solid var(--risk); color: var(--risk); border-radius: var(--r); padding: 8px 12px; font-size: 14px; }
.pb-new { background: var(--lining); border: var(--bd); border-radius: var(--r-xl); box-shadow: var(--ledge); padding: 16px; display: grid; gap: 10px; }
.pb-create { display: flex; gap: 8px; }
.pb-create .input { flex: 1; min-width: 0; }
.pb-more { display: flex; align-items: flex-start; gap: 14px; flex-wrap: wrap; font-size: 14px; }
.pb-more summary { cursor: pointer; font-weight: 700; }
.pb-copy { display: flex; gap: 6px; margin-top: 8px; }
.pb-copy .select { height: 34px; min-width: 200px; }
.pb-ai { font-weight: 700; color: var(--ink); }
.pb-empty { text-align: center; padding: 28px 16px; border: 2px dashed var(--line); border-radius: var(--r-xl); background: var(--lining); display: grid; gap: 4px; }
.pb-empty .em { font-size: 32px; }
.pb-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 260px), 1fr)); gap: 16px; }
.pb-card { background: var(--lining); border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--ledge); padding: 14px; display: grid; gap: 8px; align-content: start; }
.pb-card.win { border-color: var(--forest); }
.pb-card header { display: flex; align-items: center; gap: 6px; }
.pb-card h3 { font-size: 17px; margin: 0; flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pb-meta { font-size: 13px; color: var(--navy-2); }
.pb-votes { display: flex; align-items: center; gap: 8px; font-size: 12px; font-weight: 700; }
.pb-votes .bar { flex: 1; height: 10px; border: 1px solid var(--line); border-radius: 999px; overflow: hidden; background: var(--white); }
.pb-votes .bar i { display: block; height: 100%; background: var(--sky); }
.pb-card.mine .pb-votes .bar i { background: var(--case); }
.pb-viewers { font-size: 12px; font-weight: 700; color: var(--coral); }
.pb-actions { display: flex; gap: 6px; flex-wrap: wrap; }
.pb-del { margin-left: auto; padding: 0 10px; }
.pb-hint { font-size: 12px; text-align: center; }
.pb-nudge { justify-self: center; }
.pb-confirmed { background: var(--lining); border: var(--bd); border-inline-start-color: var(--forest); border-inline-start-width: 4px; border-radius: var(--r-xl); box-shadow: var(--ledge); padding: 16px; display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.pb-kicker { font-size: 13px; font-weight: 700; color: var(--forest); }
.pb-confirmed h3 { margin: 2px 0; font-size: 20px; }
.pb-confirmed .muted { font-size: 13px; }
.pb-bar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; background: var(--lining); border: var(--bd); border-radius: var(--r-lg); padding: 8px 12px; box-shadow: var(--ledge); }
.pb-bar-title { display: flex; align-items: center; gap: 6px; min-width: 0; }
.pb-bar-title b { font-size: 16px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pb-bar .pb-viewers { margin-left: auto; }
@media (max-width: 767px) {
  .pb-create { flex-direction: column; }
  .pb-create .input { flex: none; }
  .pb-copy { flex-direction: column; }
  .pb-copy .select { min-width: 0; }
  .pb-bar .pb-viewers { margin-left: 0; width: 100%; }
}
</style>
