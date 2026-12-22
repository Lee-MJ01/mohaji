// U4 검토 지적 회귀 테스트
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { nextTick } from 'vue';
import { createMemoryHistory, createRouter } from 'vue-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import MascotStroll from '@/components/common/MascotStroll.vue';
import MascotDog from '@/components/common/MascotDog.vue';
import RoomStageBar from '@/components/room/RoomStageBar.vue';
import TasteView from '@/views/member/TasteView.vue';
import AiChatView from '@/views/ai/AiChatView.vue';
import { aiApi, streamChat } from '@/api/ai';
import { tasteApi } from '@/api/taste';
import { useAuthStore } from '@/stores/auth';
import { useRoomStore } from '@/stores/room';
import { applyMascotRest, useCheer, useMascotMotion } from '@/composables/useMascotMotion';

vi.mock('@/api/http', () => ({ default: { get: vi.fn(() => Promise.resolve({ data: { proposals: [{ proposalId: 1 }] } })) } }));
vi.mock('@/api/ai', () => ({
  aiApi: { listConversations: vi.fn(), getConversation: vi.fn(), roomBriefing: vi.fn() },
  streamChat: vi.fn(),
}));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn().mockResolvedValue([]), guguns: vi.fn().mockResolvedValue([]) } }));
vi.mock('@/api/taste', () => ({ tasteApi: { questions: vi.fn(), mine: vi.fn() } }));

const wrappers = [];
const keep = (w) => { wrappers.push(w); return w; };
const tick = async (ms) => { await vi.advanceTimersByTimeAsync(ms); };
const poses = (w) => w.findAllComponents(MascotDog).map((d) => d.props('pose'));

beforeEach(() => {
  vi.useFakeTimers();
  vi.spyOn(console, 'warn').mockImplementation(() => {}); // 옛 MascotDog 의 pose validator 경고
  localStorage.clear();
  sessionStorage.clear();
  applyMascotRest();
});
afterEach(() => {
  wrappers.splice(0).forEach((w) => w.unmount());
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  Reflect.deleteProperty(document, 'hidden');
});

describe('산책 뭉치', () => {
  let width;
  let resize;
  let intersect;
  let bubbleWidth;
  beforeEach(() => {
    width = 300;
    bubbleWidth = 100;
    vi.stubGlobal('ResizeObserver', class { constructor(cb) { resize = cb; } observe() {} disconnect() {} });
    vi.stubGlobal('IntersectionObserver', class { constructor(cb) { intersect = cb; } observe() {} disconnect() {} });
    vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockImplementation(() => width);
    vi.spyOn(HTMLElement.prototype, 'offsetWidth', 'get').mockImplementation(() => bubbleWidth);
  });
  const open = async () => {
    const w = keep(mount(MascotStroll, { props: { page: 'plans', lines: ['멍'] } }));
    await nextTick();
    return w;
  };
  const pose = (w) => w.getComponent(MascotDog).props('pose');
  const setHidden = (value) => {
    Object.defineProperty(document, 'hidden', { configurable: true, get: () => value });
    document.dispatchEvent(new Event('visibilitychange'));
  };

  it('걷는 중 OS 동작 줄이기가 켜지면 그 자리에서 멈춘다', async () => {
    let onChange;
    vi.stubGlobal('matchMedia', () => ({ matches: false, addEventListener: (_, fn) => { onChange = fn; } }));
    vi.resetModules();
    const Stroll = (await import('@/components/common/MascotStroll.vue')).default;
    const w = keep(mount(Stroll, { props: { page: 'plans' } }));
    await tick(1500);
    const dog = () => w.get('.mascot-dog').classes();
    expect(dog()).toContain('pose-walk');
    onChange({ matches: true });
    await nextTick();
    expect(dog()).toContain('pose-sleep');
    const at = w.get('.walker').attributes('style');
    await tick(5000);
    expect(w.get('.walker').attributes('style')).toBe(at);
  });

  it('쉬는 중 말풍선이 떠 있을 때 다시 놀기를 누르면 말풍선부터 닫고 걷는다', async () => {
    const { setRest } = useMascotMotion();
    setRest(true);
    const w = await open();
    await w.get('button').trigger('click');
    setRest(false);
    await nextTick();
    expect(w.find('.bubble').exists()).toBe(false);
    await tick(500);
    expect(pose(w)).toBe('walk');
  });

  it('쉬는 중에 눌러도 자는 채로 말풍선만 띄운다', async () => {
    useMascotMotion().setRest(true);
    const w = await open();
    await w.get('button').trigger('click');
    expect(pose(w)).toBe('sleep');
    expect(w.find('.bubble').exists()).toBe(true);
    await tick(1600);
    expect(w.find('.bubble').exists()).toBe(false);
    expect(vi.getTimerCount()).toBe(0);
  });

  it.each([
    ['탭 숨김', () => setHidden(true), () => setHidden(false)],
    ['화면 밖', () => intersect([{ isIntersecting: false }]), () => intersect([{ isIntersecting: true }])],
    ['140px 미만', () => { width = 100; resize(); }, () => { width = 300; resize(); }],
  ])('점프 중 %s 이면 점프·말풍선을 정리하고 돌아오면 산책만 한다', async (_, hide, show) => {
    const w = await open();
    await w.get('button').trigger('click');
    expect(pose(w)).toBe('jump');
    hide();
    await nextTick();
    expect(vi.getTimerCount()).toBe(0);
    show();
    await nextTick();
    expect(w.find('.bubble').exists()).toBe(false);
    await tick(400);
    expect(pose(w)).toBe('walk');
  });

  it('말풍선은 산책 칸 안에 놓고, 떠 있는 동안 걷지 않는다', async () => {
    const w = await open();
    await tick(400 + 30000 / 4); // 오른쪽으로 걷는 중
    bubbleWidth = 250;
    await w.get('button').trigger('click');
    await nextTick();
    const dogX = () => Number(/translateX\((.+)px\)/.exec(w.get('.walker').element.style.transform)[1]);
    const bubble = w.get('.bubble').element;
    const left = dogX() + parseFloat(bubble.style.left);
    expect(left).toBeGreaterThanOrEqual(0);
    expect(left + bubbleWidth).toBeLessThanOrEqual(width + 0.01);
    expect(bubble.style.maxWidth).toBe('300px');
    const before = dogX();
    await tick(1500);
    expect(dogX()).toBe(before);
  });
});

