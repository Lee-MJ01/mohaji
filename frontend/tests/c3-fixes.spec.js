import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';

import { useAuthStore } from '@/stores/auth';
import { useRoomStore } from '@/stores/room';
import { estimateMinutes } from '@/utils/route';
import { avatarColor, avatarLabel } from '@/utils/avatar';
import AppHeader from '@/components/layout/AppHeader.vue';
import PostcardCard from '@/components/common/PostcardCard.vue';
import PhotoGallery from '@/components/attraction/PhotoGallery.vue';
import EmailInput from '@/components/common/EmailInput.vue';
import DraftCard from '@/components/ai/DraftCard.vue';
import AiAssistPanel from '@/components/ai/AiAssistPanel.vue';
import CommentList from '@/components/board/CommentList.vue';
import MemberActionBar from '@/components/room/MemberActionBar.vue';
import JoinView from '@/views/member/JoinView.vue';
import QnaListView from '@/views/qna/QnaListView.vue';
import AttractionSearchPanel from '@/components/plan/AttractionSearchPanel.vue';

vi.mock('@/api/attractions', () => ({
  attractionsApi: {
    list: vi.fn().mockResolvedValue({ items: [], total: 0 }),
    photos: vi.fn().mockResolvedValue([]),
  },
}));
vi.mock('@/api/places', () => ({
  placesApi: {
    status: vi.fn().mockResolvedValue({ available: true }),
    search: vi.fn().mockResolvedValue({ live: true, places: [] }),
  },
}));
vi.mock('@/api/regions', () => ({
  regionsApi: { sidos: vi.fn().mockResolvedValue([{ sidoCode: 6, sidoName: '부산' }]) },
}));
vi.mock('@/api/community', () => ({
  boardsApi: {
    comments: vi.fn().mockResolvedValue([]),
    addComment: vi.fn(),
    updateComment: vi.fn(),
    removeComment: vi.fn(),
  },
}));
vi.mock('@/api/rooms', () => ({
  roomsApi: {
    nudge: vi.fn().mockResolvedValue({ message: '방장님께 살짝 재촉했어요!', cooldownSeconds: 1800 }),
    nudgeCooldowns: vi.fn().mockResolvedValue({}),
    requestPermission: vi.fn(),
  },
}));
vi.mock('@/api/qna', () => ({
  qnaApi: {
    list: vi.fn().mockResolvedValue({
      items: [{ qnaId: 1, title: '테스트 질문', status: 'WAITING', userName: '홍길동', createdAt: '2026-12-09T10:00:00', hit: 3, answerCount: 0, isSecret: false }],
      total: 1, page: 1, size: 10, totalPages: 1,
    }),
  },
}));

import { attractionsApi } from '@/api/attractions';
import { placesApi } from '@/api/places';
import { boardsApi } from '@/api/community';
import { roomsApi } from '@/api/rooms';

const stub = { template: '<div />' };
async function makeRouter(path = '/') {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: stub },
      { path: '/plans', component: stub },
      { path: '/plans/new', name: 'plan-new', component: stub },
      { path: '/rooms', component: stub },
      { path: '/attractions', component: stub },
      { path: '/ai', component: stub },
      { path: '/taste', component: stub },
      { path: '/hotplaces', component: stub },
      { path: '/news', component: stub },
      { path: '/chargers', component: stub },
      { path: '/notices', component: stub },
      { path: '/boards', component: stub },
      { path: '/qna', name: 'qna', component: stub },
      { path: '/qna/new', component: stub },
      { path: '/qna/:id', component: stub },
      { path: '/members/login', name: 'login', component: stub },
      { path: '/members/join', name: 'join', component: stub },
      { path: '/members/mypage', component: stub },
      { path: '/friends', component: stub },
    ],
  });
  await router.push(path);
  await router.isReady();
  return router;
}

