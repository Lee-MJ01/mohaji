import { createRouter, createWebHistory } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import { whenTallEnough } from './restoreScroll';

/*
 * 모든 View 는 지연 로딩. meta : title(문서 제목), requiresAuth, nav(헤더 active 키)
 * URL 은 기존 Thymeleaf 화면과 똑같이 유지한다.
 */
export const routes = [
  { path: '/', name: 'home', component: () => import('@/views/HomeView.vue'), meta: { nav: 'home' } },
  // 관광지 (F101~F103, F111~F114 위젯)
  { path: '/attractions', name: 'attractions', component: () => import('@/views/attraction/AttractionListView.vue'), meta: { title: '관광지 찾기', nav: 'attractions' } },
  { path: '/attractions/:no(\\d+)', name: 'attraction-detail', component: () => import('@/views/attraction/AttractionDetailView.vue'), meta: { title: '관광지', nav: 'attractions' } },
  // 여행 계획 (F104) — /plans/new 가 /plans/:id 보다 먼저. 새 계획은 로그인 없이 만들고 저장할 때만 로그인
  { path: '/plans', name: 'plans', component: () => import('@/views/plan/PlanListView.vue'), meta: { title: '여행 계획', nav: 'plans', requiresAuth: true } },
  { path: '/plans/new', name: 'plan-new', component: () => import('@/views/plan/PlanEditorView.vue'), meta: { title: '새 여행 계획', nav: 'plans' } },
  { path: '/plans/:id(\\d+)', name: 'plan-view', component: () => import('@/views/plan/PlanView.vue'), meta: { title: '여행 계획', nav: 'plans' } },
  { path: '/plans/:id(\\d+)/edit', name: 'plan-edit', component: () => import('@/views/plan/PlanEditorView.vue'), meta: { title: '여행 계획 수정', nav: 'plans', requiresAuth: true } },
  // 여행방 (7단계) — /rooms/join/:token 이 /rooms/:id 보다 먼저
  { path: '/rooms', name: 'rooms', component: () => import('@/views/room/RoomListView.vue'), meta: { title: '여행방', nav: 'rooms', requiresAuth: true } },
  { path: '/rooms/join/:token', name: 'room-join', component: () => import('@/views/room/RoomJoinView.vue'), meta: { title: '여행방 들어가기', nav: 'rooms' } },
  { path: '/taste', name: 'taste', component: () => import('@/views/member/TasteView.vue'), meta: { title: '여행 취향 테스트' } },
  { path: '/bookmarks', name: 'bookmarks', component: () => import('@/views/member/BookmarksView.vue'), meta: { title: '내 찜 폴더', requiresAuth: true } },
  { path: '/friends', name: 'friends', component: () => import('@/views/member/FriendsView.vue'), meta: { title: '친구', nav: 'rooms', requiresAuth: true } },
  { path: '/rooms/:id', name: 'room', component: () => import('@/views/room/RoomView.vue'), meta: { title: '여행방', nav: 'rooms', requiresAuth: true } },
  // 핫플레이스 (F105)
  { path: '/hotplaces', name: 'hotplaces', component: () => import('@/views/hotplace/HotplaceListView.vue'), meta: { title: '핫플레이스', nav: 'hotplaces' } },
  { path: '/hotplaces/new', name: 'hotplace-new', component: () => import('@/views/hotplace/HotplaceFormView.vue'), meta: { title: '핫플 붙이기', nav: 'hotplaces', requiresAuth: true } },
  { path: '/hotplaces/:id(\\d+)', name: 'hotplace-detail', component: () => import('@/views/hotplace/HotplaceDetailView.vue'), meta: { title: '핫플레이스', nav: 'hotplaces' } },
  { path: '/hotplaces/:id(\\d+)/edit', name: 'hotplace-edit', component: () => import('@/views/hotplace/HotplaceFormView.vue'), meta: { title: '핫플 수정', nav: 'hotplaces', requiresAuth: true } },
  // 충전소(F114)·AI 도우미
  { path: '/chargers', name: 'chargers', component: () => import('@/views/charger/ChargerView.vue'), meta: { title: '전기차 충전소', nav: 'chargers' } },
  { path: '/ai', name: 'ai', component: () => import('@/views/ai/AiChatView.vue'), meta: { title: 'AI 여행 도우미', nav: 'ai' } },
  // 커뮤니티 : 자유게시판(F110)·공지(F109)·뉴스(F106)
  { path: '/boards', name: 'board', component: () => import('@/views/board/BoardListView.vue'), meta: { title: '자유게시판', nav: 'community' } },
  { path: '/boards/new', name: 'board-new', component: () => import('@/views/board/BoardFormView.vue'), meta: { title: '글쓰기', nav: 'community', requiresAuth: true } },
  { path: '/boards/:id(\\d+)', name: 'board-detail', component: () => import('@/views/board/BoardDetailView.vue'), meta: { title: '자유게시판', nav: 'community' } },
  { path: '/boards/:id(\\d+)/edit', name: 'board-edit', component: () => import('@/views/board/BoardFormView.vue'), meta: { title: '글 수정', nav: 'community', requiresAuth: true } },
  { path: '/notices', name: 'notice', component: () => import('@/views/notice/NoticeListView.vue'), meta: { title: '공지사항', nav: 'community' } },
  { path: '/notices/:id(\\d+)', name: 'notice-detail', component: () => import('@/views/notice/NoticeDetailView.vue'), meta: { title: '공지사항', nav: 'community' } },
  { path: '/news', name: 'news', component: () => import('@/views/news/NewsView.vue'), meta: { title: '여행 뉴스', nav: 'community' } },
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
  // 서비스 안내 (이용약관 · 개인정보 처리방침)
  { path: '/terms', name: 'terms', component: () => import('@/views/legal/TermsView.vue'), meta: { title: '이용약관' } },
  { path: '/privacy', name: 'privacy', component: () => import('@/views/legal/PrivacyView.vue'), meta: { title: '개인정보 처리방침' } },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/NotFoundView.vue'), meta: { title: '404', hideFooterGreeting: true } },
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
  if (to.name === 'login' && auth.user) {
    const rawRedirect = Array.isArray(to.query?.redirect) ? to.query.redirect[0] : to.query?.redirect;
    const target = safeRedirect(rawRedirect);
    return target.startsWith('/members/login') ? '/' : target;
  }
  return true;
}

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: (to, from, saved) => (saved ? whenTallEnough(saved) : { top: 0 }),
});

router.beforeEach(authGuard);
router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 뭐하지` : '뭐하지';
});

export default router;
