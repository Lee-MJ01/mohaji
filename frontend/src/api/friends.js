import http from './http';

const data = (r) => r.data;
const id = (userId) => encodeURIComponent(userId);

/** 친구 API — 서버 FriendRestController 와 1:1 (전부 로그인 필요) */
export const friendsApi = {
  /** { friends, received, sent } : 각 항목 { userId, userName, at } */
  list: () => http.get('/friends').then(data),
  /** 같은 여행방에 있는 사람 중 아직 친구가 아닌 사람 [{ userId, userName, rooms }] */
  suggestions: () => http.get('/friends/suggestions').then(data),
  /** 이름 또는 아이디로 회원 검색 [{ userId, userName, relation }] */
  search: (q) => http.get('/friends/search', { params: { q } }).then(data),
  /** { status: 'PENDING' | 'ACCEPTED', message } — 상대가 먼저 보냈으면 바로 친구 */
  request: (userId) => http.post('/friends/requests', { userId }).then(data),
  accept: (userId) => http.post(`/friends/requests/${id(userId)}/accept`).then(data),
  /** 받은 요청 거절 · 보낸 요청 취소 */
  dismiss: (userId) => http.delete(`/friends/requests/${id(userId)}`).then(data),
  unfriend: (userId) => http.delete(`/friends/${id(userId)}`).then(data),
};
