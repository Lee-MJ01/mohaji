import axios from 'axios';

const http = axios.create({ baseURL: '/api', withCredentials: true, timeout: 15000 });

/** 서버의 { message } 를 Error.message 로 통일하고 status 를 붙인다 */
http.interceptors.response.use(
  (res) => res,
  (err) => {
    const status = err.response?.status;
    const message = err.response?.data?.message || (status ? '요청을 처리하지 못했어요.' : '서버에 연결할 수 없어요.');
    return Promise.reject(Object.assign(new Error(message), { status }));
  },
);

export default http;
