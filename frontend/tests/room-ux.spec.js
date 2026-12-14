import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createMemoryHistory, createRouter, RouterView } from 'vue-router';
import { expect, it, vi } from 'vitest';
import { roomsApi } from '@/api/rooms';
import { attractionsApi } from '@/api/attractions';
import { useRoomStore } from '@/stores/room';
import WishBoard from '@/components/room/WishBoard.vue';
import RoomListView from '@/views/room/RoomListView.vue';
import RoomView from '@/views/room/RoomView.vue';
import TasteView from '@/views/member/TasteView.vue';

vi.mock('@/api/rooms', () => ({ roomsApi: {
  mine: vi.fn().mockResolvedValue([]), create: vi.fn(), get: vi.fn(),
  taste: vi.fn().mockResolvedValue({ members: [], group: { count: 0, tags: [], axes: [], tips: [] } }),
} }));
vi.mock('@/api/attractions', () => ({ attractionsApi: { list: vi.fn() } }));
vi.mock('@/api/places', () => ({ placesApi: { status: vi.fn().mockResolvedValue({ available: false }) } }));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn().mockResolvedValue([]) } }));
vi.mock('@/api/taste', () => ({ tasteApi: { questions: vi.fn().mockResolvedValue({ questions: [] }) } }));
vi.mock('@/composables/useRoomSocket', async () => {
  const { ref } = await import('vue');
  return { useRoomSocket: () => ({ status: ref('online'), stop: vi.fn(), setViewing: vi.fn() }) };
});

const snapshot = () => ({ room: { roomId: 'r1', title: '부산' }, me: { userId: 'u1' }, members: [], wishes: [], messages: [] });
const blank = { template: '<div />' };
function routerWith(roomComponent = RoomView) {
  return createRouter({ history: createMemoryHistory(), routes: [
    { path: '/rooms', component: RoomListView },
    { path: '/rooms/:id', name: 'room', component: roomComponent },
    { path: '/taste', name: 'taste', component: TasteView },
  ] });
}

it('방 이름에서 Enter와 중복 submit이 와도 방은 한 번만 생성한다', async () => {
  const router = routerWith(blank);
  await router.push('/rooms');
  let finish;
  roomsApi.create.mockImplementation(() => new Promise((resolve) => { finish = resolve; }));
  const w = mount(RouterView, { attachTo: document.body, global: { plugins: [router] } });
  await w.get('.head-acts button').trigger('click');
  const title = w.get('#room-title');
  await title.setValue('부산 여행');
  await title.trigger('keydown', { key: 'Enter', isComposing: true });
  expect(roomsApi.create).not.toHaveBeenCalled();
  await title.trigger('keydown', { key: 'Enter' });
  expect(w.get('button[type=submit]').element.disabled).toBe(true);
  await w.get('form').trigger('submit');
  expect(roomsApi.create).toHaveBeenCalledExactlyOnceWith('부산 여행');
  finish(snapshot());
  await flushPromises();
  expect(router.currentRoute.value.fullPath).toBe('/rooms/r1');
  w.unmount();
});

it('취향 테스트에서 뒤로 가거나 복귀 링크를 누르면 여행방 취향 탭을 복원한다', async () => {
  const router = routerWith();
  const pinia = createPinia();
  const store = useRoomStore(pinia);
  vi.spyOn(store, 'load').mockImplementation(async () => { store.snapshot = snapshot(); });
  vi.spyOn(store, 'loadPermissionState').mockResolvedValue(undefined);
  await router.push('/rooms/r1');
  const w = mount(RouterView, { global: { plugins: [router, pinia], stubs: { RoomHeader: true, RoomOverview: true, RoomStageBar: true, RoomChat: true } } });
  await flushPromises();
  await w.findAll('[role=tab]').find((t) => t.text() === '취향').trigger('click');
  await flushPromises();
  expect(router.currentRoute.value.fullPath).toBe('/rooms/r1?tab=taste');
  const openTest = () => w.get('a[href="/taste?roomId=r1"]').trigger('click');
  await openTest();
  await flushPromises();
  const back = () => w.findAll('a').find((a) => a.text() === '여행방 취향으로 돌아가기');
  expect(back().attributes('href')).toBe('/rooms/r1?tab=taste');
  router.back();
  await flushPromises();
  expect(w.get('[aria-selected=true]').text()).toBe('취향');
  await openTest();
  await flushPromises();
  await back().trigger('click');
  await flushPromises();
  expect(w.get('[aria-selected=true]').text()).toBe('취향');
  w.unmount();
});

it('공동 찜에서 같은 콘텐츠 ID는 담았어요, 이름만 같은 후보는 주소를 보여 준다', async () => {
  const pinia = createPinia();
  useRoomStore(pinia).snapshot = {
    ...snapshot(), wishes: [{ wishId: 1, attractionNo: 1, contentId: 235, title: '해운대 해수욕장', addr1: '부산 해운대구', likeCount: 0 }],
  };
  attractionsApi.list.mockResolvedValue({ items: [
    { no: 2, contentId: 235, title: '해운대 해수욕장', addr1: '부산 해운대구' },
    { no: 3, contentId: 236, title: '해운대해수욕장', addr1: '부산 다른 주소' },
  ] });
  const w = mount(WishBoard, { global: { plugins: [pinia], stubs: { RouterLink: true } } });
  await w.get('#wish-keyword').setValue('해운대');
  await w.get('form').trigger('submit');
  await flushPromises();
  expect(w.findAll('button').find((b) => b.text() === '담았어요').element.disabled).toBe(true);
  expect(w.text()).toContain('같은 이름의 장소가 방에 있어요');
  expect(w.text()).toContain('부산 다른 주소');
  expect(w.text()).toContain('방에 담은 주소 · 부산 해운대구');
  w.unmount();
});
