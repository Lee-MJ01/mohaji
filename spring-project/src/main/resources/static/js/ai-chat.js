/* =========================================================
   AI 여행 도우미 (/ai) : 모드 선택 → POST /api/ai/chat → 답변 + 도구 실행 기록 타임라인
   답변·기록은 textContent 로만 그린다 (LLM 출력·외부 텍스트를 HTML 로 해석하지 않는다)
   ========================================================= */
(() => {
  const MODE_DESC = {
    SINGLE: '고른 도구 1개만 LLM 에게 보여 줘요. LLM 이 그 도구를 부를지 스스로 정해요. (키 필요)',
    AGENT: '모든 도구를 LLM 에게 주고, 필요한 만큼 순서를 스스로 정해 연쇄 호출해요. (키 필요)',
    PLANNER: '서버가 질문을 분석해 호출할 도구와 순서를 정하고, 앞 결과를 다음 입력으로 넘겨요. 키가 없어도 조회 결과를 보여 줘요.',
  };
  const MODE_LABEL = { SINGLE: '단일 Tool', AGENT: 'AI 자동(다중)', PLANNER: '플래너(서버 주도)' };

  let mode = 'PLANNER';
  let sending = false;

  const $form = $('#ai-form');
  const $msg = $('#ai-message');
  const $send = $('#ai-send');

  /* ---------- 상태 배지 ---------- */
  async function loadStatus() {
    const el = $('#ai-status');
    try {
      const s = await api('/api/ai/status');
      el.textContent = s.aiAvailable ? `AI 연결됨 · ${s.model}` : '키 미설정 — 규칙 모드';
      el.dataset.on = s.aiAvailable ? '1' : '0';
    } catch (e) {
      el.textContent = '상태를 확인하지 못했어요';
    }
  }

  /* ---------- 모드 / 도구 선택 ---------- */
  function setMode(next) {
    mode = next;
    $$('#mode-chips .sticker').forEach((b) => {
      const on = b.dataset.mode === mode;
      b.classList.toggle('on', on);
      b.setAttribute('aria-checked', String(on));
    });
    $('#mode-desc').textContent = MODE_DESC[mode];
    $('#tool-field').classList.toggle('hidden', mode !== 'SINGLE');
  }

  async function loadTools() {
    const select = $('#tool-select');
    try {
      const tools = await api('/api/ai/tools');
      const seen = new Map();
      tools.forEach((t) => {
        if (!seen.has(t.key)) seen.set(t.key, []);
        seen.get(t.key).push(t.name);
      });
      select.innerHTML = [...seen.entries()]
        .map(([key, names]) => `<option value="${esc(key)}">${esc(key)} — ${esc(names.join(', '))}</option>`).join('');
      select.value = seen.has('attraction') ? 'attraction' : select.value;
    } catch (e) {
      select.innerHTML = '<option value="">도구 목록을 불러오지 못했어요</option>';
    }
  }

  /* ---------- 결과 그리기 ---------- */
  function li(text) {
    const el = document.createElement('li');
    el.textContent = text;
    return el;
  }

  function renderTrace(calls) {
    const list = $('#trace-list');
    list.replaceChildren();
    $('#trace-empty').classList.toggle('hidden', calls.length > 0);
    calls.forEach((c) => {
      const item = document.createElement('li');
      item.className = 'ai-call' + (c.success ? '' : ' fail');

      const head = document.createElement('div');
      head.className = 'ai-call-head';
      const order = document.createElement('span');
      order.className = 'ai-call-order';
      order.textContent = String(c.order);
      const name = document.createElement('b');
      name.textContent = c.tool;
      const state = document.createElement('span');
      state.className = 'tag' + (c.success ? '' : ' coral');
      state.textContent = c.success ? '성공' : '실패';
      const ms = document.createElement('span');
      ms.className = 'muted';
      ms.textContent = `${c.elapsedMs}ms`;
      head.append(order, name, state, ms);

      const input = document.createElement('code');
      input.className = 'ai-call-input';
      input.textContent = JSON.stringify(c.input);

      const summary = document.createElement('p');
      summary.className = 'ai-call-summary';
      summary.textContent = c.summary || '';

      item.append(head, input, summary);
      list.appendChild(item);
    });
  }

  function renderList(boxId, listId, items) {
    const list = $(listId);
    list.replaceChildren();
    (items || []).forEach((t) => list.appendChild(li(t)));
    $(boxId).classList.toggle('hidden', !items || items.length === 0);
  }

  function render(res) {
    $('#ai-result').classList.remove('hidden');
    $('#res-mode').textContent = MODE_LABEL[res.mode] || res.mode;
    $('#res-meta').textContent = `총 ${res.elapsedMs}ms · 도구 ${res.toolCalls.length}회`;
    $('#res-answer').textContent = res.answer || '';
    renderTrace(res.toolCalls || []);
    renderList('#plan-box', '#plan-list', res.plannedSteps);
    renderList('#skip-box', '#skip-list', res.skippedSteps);
    $('#ai-result').scrollIntoView({ behavior: reduceMotion ? 'auto' : 'smooth', block: 'start' });
  }

  /* ---------- 전송 ---------- */
  async function send() {
    if (sending) return;
    const message = $msg.value.trim();
    if (!message) { toast('질문을 입력해 주세요.', 'err'); $msg.focus(); return; }
    const tool = $('#tool-select').value;
    if (mode === 'SINGLE' && !tool) { toast('도구를 골라 주세요.', 'err'); return; }

    sending = true;
    $send.disabled = true;
    $send.textContent = '생각 중…';
    try {
      const body = { message, mode };
      if (mode === 'SINGLE') body.tool = tool;
      render(await api('/api/ai/chat', { method: 'POST', body }));
    } catch (e) {
      handleApiError(e);
    } finally {
      sending = false;
      $send.disabled = false;
      $send.textContent = '물어보기';
    }
  }

  /* ---------- 이벤트 ---------- */
  $('#mode-chips').addEventListener('click', (e) => {
    const b = e.target.closest('[data-mode]');
    if (b) setMode(b.dataset.mode);
  });
  $('#examples').addEventListener('click', (e) => {
    const b = e.target.closest('[data-q]');
    if (!b) return;
    $msg.value = b.dataset.q;
    $msg.dispatchEvent(new Event('input'));
    $msg.focus();
  });
  $msg.addEventListener('input', () => { $('#msg-count').textContent = String($msg.value.length); });
  $msg.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) { e.preventDefault(); send(); }
  });
  $form.addEventListener('submit', (e) => { e.preventDefault(); send(); });

  /* ---------- 시작 ---------- */
  setMode('PLANNER');
  loadStatus();
  loadTools();
  const q = new URLSearchParams(location.search).get('q');
  if (q) { $msg.value = q.slice(0, 500); $msg.dispatchEvent(new Event('input')); }
})();
