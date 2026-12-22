<script setup>
/* 여행방 지출 기록 및 N분의 1 정산 (F2) — 확정된 방에서도 계속 기록·정산할 수 있다 */
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { useConfirmStore } from '@/stores/confirm';
import { formatWon } from '@/utils/room';
import { avatarColor, avatarLabel } from '@/utils/avatar';
import { applyReceiptResult, itemsGapNote, receiptFileProblem } from '@/utils/receipt';

const props = defineProps({
  revision: { type: Number, default: 0 },
});

const room = useRoomStore();
const toast = useToastStore();
const confirm = useConfirmStore();

const roomId = computed(() => room.snapshot.room.roomId);
const members = computed(() => room.snapshot.members || []);
const budgetPerPerson = computed(() => room.snapshot.room.budgetPerPerson);

const CATEGORIES = [
  { id: 'FOOD', label: '식비', em: '🍽️' },
  { id: 'LODGING', label: '숙소', em: '🏨' },
  { id: 'TRANSPORT', label: '교통', em: '🚄' },
  { id: 'ACTIVITY', label: '관광·입장', em: '🎟️' },
  { id: 'ETC', label: '기타', em: '🧾' },
];
const catInfo = (id) => CATEGORIES.find((c) => c.id === id) || CATEGORIES[CATEGORIES.length - 1];

const loading = ref(true);
const loadError = ref('');
const summary = ref(null);
const saving = ref(false);
const editingId = ref(null);
const formOpen = ref(false);

const form = reactive({
  title: '',
  amount: '',
  category: 'FOOD',
  spentDate: '',
  payerId: '',
  splitMode: 'EQUAL', // EQUAL | CUSTOM
  participantIds: [],
  customShares: {},
  memo: '',
});

// ---------- 영수증 (사진 올리기 + AI 읽기) ----------
const receipt = reactive({
  path: '', // 서버에 저장된 웹 경로
  preview: '', // 화면에 보일 주소 (방금 고른 사진이면 임시 주소)
  scanning: false,
  dragOver: false,
  result: null, // 읽기 결과
  items: [],
  notice: '',
  noticeOk: false,
  flash: [], // 방금 채운 칸 (잠깐 강조)
});
const fileInput = ref(null);
const lightbox = ref('');
let flashTimer = null;
let objectUrl = '';

function receiptUrl(path) {
  return roomsApi.receiptImageUrl(roomId.value, path);
}

function clearObjectUrl() {
  if (objectUrl) { URL.revokeObjectURL(objectUrl); objectUrl = ''; }
}

function resetReceipt(path = '') {
  clearObjectUrl();
  receipt.path = path;
  receipt.preview = receiptUrl(path);
  receipt.scanning = false;
  receipt.dragOver = false;
  receipt.result = null;
  receipt.items = [];
  receipt.notice = '';
  receipt.noticeOk = false;
  receipt.flash = [];
}

function pickReceipt() {
  fileInput.value?.click();
}

function onFilePicked(e) {
  const file = e.target.files?.[0];
  e.target.value = '';
  if (file) scanReceipt(file);
}

function onDrop(e) {
  receipt.dragOver = false;
  const file = e.dataTransfer?.files?.[0];
  if (file) scanReceipt(file);
}

