import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createMemoryHistory, createRouter } from 'vue-router';
import { installStaleChunkReload } from '@/router/staleChunk';

function setup(message, now = () => 100000) {
  const router = createRouter({
    history: createMemoryHistory('/admin'),
    routes: [
      { path: '/', component: { template: '<i />' } },
      { path: '/gone', component: () => Promise.reject(new TypeError(message)) },
    ],
  });
  const load = vi.fn();
  const notify = vi.fn();
  installStaleChunkReload(router, { load, notify, now });
  return { router, load, notify };
}

describe('배포 뒤 옛 탭', () => {
  beforeEach(() => sessionStorage.clear());

  it.each([
    'Failed to fetch dynamically imported module: https://x/assets/A.js',
    'error loading dynamically imported module: https://x/assets/A.js',
    'Importing a module script failed.',
  ])('화면 파일이 없으면 가려던 주소를 새로 연다 (%s)', async (message) => {
    const { router, load, notify } = setup(message);
    await router.push('/gone?a=1').catch(() => {});
    expect(load).toHaveBeenCalledExactlyOnceWith('/admin/gone?a=1');
    expect(notify).not.toHaveBeenCalled();
  });

  it('새로고침 직후 또 실패하면 반복하지 않고 안내한다', async () => {
    const { router, load, notify } = setup('Failed to fetch dynamically imported module: x');
    await router.push('/gone').catch(() => {});
    await router.push('/gone').catch(() => {});
    expect(load).toHaveBeenCalledTimes(1);
    expect(notify).toHaveBeenCalledTimes(1);
  });

  it('다른 오류에는 새로고침하지 않는다', async () => {
    const { router, load, notify } = setup('x is not a function');
    await router.push('/gone').catch(() => {});
    expect(load).not.toHaveBeenCalled();
    expect(notify).not.toHaveBeenCalled();
  });
});
