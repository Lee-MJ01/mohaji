import { createRouter, createWebHistory } from 'vue-router';
import { useAdminAuthStore } from './stores/adminAuth';
import { whenTallEnough } from '@/router/restoreScroll';

/*
 * 관리자 라우터 : history base 는 /admin (주소는 /admin/login, /admin/notices ...).
 * meta : title, public(로그인 없이 접근 가능)
 */
export const routes = [
  { path: '/login', name: 'login', component: () => import('./views/LoginView.vue'), meta: { title: '관리자 로그인', public: true } },
  {
    path: '/',
    component: () => import('./layout/AdminLayout.vue'),
    children: [
      { path: '', name: 'dashboard', component: () => import('./views/DashboardView.vue'), meta: { title: '대시보드' } },
      { path: 'notices', name: 'notices', component: () => import('./views/NoticesView.vue'), meta: { title: '공지 관리' } },
      { path: 'notices/new', name: 'notice-new', component: () => import('./views/NoticeFormView.vue'), meta: { title: '공지 쓰기' } },
      { path: 'notices/:id(\\d+)/edit', name: 'notice-edit', component: () => import('./views/NoticeFormView.vue'), meta: { title: '공지 수정' } },
      { path: 'qna', name: 'qna', component: () => import('./views/QnaView.vue'), meta: { title: 'QnA 답변' } },
      { path: 'qna/:id(\\d+)', name: 'qna-detail', component: () => import('./views/QnaDetailView.vue'), meta: { title: 'QnA 답변' } },
      { path: 'contents', name: 'contents', component: () => import('./views/ContentsView.vue'), meta: { title: '콘텐츠 관리' } },
      { path: 'attractions', name: 'attractions', component: () => import('./views/AttractionsView.vue'), meta: { title: '관광지 관리' } },
      { path: 'attractions/new', name: 'attraction-new', component: () => import('./views/AttractionFormView.vue'), meta: { title: '관광지 등록' } },
      { path: 'attractions/:no(\\d+)/edit', name: 'attraction-edit', component: () => import('./views/AttractionFormView.vue'), meta: { title: '관광지 수정' } },
      { path: 'news', name: 'news', component: () => import('./views/NewsView.vue'), meta: { title: '뉴스 수집' } },
      { path: 'accounts', name: 'accounts', component: () => import('./views/AccountsView.vue'), meta: { title: '관리자 계정' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: { name: 'dashboard' } },
];

/** 로그인 후 돌아갈 주소 : 내부 경로(/ 로 시작, // 아님)만 허용 — 오픈 리다이렉트 방지 */
export function safeRedirect(value) {
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') ? value : '/';
}

/** 라우터 가드 (테스트하기 쉽게 따로 export) : 비로그인은 /login, 로그인한 채 /login 이면 돌아갈 주소로 */
export async function adminGuard(to) {
  const auth = useAdminAuthStore();
  if (!auth.loaded) await auth.fetchMe();
  if (!to.meta.public && !auth.user) {
    return { name: 'login', query: { redirect: to.fullPath } };
  }
  if (to.name === 'login' && auth.user) {
    return safeRedirect(to.query?.redirect);
  }
  return true;
}

const router = createRouter({
  history: createWebHistory('/admin'),
  routes,
  scrollBehavior: (to, from, saved) => (saved ? whenTallEnough(saved) : { top: 0 }),
});

router.beforeEach(adminGuard);
router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 뭐하지 관리` : '뭐하지 관리';
});

export default router;