async function scanReceipt(file) {
  if (receipt.scanning) return;
  const problem = receiptFileProblem(file);
  if (problem) { toast.show(problem, 'err'); return; }
  clearObjectUrl();
  objectUrl = URL.createObjectURL(file);
  receipt.preview = objectUrl;
  receipt.scanning = true;
  receipt.notice = '';
  receipt.items = [];
  receipt.result = null;
  try {
    const res = await roomsApi.scanReceipt(roomId.value, file);
    receipt.path = res.receiptPath || '';
    receipt.result = res;
    receipt.items = res.items || [];
    const filled = applyReceiptResult(form, res);
    receipt.flash = filled;
    receipt.noticeOk = !!res.aiRead;
    receipt.notice = res.aiRead
      ? 'AI가 채웠어요. 맞는지 확인해 주세요.'
      : (res.message || '영수증을 읽지 못했어요. 금액을 직접 적어 주세요.');
    if (res.aiRead && !form.amount) receipt.notice = '금액을 읽지 못했어요. 직접 적어 주세요.';
    clearTimeout(flashTimer);
    flashTimer = setTimeout(() => { receipt.flash = []; }, 3000);
  } catch (e) {
    // 사진이 저장되지 않았으니 미리보기도 거둔다
    clearObjectUrl();
    receipt.preview = receiptUrl(receipt.path);
    toast.show(e.message || '영수증을 올리지 못했어요.', 'err');
  } finally {
    receipt.scanning = false;
  }
}

function removeReceipt() {
  resetReceipt('');
}

const receiptGapNote = computed(() => (receipt.result?.aiRead ? itemsGapNote(receipt.items, amountNum.value) : ''));
const flashing = (name) => receipt.flash.includes(name);

function openReceipt(path) {
  lightbox.value = receiptUrl(path);
}

function closeForm() {
  formOpen.value = false;
  editingId.value = null;
  resetReceipt('');
}

function onKeydown(e) {
  if (e.key === 'Escape' && lightbox.value) lightbox.value = '';
}
window.addEventListener('keydown', onKeydown);
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown);
  clearTimeout(flashTimer);
  clearObjectUrl();
});

function resetForm() {
  resetReceipt('');
  editingId.value = null;
  form.title = '';
  form.amount = '';
  form.category = 'FOOD';
  form.spentDate = room.snapshot.room.tripStart || '';
  form.payerId = room.myId || members.value[0]?.userId || '';
  form.splitMode = 'EQUAL';
  form.participantIds = members.value.map((m) => m.userId);
  form.customShares = Object.fromEntries(members.value.map((m) => [m.userId, '']));
  form.memo = '';
}

async function load() {
  loading.value = true;
  loadError.value = '';
  try {
    summary.value = await roomsApi.expenses(roomId.value);
  } catch (e) {
    loadError.value = e.message || '지출 내역을 불러오지 못했어요.';
  } finally {
    loading.value = false;
  }
}

watch(roomId, () => { lightbox.value = ''; });
watch(() => [roomId.value, props.revision], () => { load(); }, { immediate: true });

function openCreate() {
  resetForm();
  formOpen.value = true;
}

function openEdit(exp) {
  resetReceipt(exp.receiptPath || '');
  editingId.value = exp.expenseId;
  form.title = exp.title || '';
  form.amount = String(exp.amount || '');
  form.category = exp.category || 'ETC';
  form.spentDate = exp.spentDate ? String(exp.spentDate).slice(0, 10) : '';
  form.payerId = exp.payerId || room.myId || members.value[0]?.userId || '';
  const shares = exp.shares || [];
  form.participantIds = shares.map((s) => s.userId);
  const amounts = shares.map((s) => s.shareAmount);
  const spread = amounts.length ? Math.max(...amounts) - Math.min(...amounts) : 0;
  form.splitMode = spread > 1 ? 'CUSTOM' : 'EQUAL';
  form.customShares = Object.fromEntries(members.value.map((m) => {
    const found = shares.find((s) => s.userId === m.userId);
    return [m.userId, found ? String(found.shareAmount) : '0'];
  }));
  form.memo = exp.memo || '';
  formOpen.value = true;
}

function toggleParticipant(userId) {
  const idx = form.participantIds.indexOf(userId);
  if (idx >= 0) form.participantIds.splice(idx, 1);
  else form.participantIds.push(userId);
}

function selectAllParticipants() {
  form.participantIds = members.value.map((m) => m.userId);
}

