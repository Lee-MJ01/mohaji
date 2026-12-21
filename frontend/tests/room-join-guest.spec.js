import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { createMemoryHistory, createRouter, RouterView } from 'vue-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('@/api/rooms', () => ({
  roomsApi: { preview: vi.fn(), join: vi.fn() },
}));
vi.mock('@/api/auth', () => ({
  authApi: { session: vi.fn(), login: vi.fn(), logout: vi.fn() },
}));

import { authApi } from '@/api/auth';
import { roomsApi } from '@/api/rooms';
import { authGuard, routes } from '@/router';
import { useAuthStore } from '@/stores/auth';
import RoomJoinView from '@/views/room/RoomJoinView.vue';

const blank = { template: '<div />' };

async function mountJoin({ token = 'tok-123', user = null } = {}) {
  const pinia = createPinia();
  setActivePinia(pinia);
  const auth = useAuthStore(pinia);
  auth.loaded = true;
  auth.user = user;

  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', name: 'home', component: blank },
      { path: '/rooms', name: 'rooms', component: blank },
      { path: '/rooms/join/:token', name: 'room-join', component: RoomJoinView },
      { path: '/rooms/:id', name: 'room', component: blank },
      { path: '/members/login', name: 'login', component: blank },
      { path: '/members/join', name: 'join', component: blank },
    ],
  });
  const replaceSpy = vi.spyOn(router, 'replace');
  await router.push(`/rooms/join/${token}`);
  await router.isReady();

  const w = mount(RouterView, { global: { plugins: [router, pinia] } });
  await flushPromises();
  return { w, router, replaceSpy, auth };
}

