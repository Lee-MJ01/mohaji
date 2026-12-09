import http from './http';

const data = (r) => r.data;

/** 개인 찜 폴더·장소 API (F7·D8, 로그인 전용) */
export const bookmarksApi = {
  folders: () => http.get('/bookmarks/folders').then(data),
  createFolder: (name) => http.post('/bookmarks/folders', { name }).then(data),
  renameFolder: (folderId, name) => http.patch(`/bookmarks/folders/${folderId}`, { name }).then(data),
  deleteFolder: (folderId) => http.delete(`/bookmarks/folders/${folderId}`).then(data),

  list: (params = {}) => http.get('/bookmarks', { params }).then(data),
  add: (body) => http.post('/bookmarks', body).then(data),
  update: (bookmarkId, body) => http.patch(`/bookmarks/${bookmarkId}`, body).then(data),
  remove: (bookmarkId) => http.delete(`/bookmarks/${bookmarkId}`).then(data),
};
