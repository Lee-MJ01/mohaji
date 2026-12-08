import http from '@/api/http';

const data = (r) => r.data;
const BASE = '/admin';

/** 관리자 API (/api/admin/**) — 사용자 앱 번들에는 들어가지 않는다 */
export const adminAuthApi = {
  me: () => http.get(`${BASE}/auth/me`).then(data),
  login: (userId, userPw) => http.post(`${BASE}/auth/login`, { userId, userPw }).then(data),
  logout: () => http.post(`${BASE}/auth/logout`).then(data),
  changePassword: (currentPassword, newPassword) => http.put(`${BASE}/auth/password`, { currentPassword, newPassword }).then(data),
};

export const adminApi = {
  stats: () => http.get(`${BASE}/stats`).then(data),
  logs: (limit = 10) => http.get(`${BASE}/logs`, { params: { limit } }).then(data),

  notices: (params) => http.get(`${BASE}/notices`, { params }).then(data),
  notice: (id) => http.get(`${BASE}/notices/${id}`).then(data),
  createNotice: (body) => http.post(`${BASE}/notices`, body).then(data),
  updateNotice: (id, body) => http.put(`${BASE}/notices/${id}`, body).then(data),
  removeNotice: (id) => http.delete(`${BASE}/notices/${id}`).then(data),

  qnaList: (params) => http.get(`${BASE}/qna`, { params }).then(data),
  qna: (id) => http.get(`${BASE}/qna/${id}`).then(data),
  addAnswer: (id, content) => http.post(`${BASE}/qna/${id}/answers`, { content }).then(data),
  updateAnswer: (answerId, content) => http.put(`${BASE}/qna/answers/${answerId}`, { content }).then(data),
  removeAnswer: (answerId) => http.delete(`${BASE}/qna/answers/${answerId}`).then(data),
  removeQna: (id) => http.delete(`${BASE}/qna/${id}`).then(data),

  contents: (params) => http.get(`${BASE}/contents`, { params }).then(data),
  plans: (params) => http.get(`${BASE}/plans`, { params }).then(data),
  setFeatured: (id, featured, note) => http.put(`${BASE}/plans/${id}/featured`, { featured, note }).then(data),
  removeBoard: (id) => http.delete(`${BASE}/boards/${id}`).then(data),
  removeComment: (id) => http.delete(`${BASE}/comments/${id}`).then(data),
  removeHotplace: (id) => http.delete(`${BASE}/hotplaces/${id}`).then(data),

  accounts: () => http.get(`${BASE}/accounts`).then(data),
  createAccount: (body) => http.post(`${BASE}/accounts`, body).then(data),

  crawlNews: () => http.post(`${BASE}/news/crawl`, null, { timeout: 120000 }).then(data),

  createAttraction: (body) => http.post(`${BASE}/attractions`, body).then(data),
  updateAttraction: (no, body) => http.put(`${BASE}/attractions/${no}`, body).then(data),
  removeAttraction: (no) => http.delete(`${BASE}/attractions/${no}`).then(data),
  uploadImage: (file) => {
    const fd = new FormData();
    fd.append('image', file);
    return http.post(`${BASE}/attractions/image`, fd, { timeout: 60000 }).then(data);
  },
};
