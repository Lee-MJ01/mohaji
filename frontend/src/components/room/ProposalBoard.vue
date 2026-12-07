<script setup>
import { ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import ProposalEditor from './ProposalEditor.vue';
import http from '@/api/http';

const props = defineProps({ roomId: String, revision: Number, budget: Number });
// 함께 편집 중이면 true : 방 화면이 대화를 접고 편집기를 넓게 보여 준다
const emit = defineEmits(['editing']);
const router = useRouter();
const board = ref(null);
const selected = ref(null);
const originals = ref([]);
const original = ref('');
async function loadOriginals() {
  try { originals.value = (await http.get('/plans/me')).data; }
  catch (e) { error.value = e.message; }
}
function removeProposal(p) {
  if (window.confirm('이 계획안과 받은 표를 지울까요?')) act('delete','/proposals/' + p.proposalId);
}
const title = ref('');
const error = ref('');
const busy = ref(false);
const base = () => `/rooms/${props.roomId}`;
let generation = 0;

async function reload() {
  const current = ++generation;
  try {
    const { data } = await http.get(`${base()}/proposals`);
    if (current === generation) {
      board.value = data;
      if (!data.proposals.some(p => p.proposalId === selected.value)) selected.value = null;
    }
  } catch (e) {
    if (current === generation) error.value = e.message;
  }
}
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
</script>

<template>
  <section aria-label="여행 계획안">
    <p v-if="error" role="alert">{{ error }}</p>
    <template v-if="board">
      <form v-if="board.status === 'PLANNING'" @submit.prevent="act('post','/proposals',{ title })">
        <label>계획안 제목 <input v-model.trim="title" maxlength="100" required /></label>
        <button :disabled="busy">새 계획안 만들기</button>
      </form>
      <div v-if="board.status === 'PLANNING'">
        <details @toggle="($event.target.open && loadOriginals())">
          <summary>내 계획에서 복사</summary>
          <label>여행 계획 <select v-model="original"><option value="">계획 선택</option>
            <option v-for="p in originals" :key="p.planId" :value="p.planId">{{ p.title }}</option>
          </select></label>
          <button :disabled="busy || !original" @click="act('post','/proposals',{planId: original})">복사해서 제안</button>
        </details>
        <RouterLink :to="{name:'ai',query:{roomId}}">AI로 계획안 만들기</RouterLink>
      </div>
      <p v-if="!board.proposals.length">아직 계획안이 없어요.</p>
      <article v-for="p in board.proposals" :key="p.proposalId">
        <h3>{{ p.title }}</h3>
        <button @click="selected = selected === p.proposalId ? null : p.proposalId">
          {{ selected === p.proposalId ? '닫기' : board.status === 'PLANNING' ? '함께 편집' : '일정 보기' }}
        </button>
        <p>{{ p.dayCount }}일 · {{ p.votes }}표 <strong v-if="p.proposalId === board.confirmedProposalId">확정</strong></p>
        <p v-if="budget != null">예상 경비 {{ Number(p.estimatedCost).toLocaleString() }}원 · 1인 예산 {{ budget.toLocaleString() }}원</p>
        <template v-if="board.status === 'PLANNING'">
          <button :disabled="busy || Boolean(p.myVote)" @click="act('put','/vote',{ proposalId: p.proposalId })">{{ p.myVote ? '내가 투표한 안' : '투표하기' }}</button>
          <button :disabled="busy" @click="removeProposal(p)">계획안 삭제</button>
          <button v-if="board.owner" :disabled="busy" @click="act('post','/confirm',{ proposalId: p.proposalId })">이 안으로 확정</button>
        </template>
      </article>
      <ProposalEditor v-if="selected" :key="selected" :room-id="roomId" :proposal-id="selected"
                      :revision="revision" :locked="board.status === 'CONFIRMED'" />
      <template v-if="board.status === 'CONFIRMED'">
        <button :disabled="busy" @click="act('post','/takeaway')">내 계획으로 가져가기</button>
        <button v-if="board.owner" :disabled="busy" @click="act('delete','/confirm')">확정 풀기</button>
      </template>
    </template>
  </section>
</template>
