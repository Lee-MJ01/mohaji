import axios from 'axios';

const http = axios.create({ baseURL: '/api', withCredentials: true, timeout: 15000 });

/** 서버의 { message } 를 Error.message 로 통일하고 status 를 붙인다 */
http.interceptors.response.use(
  (res) => res,
  (err) => {
    const status = err.response?.status;
    const message = err.response?.data?.message || (status ? '잠시 문제가 생겼어요. 잠시 후 다시 시도해 주세요.' : '연결이 원활하지 않아요. 인터넷 연결을 확인하고 다시 시도해 주세요.');
    return Promise.reject(Object.assign(new Error(message), { status }));
  },
);

export default http;
