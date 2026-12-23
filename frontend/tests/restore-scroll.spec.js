import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { whenTallEnough } from '@/router/restoreScroll';

const saved = { left: 0, top: 3000 };
let height;

describe('뒤로 가기 위치 복원', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    height = 900;
    Object.defineProperty(document.documentElement, 'scrollHeight', { configurable: true, get: () => height });
  });
  afterEach(() => {
    vi.useRealTimers();
    delete document.documentElement.scrollHeight;
  });

  it('목록이 다시 그려져 충분히 길어진 뒤에 보던 위치를 돌려준다', async () => {
    const done = vi.fn();
    whenTallEnough(saved).then(done);
    await vi.advanceTimersByTimeAsync(500);
    expect(done).not.toHaveBeenCalled();
    height = 5000;
    await vi.advanceTimersByTimeAsync(60);
    expect(done).toHaveBeenCalledWith(saved);
  });

  it('기다리는 동안 사용자가 움직이면 끌고 가지 않는다', async () => {
    const wait = whenTallEnough(saved);
    window.dispatchEvent(new Event('wheel'));
    expect(await wait).toBe(false);
  });

  it('목록이 짧아졌으면 정해진 시간 뒤 갈 수 있는 곳까지 간다', async () => {
    const wait = whenTallEnough(saved, 1000);
    await vi.advanceTimersByTimeAsync(1000);
    expect(await wait).toEqual(saved);
  });
});
