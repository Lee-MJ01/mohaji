import router from './router';
import { useAdminAuthStore } from './stores/adminAuth';
import { useToastStore } from '@/stores/toast';

/** 오류 공통 처리 : 401 이면 /admin/login (돌아올 주소 포함), 그 밖에는 토스트. 사용자 앱용 handleApiError 는 쓰지 않는다 */
export function handleAdminError(e) {
  if (e && e.status === 401) {
    useAdminAuthStore().clear();
    router.push({ name: 'login', query: { redirect: router.currentRoute.value.fullPath } });
    return;
  }
  useToastStore().show((e && e.message) || '문제가 생겼어요.', 'err');
}

/** 2026-11-30T09:05:00 → 2026.11.30 09:05 */
export const fmtDateTime = (s) => (s ? `${String(s).slice(0, 10).replaceAll('-', '.')} ${String(s).slice(11, 16)}` : '');

/** 관리 기록 action 코드 → 화면 문구 */
export const ACTION_LABELS = {
  NOTICE_CREATE: '공지 등록', NOTICE_UPDATE: '공지 수정', NOTICE_DELETE: '공지 삭제',
  ANSWER_CREATE: '답변 등록', ANSWER_UPDATE: '답변 수정', ANSWER_DELETE: '답변 삭제',
  BOARD_DELETE: '게시글 삭제', COMMENT_DELETE: '댓글 삭제', HOTPLACE_DELETE: '핫플 삭제', QNA_DELETE: 'QnA 삭제',
  ATTRACTION_CREATE: '관광지 등록', ATTRACTION_UPDATE: '관광지 수정', ATTRACTION_DELETE: '관광지 삭제',
  NEWS_CRAWL: '뉴스 수집', ACCOUNT_CREATE: '관리자 추가', PASSWORD_CHANGE: '비밀번호 변경',
  PLAN_FEATURED: '계획 추천 변경',
};
export const actionLabel = (a) => ACTION_LABELS[a] || a;
