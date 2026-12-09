import http from './http';

const data = (r) => r.data;

/** 인앱 알림 센터 API (F8·D7, 로그인 전용) */
export const notificationsApi = {
  unreadCount: () => http.get('/notifications/unread-count').then(data),
  list: (params = {}) => http.get('/notifications', { params }).then(data),
  markRead: (id) => http.patch(`/notifications/${id}/read`).then(data),
  markAllRead: () => http.post('/notifications/read-all').then(data),
  remove: (id) => http.delete(`/notifications/${id}`).then(data),
};