describe('여행방 단계 막대의 뭉치', () => {
  const open = async (room = {}, wishes = [{ wishId: 1 }]) => {
    const pinia = createPinia();
    const store = useRoomStore(pinia);
    store.snapshot = {
      room: { roomId: 'r1', ownerId: 'u1', status: 'PLANNING', tripStart: '2026-12-20', tripEnd: '2026-12-22', ...room },
      me: { userId: 'u1', role: 'OWNER' }, members: [], wishes, tasks: [], messages: [], availability: {},
    };
    const w = keep(mount(RoomStageBar, { props: { roomId: 'r1' }, global: { plugins: [pinia] } }));
    await flushPromises();
    await tick(3000);
    return { w, store };
  };
  const confirm = async (store) => { store.snapshot.room.status = 'CONFIRMED'; await nextTick(); };

  it('같은 단계에서 확정돼도 한 번 뛰고 앉는다', async () => {
    const { w, store } = await open();
    expect(poses(w)).toEqual(['walk']);
    await confirm(store);
    expect(poses(w)).toEqual(['jump']);
    await tick(2000);
    expect(poses(w)).toEqual(['sit']);
  });

  it('이동하며 확정되면 도착한 뒤에 뛴다', async () => {
    const { w, store } = await open({}, []);
    await confirm(store);
    expect(poses(w)).toEqual(['walk']);
    await tick(800);
    expect(poses(w)).toEqual(['jump']);
  });

  it('이미 확정된 방을 열면 바로 앉아 있다', async () => {
    const { w } = await open({ status: 'CONFIRMED' });
    expect(poses(w)).toEqual(['sit']);
  });

  it('쉬는 중 단계가 바뀌면 전환·타이머·점프 없이 그 자리에 있다', async () => {
    useMascotMotion().setRest(true);
    const { w, store } = await open({}, []);
    await confirm(store);
    await flushPromises();
    expect(w.get('.dog-slot').classes()).toContain('still');
    expect(w.get('.dog-slot').element.style.transform).toContain('3');
    expect(poses(w)).toEqual(['sit']);
    expect(vi.getTimerCount()).toBe(0);
  });
});

describe('취향 테스트 진행 뭉치', () => {
  it('쉬는 중에는 전환을 끈다', async () => {
    useMascotMotion().setRest(true);
    tasteApi.questions.mockResolvedValue({ questions: [{ a: '산', b: '바다' }], axes: [], minPicked: 1 });
    const w = keep(mount(TasteView, {
      global: {
        plugins: [createPinia(), createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: TasteView }] })],
        stubs: { RouterLink: RouterLinkStub },
      },
    }));
    await flushPromises();
    await w.get('.intro button').trigger('click');
    expect(w.get('.trail-dog').classes()).toContain('still');
  });
});

describe('AI 화면의 뭉치', () => {
  const open = async (query = {}) => {
    aiApi.listConversations.mockResolvedValue([{ conversationId: 'old', title: '지난 대화' }]);
    aiApi.getConversation.mockResolvedValue({ messages: [{ role: 'assistant', content: '예전 답', draftId: 7 }], drafts: [{ draftId: 7 }] });
    const pinia = createPinia();
    useAuthStore(pinia).user = { userId: 'member' };
    const router = createRouter({ history: createMemoryHistory(), routes: [{ name: 'ai', path: '/ai', component: AiChatView }] });
    await router.push({ name: 'ai', query });
    const w = keep(mount(AiChatView, { global: { plugins: [pinia, router], stubs: { DraftCard: true, TripRequestForm: true } } }));
    await flushPromises();
    return w;
  };
  const ask = async (w) => {
    await w.get('textarea').setValue('부산 가요');
    await w.get('form').trigger('submit');
    await flushPromises();
  };

  it('양식 탭의 빈 대화에도 wave 뭉치가 있다', async () => {
    const w = await open({ mode: 'form' });
    expect(w.get('.ai-empty-form').findComponent(MascotDog).props()).toMatchObject({ pose: 'wave', size: 96 });
  });

  it('스트림이 끝난 뒤에 뛰고, 대화를 바꾸면 점프가 없다', async () => {
    let finish;
    streamChat.mockImplementation((req, on) => new Promise((resolve) => {
      on('step', '일정을 짜는 중');
      on('draft', { draftId: 1 });
      finish = () => { on('done', {}); resolve(); };
    }));
    const w = await open();
    await ask(w);
    expect(poses(w)).not.toContain('jump');
    finish();
    await flushPromises();
    expect(poses(w)).toContain('jump');

    await w.get('.ai-conv-title').trigger('click');
    await flushPromises();
    expect(w.text()).toContain('예전 답');
    expect(poses(w)).not.toContain('jump');
  });
});

describe('useCheer', () => {
  it('언마운트 뒤에 cheer 를 불러도 타이머가 생기지 않는다', () => {
    let api;
    const w = mount({ setup() { api = useCheer(); return () => null; } });
    w.unmount();
    api.cheer();
    expect(vi.getTimerCount()).toBe(0);
    expect(api.cheering.value).toBe(false);
  });
});
