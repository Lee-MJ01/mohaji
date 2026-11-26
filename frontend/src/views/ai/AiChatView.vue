<script setup>
import { computed, nextTick, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { aiApi } from '@/api/ai';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';

// AI 여행 도우미 : 모드 선택 → POST /api/ai/chat → 답변 + 도구 실행 기록 타임라인
// 답변·기록은 모두 텍스트 바인딩 — LLM 출력과 외부 텍스트를 HTML 로 해석하지 않는다
const MODE_DESC = {
  SINGLE: '고른 도구 1개만 LLM 에게 보여 줘요. LLM 이 그 도구를 부를지 스스로 정해요. (키 필요)',
  AGENT: '모든 도구를 LLM 에게 주고, 필요한 만큼 순서를 스스로 정해 연쇄 호출해요. (키 필요)',
  PLANNER: '서버가 질문을 분석해 호출할 도구와 순서를 정하고, 앞 결과를 다음 입력으로 넘겨요. 키가 없어도 조회 결과를 보여 줘요.',
};
const MODES = [['SINGLE', '단일 Tool'], ['AGENT', 'AI 자동(다중)'], ['PLANNER', '플래너(서버 주도)']];
const MODE_LABEL = Object.fromEntries(MODES);
const EXAMPLES = [
  ['제주 숙박 추천', '제주 숙박 추천해줘'],
  ['해운대 날씨·충전소', '부산 해운대 근처 관광지랑 이번 주 날씨, 전기차 충전소 알려줘'],
  ['내 관심 지역 (로그인)', '내 관심 지역에서 갈 만한 곳이랑 날씨 알려줘'],
  ['강릉 소식', '강릉 여행 소식이랑 추천 관광지'],
  ['근거 없는 질문', 'EnjoyTrip 대표 전화번호는?'],
];

const route = useRoute();
const toast = useToastStore();

const mode = ref('PLANNER');
const tool = ref('');
const tools = ref([]);
const message = ref(String(route.query.q || '').slice(0, 500));
const status = ref({ text: '상태 확인 중…', on: '0' });
const sending = ref(false);
const result = ref(null);
const resultEl = ref(null);
const msgEl = ref(null);

// 같은 key 의 도구 이름을 묶어 보여 준다
const toolOptions = computed(() => {
  const seen = new Map();
  tools.value.forEach((t) => { if (!seen.has(t.key)) seen.set(t.key, []); seen.get(t.key).push(t.name); });
  return [...seen.entries()].map(([key, names]) => ({ key, label: `${key} — ${names.join(', ')}` }));
});

onMounted(async () => {
  try {
    const s = await aiApi.status();
    status.value = { text: s.aiAvailable ? `AI 연결됨 · ${s.model}` : '키 미설정 — 규칙 모드', on: s.aiAvailable ? '1' : '0' };
  } catch {
    status.value = { text: '상태를 확인하지 못했어요', on: '0' };
  }
  try {
    tools.value = await aiApi.tools();
    tool.value = toolOptions.value.some((o) => o.key === 'attraction') ? 'attraction' : (toolOptions.value[0]?.key || '');
  } catch { /* 도구 목록을 못 받으면 단일 모드 선택지가 비어 있다 */ }
});

function pickExample(q) {
  message.value = q;
  msgEl.value?.focus();
}

async function send() {
  if (sending.value) return;
  const text = message.value.trim();
  if (!text) { toast.show('질문을 입력해 주세요.', 'err'); msgEl.value?.focus(); return; }
  if (mode.value === 'SINGLE' && !tool.value) { toast.show('도구를 골라 주세요.', 'err'); return; }
  sending.value = true;
  try {
    const body = { message: text, mode: mode.value };
    if (mode.value === 'SINGLE') body.tool = tool.value;
    result.value = await aiApi.chat(body);
    await nextTick();
    resultEl.value?.scrollIntoView({ block: 'start' });
  } catch (e) {
    handleApiError(e);
  } finally {
    sending.value = false;
  }
}
</script>

<template>
  <main id="ai" class="wrap">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">무엇이든 물어봐요</span>AI 여행 도우미</h1>
        <p>관광지·날씨·충전소·여행 뉴스·내 정보를 도구로 조회해서, 조회한 자료로만 답해요</p>
      </div>
      <span class="stamp" :data-on="status.on" aria-live="polite">{{ status.text }}</span>
    </div>

    <section class="ai-panel" aria-label="질문하기">
      <p class="label">어떻게 답할까요?</p>
      <div class="stickers" role="radiogroup" aria-label="모드">
        <button v-for="[m, label] in MODES" :key="m" type="button" class="sticker" :class="{ on: mode === m }" role="radio" :aria-checked="mode === m" @click="mode = m">{{ label }}</button>
      </div>
      <p class="muted ai-mode-desc">{{ MODE_DESC[mode] }}</p>
      <div v-show="mode === 'SINGLE'" class="field">
        <label for="tool-select">쓸 도구 하나를 골라요</label>
        <select id="tool-select" v-model="tool" class="select">
          <option v-if="!toolOptions.length" value="">도구 목록을 불러오지 못했어요</option>
          <option v-for="o in toolOptions" :key="o.key" :value="o.key">{{ o.label }}</option>
        </select>
      </div>

      <p class="label" style="margin-top:14px">이렇게 물어볼 수 있어요</p>
      <div class="stickers">
        <button v-for="[label, q] in EXAMPLES" :key="label" type="button" class="sticker" @click="pickExample(q)">{{ label }}</button>
      </div>

      <form class="ai-form" @submit.prevent="send">
        <label class="label" for="ai-message">질문</label>
        <textarea id="ai-message" ref="msgEl" v-model="message" class="textarea" rows="3" maxlength="500" placeholder="예) 제주 숙박 추천해줘" required
                  @keydown.ctrl.enter.prevent="send" @keydown.meta.enter.prevent="send"></textarea>
        <div class="ai-form-foot">
          <span class="muted">{{ message.length }} / 500 · Ctrl+Enter 로 보내요</span>
          <button class="btn btn-coral" type="submit" :disabled="sending">{{ sending ? '생각 중…' : '물어보기' }}</button>
        </div>
      </form>
    </section>

    <section v-if="result" ref="resultEl" class="ai-result" aria-live="polite">
      <div class="ai-answer">
        <div class="ai-answer-head">
          <span class="tag coral">{{ MODE_LABEL[result.mode] || result.mode }}</span>
          <span class="muted">총 {{ result.elapsedMs }}ms · 도구 {{ result.toolCalls.length }}회</span>
        </div>
        <p class="ai-answer-text">{{ result.answer || '' }}</p>
      </div>

      <div class="ai-trace">
        <h2 class="ai-h">도구 실행 기록</h2>
        <p v-if="!result.toolCalls.length" class="muted">도구를 호출하지 않았어요.</p>
        <ol class="ai-timeline">
          <li v-for="c in result.toolCalls" :key="c.order" class="ai-call" :class="{ fail: !c.success }">
            <div class="ai-call-head">
              <span class="ai-call-order">{{ c.order }}</span><b>{{ c.tool }}</b>
              <span class="tag" :class="{ coral: !c.success }">{{ c.success ? '성공' : '실패' }}</span>
              <span class="muted">{{ c.elapsedMs }}ms</span>
            </div>
            <code class="ai-call-input">{{ JSON.stringify(c.input) }}</code>
            <p class="ai-call-summary">{{ c.summary || '' }}</p>
          </li>
        </ol>

        <div v-if="result.plannedSteps && result.plannedSteps.length">
          <h2 class="ai-h">계획한 단계</h2>
          <ol class="ai-steps"><li v-for="(t, i) in result.plannedSteps" :key="i">{{ t }}</li></ol>
        </div>
        <div v-if="result.skippedSteps && result.skippedSteps.length">
          <h2 class="ai-h">호출하지 않은 단계</h2>
          <ul class="ai-skips"><li v-for="(t, i) in result.skippedSteps" :key="i">{{ t }}</li></ul>
        </div>
      </div>
    </section>
  </main>
</template>