function fillEqualToCustom() {
  const amt = validAmount.value ? amountNum.value : 0;
  const ids = form.participantIds.length ? form.participantIds : members.value.map((m) => m.userId);
  const n = Math.max(1, ids.length);
  const base = Math.floor(amt / n);
  const rem = amt % n;
  const next = {};
  members.value.forEach((m) => { next[m.userId] = '0'; });
  ids.forEach((uid, i) => { next[uid] = String(base + (i < rem ? 1 : 0)); });
  form.customShares = next;
}

const MAX_AMOUNT = 100_000_000;
const amountNum = computed(() => Number(form.amount));
const validAmount = computed(() => Number.isInteger(amountNum.value) && amountNum.value >= 1 && amountNum.value <= MAX_AMOUNT);
const perHeadPreview = computed(() => {
  const n = form.participantIds.length;
  if (!validAmount.value || !n) return null;
  const base = Math.floor(amountNum.value / n);
  const remainder = amountNum.value % n;
  return { base, remainder };
});
const customShares = computed(() => members.value.map((m) => [m.userId, Number(form.customShares[m.userId] ?? 0)]));
const customSum = computed(() => customShares.value.reduce((sum, [, amount]) => sum + amount, 0));
const customDiff = computed(() => amountNum.value - customSum.value);

async function submit() {
  if (saving.value) return;
  if (receipt.scanning) { toast.show('영수증을 읽는 중이에요. 잠시만 기다려 주세요.', 'err'); return; }
  const title = form.title.trim();
  if (!title) { toast.show('지출 항목을 입력해 주세요.', 'err'); return; }
  if (!validAmount.value) { toast.show('금액은 1원 이상 1억 원 이하의 정수로 입력해 주세요.', 'err'); return; }

  const body = {
    payerId: form.payerId,
    title,
    category: form.category,
    amount: amountNum.value,
    spentDate: form.spentDate || null,
    memo: form.memo.trim() || null,
  };
  // 수정할 때 영수증을 뺐으면 빈 문자열(서버가 파일까지 지움), 새로 쓸 때는 있을 때만 보낸다
  if (editingId.value) body.receiptPath = receipt.path || '';
  else if (receipt.path) body.receiptPath = receipt.path;
  if (form.splitMode === 'CUSTOM') {
    if (customShares.value.some(([, amount]) => !Number.isInteger(amount) || amount < 0)) {
      toast.show('멤버별 몫은 0원 이상의 정수로 입력해 주세요.', 'err');
      return;
    }
    if (customDiff.value !== 0) {
      toast.show('멤버별 몫의 합계가 전체 금액과 같아야 해요.', 'err');
      return;
    }
    body.shares = Object.fromEntries(customShares.value.filter(([, amount]) => amount > 0));
  } else {
    if (!form.participantIds.length) {
      toast.show('함께 나눌 멤버를 한 명 이상 골라 주세요.', 'err');
      return;
    }
    body.participantIds = [...form.participantIds];
  }

  saving.value = true;
  try {
    if (editingId.value) {
      await roomsApi.updateExpense(roomId.value, editingId.value, body);
      toast.show('지출 기록을 수정했어요.', 'ok');
    } else {
      await roomsApi.addExpense(roomId.value, body);
      toast.show('지출을 기록했어요.', 'ok');
    }
    closeForm();
    await load();
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    saving.value = false;
  }
}

