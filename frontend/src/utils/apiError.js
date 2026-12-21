import router from '@/router';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';

/**
 * 로그인이 필요한 동작 앞에서 미리 확인 : 로그인 중이면 true.
 * 아니면 서버를 부르지 않고(401 오류 없이) 안내 문구를 띄운 뒤 로그인 화면(redirect 포함)으로 보낸다.
 */
export function requireLogin(message = '로그인하면 쓸 수 있어요. 로그인 화면으로 이동할게요.', redirect = null) {
  if (useAuthStore().isLoggedIn) return true;
  useToastStore().show(message);
  router.push({ name: 'login', query: { redirect: redirect || router.currentRoute.value.fullPath } });
  return false;
}

/** 오류 공통 처리 : 401 이면 로그인 상태에선 세션 만료 강제 전환, 비로그인이면 로그인 화면(redirect 포함), 그 밖에는 토스트 */
export function handleApiError(e, options) {
  if (e && e.status === 401) {
    const targetRouter = options?.router ?? router;
    const auth = useAuthStore();
    if (auth.isLoggedIn) {
      Promise.resolve(auth.expireSession(targetRouter, options)).catch(() => {});
    } else {
      targetRouter.push({ name: 'login', query: { redirect: targetRouter.currentRoute.value.fullPath } });
    }
    return;
  }
  useToastStore().show((e && e.message) || '문제가 생겼어요.', 'err');
}