describe('RoomJoinView 비로그인 초대 미리보기', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('비로그인 상태에서 방 정보 카드와 초대 주소 redirect 가 붙은 로그인·회원가입 링크를 보여 준다', async () => {
    roomsApi.preview.mockResolvedValue({
      title: '제주 여행', ownerName: '민지', memberCount: 3, full: false, alreadyMember: false, roomId: null,
    });

    const { w } = await mountJoin({ token: 'tok-123', user: null });
    expect(roomsApi.preview).toHaveBeenCalledWith('tok-123');
    expect(w.get('b').text()).toBe('민지님의 ‘제주 여행’ 방에 초대받았어요');
    expect(w.text()).toContain('지금 3명이 함께하고 있어요.');
    expect(w.text()).toContain('로그인하거나 가입하면 바로 들어갈 수 있어요.');

    const links = w.findAll('a');
    const loginLink = links.find((a) => a.text() === '로그인하고 들어가기');
    const joinLink = links.find((a) => a.text() === '회원가입');
    expect(loginLink.classes()).toContain('btn-coral');
    expect(loginLink.attributes('href')).toBe('/members/login?redirect=/rooms/join/tok-123');
    expect(joinLink.attributes('href')).toBe('/members/join?redirect=/rooms/join/tok-123');
    expect(w.find('button').exists()).toBe(false);
    w.unmount();
  });

  it('비로그인 상태에서 ownerName 이 null 이면 방 이름만 보여 준다', async () => {
    roomsApi.preview.mockResolvedValue({
      title: '부산 여행', ownerName: null, memberCount: 2, full: false, alreadyMember: false, roomId: null,
    });

    const { w } = await mountJoin({ token: 'tok-null', user: null });
    expect(w.get('b').text()).toBe('‘부산 여행’ 방에 초대받았어요');
    expect(w.text()).not.toContain('님의');
    w.unmount();
  });

  it('비로그인 + 방이 꽉 찼으면 꽉 참 화면을 보여 주고 홈으로 링크를 둔다', async () => {
    roomsApi.preview.mockResolvedValue({
      title: '제주 여행', ownerName: '민지', memberCount: 10, full: true, alreadyMember: false, roomId: null,
    });

    const { w } = await mountJoin({ token: 'tok-full', user: null });
    expect(w.text()).toContain('방이 꽉 찼어요');
    expect(w.text()).toContain('‘제주 여행’ 방은 더 들어갈 자리가 없어요.');
    expect(w.text()).not.toContain('로그인하고 들어가기');
    const link = w.get('a');
    expect(link.text()).toBe('홈으로');
    expect(link.attributes('href')).toBe('/');
    w.unmount();
  });

  it('오류 화면 링크는 비로그인이면 홈으로, 로그인이면 내 여행방 보기로 연결된다', async () => {
    roomsApi.preview.mockRejectedValue({ status: 403, message: 'forbidden' });

    const guest = await mountJoin({ token: 'bad', user: null });
    expect(guest.w.text()).toContain('초대 링크가 바뀌었거나 없는 방이에요.');
    expect(guest.w.get('a').text()).toBe('홈으로');
    expect(guest.w.get('a').attributes('href')).toBe('/');
    guest.w.unmount();

    const member = await mountJoin({ token: 'bad', user: { userId: 'ssafy', role: 'USER' } });
    expect(member.w.text()).toContain('초대 링크가 바뀌었거나 없는 방이에요.');
    expect(member.w.get('a').text()).toBe('내 여행방 보기');
    expect(member.w.get('a').attributes('href')).toBe('/rooms');
    member.w.unmount();
  });

  it('로그인 + 이미 멤버면 바로 /rooms/{roomId} 로 replace 한다', async () => {
    roomsApi.preview.mockResolvedValue({
      title: '제주 여행', ownerName: '민지', memberCount: 3, full: false, alreadyMember: true, roomId: 'room-42',
    });

    const { w, router, replaceSpy } = await mountJoin({
      token: 'tok-member',
      user: { userId: 'ssafy', role: 'USER' },
    });
    expect(replaceSpy).toHaveBeenCalledWith('/rooms/room-42');
    expect(router.currentRoute.value.fullPath).toBe('/rooms/room-42');
    w.unmount();
  });

  it('로그인 + 비멤버면 기존 들어가기 화면이 보이고 버튼 클릭으로 입장한다', async () => {
    roomsApi.preview.mockResolvedValue({
      title: '제주 여행', ownerName: '민지', memberCount: 3, full: false, alreadyMember: false, roomId: null,
    });
    roomsApi.join.mockResolvedValue({ roomId: 'room-42' });

    const { w, router } = await mountJoin({
      token: 'tok-enter',
      user: { userId: 'ssafy', role: 'USER' },
    });
    expect(w.get('b').text()).toBe('민지님의 ‘제주 여행’ 방에 들어갈까요?');
    await w.get('button').trigger('click');
    await flushPromises();
    expect(roomsApi.join).toHaveBeenCalledWith('tok-enter');
    expect(router.currentRoute.value.fullPath).toBe('/rooms/room-42');
    w.unmount();
  });

  it('room-join 라우트 정의에 requiresAuth 가 없고 비로그인도 라우터 가드를 통과한다', async () => {
    const joinRoute = routes.find((r) => r.name === 'room-join');
    expect(joinRoute).toBeDefined();
    expect(joinRoute.meta?.requiresAuth).toBeFalsy();
    expect(joinRoute.meta?.title).toBe('여행방 들어가기');
    expect(joinRoute.meta?.nav).toBe('rooms');

    setActivePinia(createPinia());
    authApi.session.mockResolvedValue(null);
    const allowed = await authGuard({ meta: joinRoute.meta, fullPath: '/rooms/join/tok-123' });
    expect(allowed).toBe(true);
  });

  it('초대 토큰이 A에서 B로 바뀌면 B 방 정보를 표시하고 B 토큰으로 입장한다', async () => {
    roomsApi.preview.mockImplementation((t) => {
      if (t === 'tok-a') {
        return Promise.resolve({
          title: '제주 여행', ownerName: '민지', memberCount: 3, full: false, alreadyMember: false, roomId: null,
        });
      }
      if (t === 'tok-b') {
        return Promise.resolve({
          title: '강릉 여행', ownerName: '지훈', memberCount: 5, full: false, alreadyMember: false, roomId: null,
        });
      }
      return Promise.reject({ status: 403, message: 'forbidden' });
    });
    roomsApi.join.mockResolvedValue({ roomId: 'room-b' });

    const { w, router } = await mountJoin({
      token: 'tok-a',
      user: { userId: 'ssafy', role: 'USER' },
    });
    expect(w.get('b').text()).toBe('민지님의 ‘제주 여행’ 방에 들어갈까요?');

    await router.push('/rooms/join/tok-b');
    await flushPromises();

    expect(roomsApi.preview).toHaveBeenCalledWith('tok-b');
    expect(w.get('b').text()).toBe('지훈님의 ‘강릉 여행’ 방에 들어갈까요?');
    expect(w.text()).toContain('지금 5명이 함께하고 있어요.');
    expect(w.text()).not.toContain('제주 여행');

    await w.get('button').trigger('click');
    await flushPromises();
    expect(roomsApi.join).toHaveBeenCalledWith('tok-b');
    expect(router.currentRoute.value.fullPath).toBe('/rooms/room-b');
    w.unmount();
  });

  it('로그인 상태에서 입장 요청이 401이면 비로그인으로 갱신하고 초대 주소 redirect 로 로그인 화면으로 이동한다', async () => {
    roomsApi.preview.mockResolvedValue({
      title: '제주 여행', ownerName: '민지', memberCount: 3, full: false, alreadyMember: false, roomId: null,
    });
    roomsApi.join.mockRejectedValue({ status: 401, message: '로그인이 필요해요.' });

    const { w, router, auth } = await mountJoin({
      token: 'tok-expired',
      user: { userId: 'ssafy', role: 'USER' },
    });
    const clearSpy = vi.spyOn(auth, 'clearLocalSession');

    await w.get('button').trigger('click');
    await flushPromises();

    expect(clearSpy).toHaveBeenCalledTimes(1);
    expect(auth.user).toBeNull();
    expect(auth.isLoggedIn).toBe(false);
    expect(router.currentRoute.value.name).toBe('login');
    expect(router.currentRoute.value.query.redirect).toBe('/rooms/join/tok-expired');
    expect(router.currentRoute.value.fullPath).toBe('/members/login?redirect=/rooms/join/tok-expired');
    expect(w.text()).not.toContain('이 링크로는 들어갈 수 없어요');
    w.unmount();
  });
});
