import http from './http';

/** 상세 API 를 "보기"가 아닌 용도(홈 미리보기, 수정 폼 채우기)로 읽을 때 붙이는 설정 → 서버가 조회수를 세지 않는다 */
export const NO_VIEW = { headers: { 'X-No-View': '1' } };

/** 참여 조회수 알림 (target : boards, notices, qna, hotplaces, plans). 셌든 안 셌든 204 */
export const viewsApi = {
  engaged: (target, id) => http.post(`/views/${target}/${id}/engaged`),
};
