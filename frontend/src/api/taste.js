import http from './http';

const data = (r) => r.data;

/** 여행 취향 밸런스 게임 API */
export const tasteApi = {
  /** { set, minPicked, axes:[{key,left,right}], questions:[{no,axis,emojiA,a,emojiB,b}] } */
  questions: () => http.get('/taste/questions').then(data),
  /** 아직 안 했으면 null (서버 204) */
  mine: () => http.get('/taste/me').then((r) => (r.status === 204 ? null : r.data)),
  /** answers : 질문 순서대로 'A'·'B'·'-' 한 글자씩 */
  preview: (answers) => http.post('/taste/preview', { answers }).then(data),
  save: (answers) => http.put('/taste/me', { answers }).then(data),
  reset: () => http.delete('/taste/me').then(data),
};
