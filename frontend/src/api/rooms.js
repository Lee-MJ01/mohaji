import http from './http';

const data = (r) => r.data;
const base = (id) => `/rooms/${id}`;

/** 여행방 API — 서버 컨트롤러와 1:1 */
export const roomsApi = {
  // 방·멤버·초대
  mine: () => http.get('/rooms').then(data),
  create: (title) => http.post('/rooms', { title }).then(data),
  snapshot: (id) => http.get(base(id)).then(data),
  rename: (id, title) => http.patch(base(id), { title }).then(data),
  remove: (id) => http.delete(base(id)).then(data),
  resetInvite: (id) => http.post(`${base(id)}/invite-token`).then(data),
  preview: (token) => http.get(`/rooms/join/${encodeURIComponent(token)}`).then(data),
  join: (token) => http.post(`/rooms/join/${encodeURIComponent(token)}`).then(data),
  /** 본인이면 나가기, 남이면 내보내기 */
  removeMember: (id, userId) => http.delete(`${base(id)}/members/${encodeURIComponent(userId)}`).then(data),
  /** 친구를 링크 없이 바로 넣기 */
  addFriend: (id, userId) => http.post(`${base(id)}/members`, { userId }).then(data),
  transferOwner: (id, userId) => http.post(`${base(id)}/owner`, { userId }).then(data),

  // 취향 합의 · 추천 (sidoCode 가 없으면 찜이 가장 많은 시도)
  taste: (id) => http.get(`${base(id)}/taste`).then(data),
  tasteRecommendations: (id, sidoCode, gugunCode) => http.get(`${base(id)}/taste/recommendations`, { params: { sidoCode: sidoCode || undefined, gugunCode: gugunCode || undefined } }).then(data),

  // 대화
  messages: (id, before) => http.get(`${base(id)}/messages`, { params: before ? { before } : {} }).then(data),
  send: (id, content) => http.post(`${base(id)}/messages`, { content }).then(data),

  // 날짜 맞추기·예산
  setDateWindow: (id, start, end) => http.put(`${base(id)}/date-window`, { start, end }).then(data),
  setMyDates: (id, days) => http.put(`${base(id)}/my-dates`, { days }).then(data),
  setTripDates: (id, start, end) => http.put(`${base(id)}/trip-dates`, { start, end }).then(data),
  setBudget: (id, budgetPerPerson) => http.put(`${base(id)}/budget`, { budgetPerPerson }).then(data),

  // 찜 (관광지 attractionNo 또는 카카오 장소 객체)
  addWish: (id, attractionNoOrBody, memo) => {
    const body = typeof attractionNoOrBody === 'object' && attractionNoOrBody !== null
      ? attractionNoOrBody
      : { attractionNo: attractionNoOrBody, memo };
    return http.post(`${base(id)}/wishes`, body).then(data);
  },
  updateWish: (id, wishId, memo) => http.patch(`${base(id)}/wishes/${wishId}`, { memo }).then(data),
  removeWish: (id, wishId) => http.delete(`${base(id)}/wishes/${wishId}`).then(data),
  like: (id, wishId) => http.put(`${base(id)}/wishes/${wishId}/like`).then(data),
  unlike: (id, wishId) => http.delete(`${base(id)}/wishes/${wishId}/like`).then(data),

  // 지출·정산 (F2)
  expenses: (id) => http.get(`${base(id)}/expenses`).then(data),
  addExpense: (id, body) => http.post(`${base(id)}/expenses`, body).then(data),
  updateExpense: (id, expenseId, body) => http.patch(`${base(id)}/expenses/${expenseId}`, body).then(data),
  removeExpense: (id, expenseId) => http.delete(`${base(id)}/expenses/${expenseId}`).then(data),
  /** 영수증 사진 올리기 → 저장 경로 + AI가 읽은 금액·날짜·상호 (multipart, AI 읽기 시간을 넉넉히) */
  scanReceipt: (id, file) => {
    const fd = new FormData();
    fd.append('image', file);
    return http.post(`${base(id)}/expenses/receipt-scan`, fd, { timeout: 45000 }).then(data);
  },
  /** 영수증 사진 보기 주소 (방 멤버 확인을 거치는 전용 API 경로) */
  receiptImageUrl: (id, path) => (
    id != null && path
      ? `/api/rooms/${encodeURIComponent(id)}/expenses/receipt-image?path=${encodeURIComponent(path)}`
      : ''
  ),

  // 할 일 (고칠 때는 값이 있는 것만, 담당자 비우기는 clearAssignee: true)
  addTask: (id, title, assigneeId) => http.post(`${base(id)}/tasks`, { title, assigneeId }).then(data),
  addTasksBatch: (id, titles) => http.post(`${base(id)}/tasks/batch`, { titles }).then(data),
  updateTask: (id, taskId, body) => http.patch(`${base(id)}/tasks/${taskId}`, body).then(data),
  removeTask: (id, taskId) => http.delete(`${base(id)}/tasks/${taskId}`).then(data),

  // 공동 방장 권한 요청·해제·재촉
  requestPermission: (id) => http.post(`${base(id)}/permission-requests`).then(data),
  permissionRequests: (id) => http.get(`${base(id)}/permission-requests`).then(data),
  myPermissionRequest: (id) => http.get(`${base(id)}/permission-requests/me`).then(data),
  approvePermission: (id, rid) => http.post(`${base(id)}/permission-requests/${rid}/approve`).then(data),
  rejectPermission: (id, rid) => http.post(`${base(id)}/permission-requests/${rid}/reject`).then(data),
  appointManager: (id, userId) => http.post(`${base(id)}/managers/${encodeURIComponent(userId)}`).then(data),
  revokeManager: (id, userId) => http.delete(`${base(id)}/managers/${encodeURIComponent(userId)}`).then(data),
  nudge: (id, topic) => http.post(`${base(id)}/nudges`, { topic }).then(data),
  nudgeCooldowns: (id) => http.get(`${base(id)}/nudges/cooldown`).then(data),

  // 우리 성향·궁합
};