async function remove(exp) {
  const ok = await confirm.ask({
    title: '지출 기록을 지울까요?',
    message: `“${exp.title}” (${exp.amount.toLocaleString('ko-KR')}원) 기록을 삭제해요.`,
    okText: '삭제',
    danger: true,
  });
  if (!ok) return;
  try {
    await roomsApi.removeExpense(roomId.value, exp.expenseId);
    toast.show('지출 기록을 지웠어요.', 'ok');
    await load();
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

const budgetStatus = computed(() => {
  if (!summary.value || !budgetPerPerson.value) return null;
  const diff = budgetPerPerson.value - summary.value.perPersonAvg;
  if (diff >= 0) return { ok: true, text: `1인 예산 ${formatWon(budgetPerPerson.value)} 중 ${diff.toLocaleString('ko-KR')}원 남았어요` };
  return { ok: false, text: `1인 예산 ${formatWon(budgetPerPerson.value)}보다 ${Math.abs(diff).toLocaleString('ko-KR')}원 넘었어요` };
});

async function copySettlement() {
  if (!summary.value) return;
  const lines = [
    `[${room.snapshot.room.title}] 여행 정산 결과`,
    `총 지출: ${summary.value.totalAmount.toLocaleString('ko-KR')}원 (1인 평균 약 ${summary.value.perPersonAvg.toLocaleString('ko-KR')}원)`,
    '',
  ];
  if (summary.value.transfers.length) {
    lines.push('보낼 금액:');
    summary.value.transfers.forEach((t) => {
      lines.push(`- ${t.fromUserName} → ${t.toUserName} : ${t.amount.toLocaleString('ko-KR')}원`);
    });
  } else {
    lines.push('주고받을 금액이 없어요.');
  }
  try {
    await navigator.clipboard.writeText(lines.join('\n'));
    toast.show('정산 내역을 복사했어요. 단톡방에 바로 붙여넣을 수 있어요.', 'ok');
  } catch {
    toast.show('복사하지 못했어요. 직접 선택해 복사해 주세요.', 'err');
  }
}
</script>

<template>
  <div class="eb">
    <section class="box summary-box">
      <div class="head">
        <h3>우리 여행 가계부</h3>
        <button class="btn btn-sm btn-coral" type="button" @click="formOpen ? closeForm() : openCreate()">
          {{ formOpen ? '입력 닫기' : '+ 지출 기록하기' }}
        </button>
      </div>

      <p v-if="loading && !summary" class="muted">지출 내역을 불러오는 중…</p>
      <p v-else-if="loadError" class="err-msg" role="alert">{{ loadError }}</p>
      <template v-else-if="summary">
        <div class="stats">
          <div class="stat">
            <span class="muted">총 지출</span>
            <b>{{ summary.totalAmount.toLocaleString('ko-KR') }}원</b>
          </div>
          <div class="stat">
            <span class="muted">1인 평균 ({{ members.length }}명)</span>
            <b>{{ summary.perPersonAvg.toLocaleString('ko-KR') }}원</b>
          </div>
          <div class="stat">
            <span class="muted">기록 수</span>
            <b>{{ summary.count }}건</b>
          </div>
        </div>
        <p v-if="budgetStatus" class="budget-note" :class="budgetStatus.ok ? 'ok' : 'over'">
          {{ budgetStatus.ok ? '💰' : '⚠️' }} {{ budgetStatus.text }}
        </p>
      </template>
    </section>

    <section v-if="formOpen" class="box form-box" aria-label="지출 기록 폼">
      <h3>{{ editingId ? '지출 기록 수정' : '새 지출 기록' }}</h3>
      <form class="exp-form" @submit.prevent="submit">
        <div class="receipt-zone" :class="{ over: receipt.dragOver }"
             @dragover.prevent="receipt.dragOver = true" @dragleave.prevent="receipt.dragOver = false" @drop.prevent="onDrop">
          <input ref="fileInput" id="exp-receipt-file" name="exp-receipt-file" type="file" accept="image/*" class="file-hidden"
                 aria-label="영수증 사진 고르기" @change="onFilePicked">
          <div class="receipt-main">
            <img v-if="receipt.preview" :src="receipt.preview" alt="올린 영수증 사진" width="72" height="72" class="receipt-thumb">
            <div class="receipt-text">
              <button type="button" class="btn btn-sm btn-yellow" :disabled="receipt.scanning" @click="pickReceipt">
                🧾 {{ receipt.preview ? '다른 영수증으로 바꾸기' : '영수증으로 채우기' }}
              </button>
              <button v-if="receipt.preview && !receipt.scanning" type="button" class="btn btn-sm btn-ghost" @click="removeReceipt">영수증 빼기</button>
              <p v-if="receipt.scanning" class="receipt-note" role="status">영수증 읽는 중… 금액과 날짜를 찾고 있어요.</p>
              <p v-else-if="receipt.notice" class="receipt-note" :class="receipt.noticeOk ? 'ok-txt' : 'err-txt'" role="status">
                {{ receipt.noticeOk ? '✨ ' : '' }}{{ receipt.notice }}
              </p>
              <p v-else-if="!receipt.preview" class="muted hint">영수증 사진을 올리거나 여기로 끌어다 놓으면 금액·날짜를 자동으로 채워 드려요.</p>
            </div>
          </div>
          <p class="muted hint">금액을 읽으려고 AI에 사진을 보내요. 카드번호는 가리고 올려 주세요.</p>
          <p v-if="receiptGapNote" class="muted hint">{{ receiptGapNote }}</p>
          <details v-if="receipt.items.length" class="receipt-items">
            <summary>영수증 품목 {{ receipt.items.length }}개 보기</summary>
            <ul>
              <li v-for="(it, i) in receipt.items" :key="i"><span>{{ it.name }}</span><b>{{ Number(it.amount).toLocaleString('ko-KR') }}원</b></li>
            </ul>
          </details>
        </div>

        <div class="row-2">
          <div class="field">
            <label for="exp-title">지출 항목 *</label>
            <input id="exp-title" name="exp-title" v-model="form.title" class="input" :class="{ flash: flashing('title') }" maxlength="80" placeholder="예: 광안리 숙소, 해운대 횟집" required>
          </div>
          <div class="field">
            <label for="exp-amount">금액 (원) *</label>
            <input id="exp-amount" name="exp-amount" v-model="form.amount" class="input" :class="{ flash: flashing('amount') }" type="number" min="1" :max="MAX_AMOUNT" step="1" placeholder="예: 90000" required>
          </div>
        </div>

        <div class="row-3">
          <div class="field">
            <label for="exp-category">분류</label>
            <select id="exp-category" name="exp-category" v-model="form.category" class="select" :class="{ flash: flashing('category') }">
              <option v-for="c in CATEGORIES" :key="c.id" :value="c.id">{{ c.em }} {{ c.label }}</option>
            </select>
          </div>
          <div class="field">
            <label for="exp-payer">결제한 사람 *</label>
            <select id="exp-payer" name="exp-payer" v-model="form.payerId" class="select">
              <option v-for="m in members" :key="m.userId" :value="m.userId">{{ m.userName }}</option>
            </select>
          </div>
          <div class="field">
            <label for="exp-date">날짜 (선택)</label>
            <input id="exp-date" name="exp-date" v-model="form.spentDate" class="input" :class="{ flash: flashing('date') }" type="date">
          </div>
        </div>

        <div class="field">
          <div class="split-head">
            <span>누구 몫인가요?</span>
            <div class="split-tabs" role="group" aria-label="나누기 방식">
              <button type="button" class="btn btn-sm" :class="{ 'btn-coral': form.splitMode === 'EQUAL' }" @click="form.splitMode = 'EQUAL'">똑같이 나누기</button>
              <button type="button" class="btn btn-sm" :class="{ 'btn-coral': form.splitMode === 'CUSTOM' }" @click="form.splitMode = 'CUSTOM'; fillEqualToCustom()">직접 나누기</button>
            </div>
          </div>

          <template v-if="form.splitMode === 'EQUAL'">
            <div class="member-checks">
              <label v-for="m in members" :key="m.userId" class="mcheck">
                <input :id="`exp-p-${m.userId}`" :name="`exp-p-${m.userId}`" type="checkbox"
                       :checked="form.participantIds.includes(m.userId)" @change="toggleParticipant(m.userId)">
                <span>{{ m.userName }}</span>
              </label>
              <button type="button" class="linkish" @click="selectAllParticipants">전체 선택</button>
            </div>
            <p v-if="perHeadPreview" class="muted hint">
              1인당 {{ perHeadPreview.base.toLocaleString('ko-KR') }}원씩<template v-if="perHeadPreview.remainder">, {{ perHeadPreview.remainder }}명은 1원씩 더</template> 나눠요.
            </p>
          </template>
          <template v-else>
            <div class="custom-grid">
              <div v-for="m in members" :key="m.userId" class="custom-row">
                <label :for="`exp-c-${m.userId}`">{{ m.userName }}</label>
                <input :id="`exp-c-${m.userId}`" :name="`exp-c-${m.userId}`" v-model="form.customShares[m.userId]" class="input" type="number" min="0" step="1">
              </div>
            </div>
            <p class="hint" :class="customDiff === 0 ? 'ok-txt' : 'err-txt'">
              {{ customDiff === 0 ? '✓ 전체 금액과 딱 맞아요.' : `전체 금액과 ${Math.abs(customDiff).toLocaleString('ko-KR')}원 차이 나요.` }}
            </p>
          </template>
        </div>

        <div class="field">
          <label for="exp-memo">메모 (선택)</label>
          <input id="exp-memo" name="exp-memo" v-model="form.memo" class="input" maxlength="150" placeholder="영수증 참고 사항 등">
        </div>

        <div class="form-acts">
          <button class="btn btn-sm btn-ghost" type="button" @click="closeForm">취소</button>
          <button class="btn btn-sm btn-coral" type="submit" :disabled="saving">
            {{ saving ? '저장 중…' : (editingId ? '수정 저장' : '지출 저장') }}
          </button>
        </div>
      </form>
    </section>

    <section v-if="summary" class="box settle-box">
      <div class="head">
        <h3>N분의 1 정산 결과</h3>
        <button v-if="summary.count" class="btn btn-sm" type="button" @click="copySettlement">📋 정산 내역 복사</button>
      </div>

      <p v-if="!summary.count" class="muted">지출을 기록하면 누가 누구에게 얼마를 보내야 하는지 자동으로 계산해 드려요.</p>
      <template v-else>
        <div v-if="summary.transfers.length" class="transfers">
          <div v-for="(t, i) in summary.transfers" :key="i" class="transfer-row">
            <span class="person">
              <span class="av" :style="{ background: avatarColor(t.fromUserId || t.fromUserName) }" aria-hidden="true">{{ Array.from(avatarLabel(t.fromUserName))[0] }}</span>
              <b>{{ t.fromUserName }}</b>
            </span>
            <span class="arrow" aria-hidden="true">→</span>
            <span class="person">
              <span class="av" :style="{ background: avatarColor(t.toUserId || t.toUserName) }" aria-hidden="true">{{ Array.from(avatarLabel(t.toUserName))[0] }}</span>
              <b>{{ t.toUserName }}</b>
            </span>
            <strong class="amt">{{ t.amount.toLocaleString('ko-KR') }}원</strong>
          </div>
        </div>
        <p v-else class="ok-txt">🎉 모든 멤버의 금액이 딱 맞게 정산됐어요!</p>

        <div class="balances">
          <div v-for="b in summary.balances" :key="b.userId" class="bal-chip">
            <b>{{ b.userName }}</b>
            <small class="muted">냄 {{ b.paid.toLocaleString('ko-KR') }} · 몫 {{ b.share.toLocaleString('ko-KR') }}</small>
            <span class="bal-val" :class="b.balance > 0 ? 'plus' : b.balance < 0 ? 'minus' : 'even'">
              {{ b.balance > 0 ? `+${b.balance.toLocaleString('ko-KR')}원 받을 돈` : b.balance < 0 ? `${b.balance.toLocaleString('ko-KR')}원 보낼 돈` : '정산 완료' }}
            </span>
          </div>
        </div>
      </template>
    </section>

    <section v-if="summary" class="box">
      <h3>지출 내역 <span class="muted">{{ summary.count }}건</span></h3>
      <p v-if="!summary.expenses.length" class="muted">아직 기록한 지출이 없어요. 위에서 지출을 추가해 보세요.</p>
      <ul v-else class="exp-list">
        <li v-for="exp in summary.expenses" :key="exp.expenseId" class="exp-item">
          <div class="exp-top">
            <span class="cat-badge">{{ catInfo(exp.category).em }} {{ catInfo(exp.category).label }}</span>
            <b class="exp-title">{{ exp.title }}</b>
            <button v-if="exp.receiptPath" type="button" class="receipt-btn" aria-label="영수증 크게 보기" title="영수증 보기" @click="openReceipt(exp.receiptPath)">🧾</button>
            <strong class="exp-amt">{{ exp.amount.toLocaleString('ko-KR') }}원</strong>
          </div>
          <p class="exp-meta muted">
            결제: <b>{{ exp.payerName || '탈퇴한 회원' }}</b>
            <template v-if="exp.spentDate"> · {{ exp.spentDate }}</template>
            <template v-if="exp.memo"> · {{ exp.memo }}</template>
          </p>
          <div class="exp-bottom">
            <div class="share-chips">
              <span v-for="s in exp.shares" :key="s.userId" class="schip">
                {{ s.userName || '멤버' }} {{ s.shareAmount.toLocaleString('ko-KR') }}원
              </span>
            </div>
            <div class="exp-acts">
              <button class="btn btn-sm btn-ghost" type="button" @click="openEdit(exp)">수정</button>
              <button class="btn btn-sm btn-danger" type="button" @click="remove(exp)">삭제</button>
            </div>
          </div>
        </li>
      </ul>
    </section>

    <div v-if="lightbox" class="lightbox" role="dialog" aria-modal="true" aria-label="영수증 크게 보기" @click.self="lightbox = ''">
      <div class="lightbox-card">
        <img :src="lightbox" alt="영수증 사진" width="640" height="800" class="lightbox-img">
        <button type="button" class="btn btn-sm btn-coral" @click="lightbox = ''">닫기</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.eb { display: grid; gap: 16px; }
.box { background: var(--lining); border: var(--bd); border-radius: var(--r-xl); padding: 16px; display: grid; gap: 12px; box-shadow: var(--ledge); }
.box h3 { font-size: 16px; }
.head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.stats { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.stat { background: var(--white); border: 1.5px solid var(--line); border-radius: var(--r); padding: 10px 12px; display: grid; gap: 2px; }
.stat span { font-size: 12px; }
.stat b { font-size: 18px; color: var(--ink); }
.budget-note { font-size: 13.5px; font-weight: 700; padding: 6px 10px; border-radius: var(--r); }
.budget-note.ok { background: var(--forest-s); color: var(--forest); }
.budget-note.over { background: color-mix(in srgb, var(--risk) 8%, var(--white)); color: var(--danger); }
.err-msg { color: var(--danger); font-weight: 700; }
.exp-form { display: grid; gap: 12px; }
.row-2 { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.row-3 { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.field { display: grid; gap: 4px; }
.field > label { font-size: 13px; font-weight: 700; }
.split-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; font-size: 13px; font-weight: 700; }
.split-tabs { display: inline-flex; gap: 6px; }
.member-checks { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; padding: 6px 0; }
.mcheck { display: inline-flex; align-items: center; gap: 5px; padding: 4px 10px; border: 1.5px solid var(--line); border-radius: 999px; background: var(--paper); font-size: 13.5px; cursor: pointer; }
.custom-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 8px; }
.custom-row { display: grid; gap: 3px; }
.custom-row label { font-size: 12.5px; font-weight: 700; }
.hint { font-size: 12.5px; }
.ok-txt { color: var(--forest); font-weight: 700; }
.err-txt { color: var(--danger); font-weight: 700; }
.form-acts { display: flex; justify-content: flex-end; gap: 8px; }
.transfers { display: grid; gap: 8px; }
.transfer-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; background: var(--case-s); border: 1.5px solid var(--line); border-radius: var(--r); padding: 10px 12px; }
.person { display: inline-flex; align-items: center; gap: 6px; padding: 3px 9px 3px 4px; max-width: 100%; border: 1px solid var(--line); border-radius: 999px; background: var(--white); overflow-wrap: anywhere; }
.av { width: 28px; height: 28px; flex: none; border-radius: 50%; display: inline-grid; place-items: center; font-size: 14px; font-weight: 800; color: var(--navy); }
.arrow { font-weight: 800; color: var(--coral); }
.transfer-row .amt { margin-left: auto; font-size: 16px; color: var(--ink); }
.balances { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 8px; }
.bal-chip { background: var(--white); border: 1.5px solid var(--line); border-radius: var(--r); padding: 8px 10px; display: grid; gap: 2px; }
.bal-val { font-size: 13px; font-weight: 800; }
.bal-val.plus { color: var(--forest); }
.bal-val.minus { color: var(--danger); }
.bal-val.even { color: var(--muted); }
.exp-list { list-style: none; padding: 0 0 6px; margin: 0; display: grid; gap: 14px; }
.exp-item { border: 1.5px solid var(--line); border-radius: var(--r); padding: 10px 12px; background: var(--white); box-shadow: var(--ledge); display: grid; gap: 6px; }
.exp-top { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.cat-badge { font-size: 12px; font-weight: 700; padding: 2px 8px; border-radius: 8px; background: var(--case-s); border: 1px solid var(--line); }
.exp-title { font-size: 15px; }
.exp-amt { margin-left: auto; font-size: 15px; color: var(--ink); }
.exp-meta { font-size: 12.5px; }
.exp-bottom { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; }
.share-chips { display: flex; gap: 4px; flex-wrap: wrap; }
.schip { font-size: 11.5px; background: var(--white); border: 1px solid var(--line); border-radius: 999px; padding: 2px 8px; }
.exp-acts { display: inline-flex; gap: 4px; }
.receipt-zone { display: grid; gap: 8px; padding: 10px 12px; border: 2px dashed var(--line); border-radius: var(--r); background: var(--paper); }
.receipt-zone.over { border-color: var(--coral); background: var(--mustard-s); }
.file-hidden { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }
.receipt-main { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.receipt-thumb { width: 72px; height: 72px; object-fit: cover; border-radius: var(--r); border: 1.5px solid var(--line); background: var(--white); }
.receipt-text { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; flex: 1; min-width: 0; }
.receipt-note { flex-basis: 100%; font-size: 13px; font-weight: 700; }
.receipt-items summary { cursor: pointer; font-size: 13px; font-weight: 700; }
.receipt-items ul { list-style: none; padding: 6px 0 0; margin: 0; display: grid; gap: 3px; font-size: 13px; }
.receipt-items li { display: flex; justify-content: space-between; gap: 8px; }
.flash { animation: eb-flash 3s ease-out; }
@keyframes eb-flash { 0%, 60% { background: var(--mustard-s); box-shadow: 0 0 0 3px var(--mustard-s); } 100% { box-shadow: 0 0 0 0 transparent; } }
.receipt-btn { border: 0; background: transparent; cursor: pointer; font-size: 16px; padding: 0 2px; line-height: 1; }
.lightbox { position: fixed; inset: 0; z-index: var(--z-modal); background: color-mix(in srgb, var(--navy) 60%, transparent); display: grid; place-items: center; padding: 20px; }
.lightbox-card { background: var(--white); border-radius: var(--r-lg); padding: 14px; display: grid; gap: 10px; justify-items: center; max-width: 92vw; max-height: 92vh; }
.lightbox-img { max-width: 100%; max-height: calc(92vh - 90px); width: auto; height: auto; object-fit: contain; }
@media (max-width: 640px) {
  .stats, .row-2, .row-3 { grid-template-columns: 1fr; }
}
</style>
