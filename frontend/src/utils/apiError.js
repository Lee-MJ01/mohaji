import router from '@/router';
import { useToastStore } from '@/stores/toast';

/** 오류 공통 처리 : 401 이면 로그인 화면(redirect 포함), 그 밖에는 토스트 */
export function handleApiError(e) {
  if (e && e.status === 401) {
    router.push({ name: 'login', query: { redirect: router.currentRoute.value.fullPath } });
    return;
  }
  useToastStore().show((e && e.message) || '문제가 생겼어요.', 'err');
}
