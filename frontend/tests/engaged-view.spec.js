import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick, ref } from 'vue';
import { mount } from '@vue/test-utils';

vi.mock('@/api/views', () => ({ viewsApi: { engaged: vi.fn(() => Promise.resolve()) } }));
import { viewsApi } from '@/api/views';
import { ENGAGED_MS, useEngagedView } from '@/composables/useEngagedView';

function setVisibility(state) {
  Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => state });
}

function mountWith(id, ready) {
  return mount(defineComponent({
    setup() { useEngagedView('boards', id, ready); return () => h('div'); },
  }));
}

describe('useEngagedView (참여 조회수)', () => {
  beforeEach(() => { vi.useFakeTimers(); setVisibility('visible'); viewsApi.engaged.mockClear(); });
  afterEach(() => { vi.useRealTimers(); });

  it('화면이 보이는 채 10초가 지나면 한 번만 알린다', () => {
    mountWith(ref(1), ref(true));
    vi.advanceTimersByTime(ENGAGED_MS - 1000);
    expect(viewsApi.engaged).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1000);
    expect(viewsApi.engaged).toHaveBeenCalledWith('boards', 1);
    vi.advanceTimersByTime(ENGAGED_MS * 3);
    expect(viewsApi.engaged).toHaveBeenCalledTimes(1);
  });

  it('탭이 숨겨진 동안은 시간을 세지 않는다', () => {
    mountWith(ref(1), ref(true));
    vi.advanceTimersByTime(5000);
    setVisibility('hidden');
    vi.advanceTimersByTime(60_000);
    expect(viewsApi.engaged).not.toHaveBeenCalled();
    setVisibility('visible');
    vi.advanceTimersByTime(5000);
    expect(viewsApi.engaged).toHaveBeenCalledTimes(1);
  });

  it('내용을 받기 전(ready=false)에는 시작하지 않고, 다른 글로 바뀌면 처음부터 센다', async () => {
    const id = ref(1);
    const ready = ref(false);
    mountWith(id, ready);
    vi.advanceTimersByTime(ENGAGED_MS);
    expect(viewsApi.engaged).not.toHaveBeenCalled();

    ready.value = true;
    await nextTick();
    vi.advanceTimersByTime(6000);
    id.value = 2;
    await nextTick();
    vi.advanceTimersByTime(6000);
    expect(viewsApi.engaged).not.toHaveBeenCalled();
    vi.advanceTimersByTime(4000);
    expect(viewsApi.engaged).toHaveBeenCalledWith('boards', 2);
  });

  it('화면을 떠나면 멈춘다', () => {
    const w = mountWith(ref(1), ref(true));
    vi.advanceTimersByTime(5000);
    w.unmount();
    vi.advanceTimersByTime(ENGAGED_MS);
    expect(viewsApi.engaged).not.toHaveBeenCalled();
  });
});
