import http from './http';

const data = (r) => r.data;

export const aiApi = {
  listConversations: () => http.get('/ai/conversations').then(data),
  getConversation: (id) => http.get(`/ai/conversations/${encodeURIComponent(id)}`).then(data),
  deleteConversation: (id) => http.delete(`/ai/conversations/${encodeURIComponent(id)}`).then(data),
  getDraft: (id) => http.get(`/ai/drafts/${encodeURIComponent(id)}`).then(data),
  getDraftAlternatives: (id, { dayNo, seq }) =>
    http.get(`/ai/drafts/${encodeURIComponent(id)}/alternatives`, { params: { dayNo, seq } }).then(data),
  swapDraftItem: (id, { dayNo, seq, attractionNo }) =>
    http.patch(`/ai/drafts/${encodeURIComponent(id)}/items`, { dayNo, seq, attractionNo }).then(data),
  saveDraftAsPlan: (id, startDate) => http.post(`/ai/drafts/${encodeURIComponent(id)}/plan`,
    startDate ? { startDate } : undefined).then(data),
  recommend: (body, { signal } = {}) => http.post('/ai/recommend', body, { signal }).then(data),
  roomBriefing: (roomId, { signal } = {}) => http.get(`/ai/rooms/${encodeURIComponent(roomId)}/briefing`, { signal }).then(data),
};

export function recommend(body, { signal } = {}) {
  return aiApi.recommend(body, { signal });
}

/**
 * SSE 조각을 받아 이벤트 단위로 돌려 주는 파서.
 * 조각이 어디서 끊겨도 빈 줄(\n\n)이 올 때까지 모아 두었다가 이벤트 1개로 합친다.
 * done 이후에 오는 이벤트는 무시한다.
 */
export function createSseParser(onEvent) {
  let buf = '';
  let finished = false;

  function dispatch(block) {
    let name = 'message';
    const dataLines = [];
    for (const line of block.split('\n')) {
      if (!line || line.startsWith(':')) continue;
      const idx = line.indexOf(':');
      const field = idx < 0 ? line : line.slice(0, idx);
      let value = idx < 0 ? '' : line.slice(idx + 1);
      if (value.startsWith(' ')) value = value.slice(1);
      if (field === 'event') name = value;
      else if (field === 'data') dataLines.push(value);
    }
    if (!dataLines.length && name === 'message') return;
    const raw = dataLines.join('\n');
    let payload = raw;
    try { payload = raw ? JSON.parse(raw) : {}; } catch { /* JSON 이 아니면 문자열 그대로 */ }
    if (name === 'done') finished = true;
    onEvent(name, payload);
  }

  return {
    push(chunk) {
      if (finished) return;
      buf += String(chunk).replace(/\r\n/g, '\n');
      let at;
      while (!finished && (at = buf.indexOf('\n\n')) >= 0) {
        const block = buf.slice(0, at);
        buf = buf.slice(at + 2);
        dispatch(block);
      }
      if (finished) buf = '';
    },
    /** 스트림이 끝났을 때 남은 조각이 완결된 이벤트면 마저 내보낸다 */
    end() {
      if (!finished && buf.trim()) dispatch(buf);
      buf = '';
    },
  };
}

function httpError(status, message) {
  return Object.assign(new Error(message), { status });
}

const FRIENDLY = {
  400: '질문을 다시 확인해 주세요. 500자까지 보낼 수 있어요.',
  401: '로그인이 필요해요.',
  403: '이 대화에는 접근할 수 없어요.',
  429: '잠시 후 다시 물어봐 주세요. 너무 자주 보냈어요.',
  503: '지금은 AI 도우미를 쓸 수 없어요. 잠시 후 다시 시도해 주세요.',
};

/** 대화 한 턴을 SSE 로 받는다. 스트림 전에 나는 오류는 일반 JSON 이라 Error(status) 로 던진다 */
export async function streamChat({ conversationId, message, roomId, greeting }, onEvent, signal) {
  let res;
  const payload = { conversationId: conversationId || null, message };
  if (roomId) payload.roomId = roomId;
  if (greeting) payload.greeting = greeting;
  try {
    res = await fetch('/api/ai/chat/stream', {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream' },
      body: JSON.stringify(payload),
      signal,
    });
  } catch (e) {
    if (e && e.name === 'AbortError') throw e;
    throw httpError(0, '연결이 원활하지 않아요. 인터넷 연결을 확인하고 다시 시도해 주세요.');
  }

  const type = res.headers.get('content-type') || '';
  if (!res.ok || !type.includes('text/event-stream')) {
    let msg = '';
    try { msg = (await res.json())?.message || ''; } catch { /* 본문이 JSON 이 아님 */ }
    // 429 는 이유(분당·하루·비로그인 한도)가 여러 가지라 서버 안내를 먼저 보여 준다
    throw httpError(res.status, (res.status === 429 && msg) || FRIENDLY[res.status] || msg || '잠시 문제가 생겼어요. 잠시 후 다시 시도해 주세요.');
  }

  const parser = createSseParser(onEvent);
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  for (;;) {
    const { value, done } = await reader.read();
    if (done) break;
    parser.push(decoder.decode(value, { stream: true }));
  }
  parser.push(decoder.decode());
  parser.end();
}