describe('C3 UX 개선 검증 (U1~U16)', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
  });

  it('U1/U2: 모바일 헤더는 비로그인 로그인·로그인 내 정보를 유지하고 회원가입·로그아웃은 데스크톱 전용 표시를 단다', async () => {
    const router = await makeRouter();
    const wGuest = mount(AppHeader, { global: { plugins: [router] } });
    expect(wGuest.get('.user a[href^="/members/login"]').classes()).not.toContain('user-desktop-only');
    expect(wGuest.get('.user a[href^="/members/join"]').classes()).toContain('user-desktop-only');

    useAuthStore().user = { userId: 'u1', userName: '테스터', role: 'USER' };
    const wUser = mount(AppHeader, { global: { plugins: [router] } });
    expect(wUser.get('.user a[href="/members/mypage"]').classes()).not.toContain('user-desktop-only');
    expect(wUser.findAll('.user a').find((a) => a.text() === '로그아웃').classes()).toContain('user-desktop-only');
  });

  it('U4: 이미지가 없는 관광지 카드는 NO IMAGE 대신 사진 준비 중을 표시한다', async () => {
    const router = await makeRouter();
    const w = mount(PostcardCard, {
      props: { a: { no: 1, title: '해운대', contentTypeId: 12, sidoName: '부산' } },
      global: { plugins: [router] },
    });
    expect(w.text()).toContain('사진 준비 중');
    expect(w.text()).not.toContain('NO IMAGE');
  });

  it('U5: PhotoGallery 는 http/https·썸네일 중복 사진을 한 장으로 정리한다', async () => {
    attractionsApi.photos.mockResolvedValue([
      { url: 'http://tong.visitkorea.or.kr/cms/1_image2_1.jpg', source: 'TOUR_API', title: '해운대' },
      { url: 'https://tong.visitkorea.or.kr/cms/1_image3_1.jpg', source: 'TOUR_API', title: '해운대' },
      { url: 'https://tong.visitkorea.or.kr/cms/2_image2_1.jpg', source: 'TOUR_API', title: '해운대' },
    ]);
    const w = mount(PhotoGallery, { props: { attraction: { no: 1, title: '해운대' } } });
    await flushPromises();
    expect(w.findAll('.thumbs button')).toHaveLength(2);
  });

  it('U7: 숙박이 아닌 카카오 결과는 숙소로 담기 버튼을 숨기고, 검색 닫기 시 임시 핀을 비운다', async () => {
    useAuthStore().user = { userId: 'u1' };
    placesApi.status.mockResolvedValue({ available: true });
    placesApi.search.mockResolvedValue({
      live: true,
      places: [
        { kakaoId: '1', kind: 'PLACE', name: '해운대 국밥', category: '한식', sidoCode: 6 },
        { kakaoId: '2', kind: 'HOTEL', name: '해운대 호텔', category: '호텔', sidoCode: 6 },
      ],
    });
    const viewport = { bounds: { minLat: 35, maxLat: 35.4, minLng: 128.9, maxLng: 129.2 }, center: { lat: 35.2, lng: 129 }, revision: 0 };
    const w = mount(AttractionSearchPanel, {
      props: { viewport, modelValue: true },
    });
    await flushPromises();
    await w.get('input[name="search-keyword"]').setValue('해운대');
    await w.get('form').trigger('submit');
    await flushPromises();

    // 일반 식당은 숙소로 담기 버튼이 없고, 호텔은 장소로 담기 버튼이 있다
    expect(w.find('[aria-label="숙소로 담기"]').exists()).toBe(false);
    expect(w.find('[aria-label="장소로 담기"]').exists()).toBe(true);

    // 검색 닫기 시 빈 results/places 를 내보내 임시 핀 정리
    await w.get('[aria-label="검색 결과 닫기"]').trigger('click');
    expect(w.emitted('results').at(-1)).toEqual([[]]);
    expect(w.emitted('places').at(-1)).toEqual([[]]);
  });

  it('U8: 장거리 자동차 추정 시간이 고속도로 기준으로 보정된다', () => {
    const min = estimateMinutes(325, 'CAR');
    expect(min).toBeGreaterThanOrEqual(270);
    expect(min).toBeLessThanOrEqual(330);
  });

  it('U9: AI 추천 서랍은 Day 선택기를 보여 주고 선택 이벤트를 내보낸다', async () => {
    const w = mount(AiAssistPanel, {
      props: { page: 'editor', days: ['Day 1', 'Day 2'], selectedDay: 0 },
    });
    await w.get('.ai-assist-fab').trigger('click');
    const btns = w.findAll('.ai-day-btn');
    expect(btns.map((b) => b.text())).toEqual(['Day 1', 'Day 2']);
    await btns[1].trigger('click');
    expect(w.emitted('select-day')).toEqual([[1]]);
  });

  it('U11: 날짜 미정 초안 저장 폼에 취소 버튼이 있고 누르면 닫힌다', async () => {
    const router = await makeRouter('/ai');
    useAuthStore().user = { userId: 'u1' };
    const w = mount(DraftCard, {
      props: {
        draft: { draftId: 'd1', title: '부산 1박', undated: true, days: [{ dayNo: 1, items: [] }, { dayNo: 2, items: [] }] },
      },
      global: { plugins: [router] },
    });
    await w.findAll('button').find((b) => b.text().includes('여행 계획으로 저장')).trigger('click');
    expect(w.find('input[name="startDate"]').exists()).toBe(true);
    const cancelBtn = w.findAll('button').find((b) => b.text() === '취소');
    expect(cancelBtn).toBeTruthy();
    await cancelBtn.trigger('click');
    expect(w.find('input[name="startDate"]').exists()).toBe(false);
  });

  it('U12: 재촉하기 버튼은 서버 쿨다운 남은 시간을 표시하고 비활성화된다', async () => {
    const room = useRoomStore();
    room.snapshot = { room: { roomId: 'r1' } };
    roomsApi.nudgeCooldowns.mockResolvedValue({ DATES: 900 });
    const w = mount(MemberActionBar, { props: { topic: 'DATES', nudgeLabel: '🔔 재촉하기', showRequest: false } });
    await flushPromises();
    const btn = w.get('button');
    expect(btn.attributes('disabled')).toBeDefined();
    expect(btn.text()).toContain('15분 남음');
  });

  it('U13: 아바타는 2글자 이니셜과 사용자별 고유 색상을 만든다', () => {
    expect(avatarLabel('김철수')).toBe('철수');
    expect(avatarLabel('김영희')).toBe('영희');
    expect(avatarLabel('테스터1')).toBe('테1');
    expect(avatarLabel('테스터2')).toBe('테2');
    expect(avatarLabel('테스트유저A')).toBe('테A');
    expect(avatarLabel('테스트유저b')).toBe('테B');
    expect(avatarColor('user1')).toMatch(/^#[0-9a-f]{6}$/i);
  });

  it('U14: EmailInput 은 한 칸으로 입력받아 아이디와 도메인을 분리해 내보내고, JoinView 는 비밀번호 규칙을 미리 안내한다', async () => {
    const wEmail = mount(EmailInput, { props: { emailId: '', emailDomain: '' } });
    const input = wEmail.get('input[type="email"]');
    await input.setValue('trip@ssafy.com');
    expect(wEmail.emitted('update:emailId').at(-1)).toEqual(['trip']);
    expect(wEmail.emitted('update:emailDomain').at(-1)).toEqual(['ssafy.com']);

    const router = await makeRouter('/members/join');
    const wJoin = mount(JoinView, { global: { plugins: [router] } });
    expect(wJoin.text()).toContain('비밀번호는 8자 이상으로 입력해 주세요.');
  });

  it('U15: CommentList 는 비로그인 때 입력창 대신 로그인 안내를 보여 주고, 로그인 작성자에겐 수정 버튼을 제공한다', async () => {
    boardsApi.comments.mockResolvedValue([
      { commentId: 10, boardId: 1, userId: 'u1', userName: '테스터', content: '좋은 글이에요', createdAt: '2026-12-09T11:00:00' },
    ]);
    const wGuest = mount(CommentList, { props: { boardId: 1 } });
    await flushPromises();
    expect(wGuest.find('form.comment-form').exists()).toBe(false);
    expect(wGuest.text()).toContain('로그인하면 댓글을 남길 수 있어요.');

    useAuthStore().user = { userId: 'u1', userName: '테스터' };
    const wUser = mount(CommentList, { props: { boardId: 1 } });
    await flushPromises();
    expect(wUser.find('form.comment-form').exists()).toBe(true);
    const editBtn = wUser.findAll('button').find((b) => b.text() === '수정');
    expect(editBtn).toBeTruthy();
    await editBtn.trigger('click');
    expect(wUser.find('input[name="edit-comment-10"]').exists()).toBe(true);
  });

  it('U16: QnA 목록은 모바일 카드 영역과 비로그인 시에도 질문하기 버튼을 제공한다', async () => {
    const router = await makeRouter('/qna');
    const w = mount(QnaListView, { global: { plugins: [router] } });
    await flushPromises();
    expect(w.find('.qna-cards .qna-card').exists()).toBe(true);
    const writeBtn = w.findAll('button').find((b) => b.text().includes('질문하기'));
    expect(writeBtn).toBeTruthy();
  });
});
