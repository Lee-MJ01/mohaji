import { createRouter, createWebHistory } from 'vue-router';
import { useAuthStore } from '@/stores/auth';

/*
 * 모든 View 는 지연 로딩. meta : title(문서 제목), requiresAuth, requiresAdmin, nav(헤더 active 키)
 * URL 은 기존 Thymeleaf 화면과 똑같이 유지한다.
 */
export const routes = [
  { path: '/', name: 'home', component: () => import('@/views/HomeView.vue'), meta: { nav: 'home' } },
  // 관광지 (F101~F103, F111~F114 위젯)
  { path: '/attractions', name: 'attractions', component: () => import('@/views/attraction/AttractionListView.vue'), meta: { title: '관광지 찾기', nav: 'attractions' } },
  { path: '/attractions/:no(\\d+)', name: 'attraction-detail', component: () => import('@/views/attraction/AttractionDetailView.vue'), meta: { title: '관광지', nav: 'attractions' } },
  // 회원 (F107·F108)
  { path: '/members/login', name: 'login', component: () => import('@/views/member/LoginView.vue'), meta: { title: '로그인' } },
  { path: '/members/join', name: 'join', component: () => import('@/views/member/JoinView.vue'), meta: { title: '회원가입' } },
  { path: '/members/find-id', name: 'find-id', component: () => import('@/views/member/FindIdView.vue'), meta: { title: '아이디 찾기' } },
  { path: '/members/find-pw', name: 'find-pw', component: () => import('@/views/member/FindPwView.vue'), meta: { title: '비밀번호 찾기' } },
  { path: '/members/mypage', name: 'mypage', component: () => import('@/views/member/MyPageView.vue'), meta: { title: '내 정보', requiresAuth: true } },
  { path: '/members/modify', name: 'modify', component: () => import('@/views/member/ModifyView.vue'), meta: { title: '내 정보 수정', requiresAuth: true } },
  // QnA 게시판 (F115) — /qna/new 가 /qna/:id 보다 먼저, :id 는 숫자만
  { path: '/qna', name: 'qna', component: () => import('@/views/qna/QnaListView.vue'), meta: { title: 'QnA', nav: 'community' } },
  { path: '/qna/new', name: 'qna-new', component: () => import('@/views/qna/QnaFormView.vue'), meta: { title: '질문하기', nav: 'community', requiresAuth: true } },
  { path: '/qna/:id(\\d+)', name: 'qna-detail', component: () => import('@/views/qna/QnaDetailView.vue'), meta: { title: 'QnA', nav: 'community' } },
  { path: '/qna/:id(\\d+)/edit', name: 'qna-edit', component: () => import('@/views/qna/QnaFormView.vue'), meta: { title: '질문 수정', nav: 'community', requiresAuth: true } },
  { path: '/403', name: 'forbidden', component: () => import('@/views/ForbiddenView.vue'), meta: { title: '403' } },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/NotFoundView.vue'), meta: { title: '404' } },
];

/** 로그인 후 돌아갈 주소 : 내부 경로(/ 로 시작, // 아님)만 허용 — 오픈 리다이렉트 방지 */
export function safeRedirect(value) {
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') ? value : '/';
}

/** 라우터 가드 (테스트하기 쉽게 따로 export) */
export async function authGuard(to) {
  const auth = useAuthStore();
  if (!auth.loaded) await auth.fetchMe(); // 첫 진입 1회
  if (to.meta.requiresAuth && !auth.user) {
    return { name: 'login', query: { redirect: to.fullPath } };
  }
  if (to.meta.requiresAdmin && !auth.isAdmin) {
    return auth.user ? { name: 'forbidden' } : { name: 'login', query: { redirect: to.fullPath } };
  }
  return true;
}

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: (to, from, saved) => saved || { top: 0 },
});

router.beforeEach(authGuard);
router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · EnjoyTrip` : 'EnjoyTrip';
});

export default router;
