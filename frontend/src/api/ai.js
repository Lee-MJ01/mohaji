import http from './http';

const data = (r) => r.data;

export const aiApi = {
  status: () => http.get('/ai/status').then(data),
  tools: () => http.get('/ai/tools').then(data),
  // LLM 호출은 오래 걸릴 수 있어 이 요청만 타임아웃을 늘린다
  chat: (body) => http.post('/ai/chat', body, { timeout: 60000 }).then(data),
};
