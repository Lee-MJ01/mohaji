<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { configApi } from '@/api/config';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { fmtDate } from '@/utils/format';
import { useKeepInViewport } from '@/composables/useKeepInViewport';
import { sharePlanKakao } from '@/utils/kakaoShare';
import { downloadPlanIcs, downloadPlanImage, exportableDayItems } from '@/utils/planExport';

// F1 일정 공유·내보내기 메뉴 (카카오톡 · 휴대폰 공유/링크 복사 · 캘린더 .ics · 이미지 PNG · 인쇄/PDF)
const props = defineProps({
  plan: { type: Object, required: true },
  days: { type: Array, required: true },
  schedule: { type: Object, required: true },
  spent: { type: Number, default: 0 },
  /** 경비에 추정값(주차비)이 들어 있으면 "약" */
  spentAbout: Boolean,
  totalItems: { type: Number, default: 0 },
});

const confirm = useConfirmStore();
const toast = useToastStore();

const open = ref(false);
const menuEl = ref(null);
useKeepInViewport(menuEl, open, { top: 84 });
const kakaoJsKey = ref(null);
const busy = ref('');
const wrapEl = ref(null);

const canWebShare = computed(() => typeof navigator !== 'undefined' && typeof navigator.share === 'function');
const shareUrl = () => (typeof window !== 'undefined' ? window.location.href : '');
const shareSummary = () => `${fmtDate(props.plan.startDate)} ~ ${fmtDate(props.plan.endDate)} · 장소 ${props.totalItems}곳`;

async function confirmIfPrivate(actionLabel) {
  if (props.plan.isPublic) return true;
  return confirm.ask({
    title: '비공개 계획이에요',
    message: `지금은 비공개 상태라 링크를 보내도 다른 사람은 열 수 없어요. 공개하려면 수정 화면에서 공개를 켜 주세요. 그래도 ${actionLabel}할까요?`,
    okText: `그래도 ${actionLabel}`,
  });
}

async function copyLink() {
  open.value = false;
  if (!(await confirmIfPrivate('링크를 복사'))) return;
  try {
    await navigator.clipboard.writeText(shareUrl());
    toast.show(props.plan.isPublic ? '링크를 복사했어요' : '링크를 복사했어요 (비공개 계획이라 본인만 열 수 있어요)', 'ok');
  } catch {
    toast.show('링크를 복사하지 못했어요. 주소창의 주소를 직접 복사해 주세요.', 'err');
  }
}

async function nativeShare() {
  open.value = false;
  if (!canWebShare.value) return copyLink();
  if (!(await confirmIfPrivate('공유'))) return;
  try {
    await navigator.share({
      title: `${props.plan.title} · 뭐하지`,
      text: shareSummary(),
      url: shareUrl(),
    });
  } catch (e) {
    if (e?.name === 'AbortError') return;
    await copyLink();
  }
}

async function kakaoShare() {
  open.value = false;
  if (!kakaoJsKey.value) return;
  if (!(await confirmIfPrivate('카카오톡으로 공유'))) return;
  busy.value = 'kakao';
  try {
    const thumb = props.days.flatMap((blocks) => exportableDayItems(blocks)).find((it) => it.firstImage1)?.firstImage1 || null;
    await sharePlanKakao(kakaoJsKey.value, {
      title: props.plan.title,
      description: shareSummary(),
      url: shareUrl(),
      imageUrl: thumb,
    });
  } catch (e) {
    toast.show(e?.message || '카카오톡 공유를 열지 못했어요.', 'err');
  } finally {
    busy.value = '';
  }
}

function exportIcs() {
  open.value = false;
  try {
    downloadPlanIcs({ plan: props.plan, days: props.days, schedule: props.schedule, url: shareUrl() });
    toast.show('캘린더 파일(.ics)을 저장했어요.', 'ok');
  } catch {
    toast.show('캘린더 파일을 만들지 못했어요.', 'err');
  }
}

async function exportImage() {
  open.value = false;
  busy.value = 'image';
  try {
    await downloadPlanImage({ plan: props.plan, days: props.days, schedule: props.schedule, spent: props.spent, spentAbout: props.spentAbout });
    toast.show('일정 카드를 이미지로 저장했어요.', 'ok');
  } catch {
    toast.show('이미지로 저장하지 못했어요. 인쇄 / PDF 저장을 이용해 보세요.', 'err');
  } finally {
    busy.value = '';
  }
}

function printPlan() {
  open.value = false;
  if (typeof window !== 'undefined' && typeof window.print === 'function') {
    window.print();
  }
}

function onDocClick(e) {
  if (open.value && wrapEl.value && !wrapEl.value.contains(e.target)) open.value = false;
}
function onKey(e) {
  if (e.key === 'Escape' && open.value) open.value = false;
}

onMounted(async () => {
  document.addEventListener('click', onDocClick);
  document.addEventListener('keydown', onKey);
  const cfg = await configApi.publicConfig();
  kakaoJsKey.value = cfg?.kakaoJsKey || null;
});
onBeforeUnmount(() => {
  document.removeEventListener('click', onDocClick);
  document.removeEventListener('keydown', onKey);
});
</script>

<template>
  <div ref="wrapEl" class="export-wrap">
    <button class="btn" type="button" :aria-expanded="open" aria-haspopup="menu"
            :title="plan.isPublic ? '일정 공유 및 내보내기' : '비공개 계획 공유 및 내보내기'"
            @click="open = !open">
      {{ plan.isPublic ? '📤 공유·내보내기 ▾' : '🔒 공유·내보내기 ▾' }}
    </button>
    <div v-if="open" ref="menuEl" class="export-menu" role="menu" aria-label="일정 공유 및 내보내기">
      <button v-if="kakaoJsKey" type="button" role="menuitem" :disabled="busy === 'kakao'" @click="kakaoShare">
        💬 카카오톡으로 공유
      </button>
      <button v-if="canWebShare" type="button" role="menuitem" @click="nativeShare">
        📱 휴대폰으로 공유
      </button>
      <button type="button" role="menuitem" @click="copyLink">
        {{ plan.isPublic ? '🔗 링크 복사' : '🔒 링크 복사 (비공개)' }}
      </button>
      <hr class="export-sep">
      <button type="button" role="menuitem" @click="exportIcs">
        📅 캘린더 파일 저장 (.ics)
      </button>
      <button type="button" role="menuitem" :disabled="busy === 'image'" @click="exportImage">
        🖼️ 일정 이미지 저장 (PNG)
      </button>
      <button type="button" role="menuitem" @click="printPlan">
        🖨️ 인쇄 / PDF 저장
      </button>
    </div>
  </div>
</template>

<style scoped>
.export-wrap { position: relative; display: inline-block; }
.export-menu {
  position: absolute; right: 0; top: calc(100% + 6px); min-width: 210px; z-index: 1200;
  background: var(--white); border: var(--bd); border-radius: var(--r); box-shadow: var(--sh);
  padding: 6px; display: grid; gap: 2px;
}
.export-menu button {
  display: flex; align-items: center; gap: 8px; width: 100%; text-align: left;
  border: 0; background: none; padding: 8px 10px; border-radius: 10px;
  font-size: 13.5px; font-weight: 700; color: var(--navy); cursor: pointer;
  transition: background-color var(--t-fast), color var(--t-fast);
}
.export-menu button:hover:not(:disabled) { background: var(--case-s); color: var(--case); }
.export-menu button:disabled { opacity: .6; cursor: wait; }
.export-sep { border: 0; border-top: 1.5px dashed var(--line); margin: 4px 6px; }
</style>
