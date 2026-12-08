import { describe, expect, it, vi } from 'vitest';
import { isPlanCopyPath, planCopyPath, resumePlanCopy } from './planCopy';

describe('로그인 후 계획 복사', () => {
  it('계획 상세 복사 주소에만 로그인 안내를 표시한다', () => {
    expect(isPlanCopyPath(planCopyPath(47))).toBe(true);
    expect(isPlanCopyPath('/plans/47/edit?copy=1')).toBe(false);
    expect(isPlanCopyPath('/plans/new?copy=1')).toBe(false);
  });

  it('다른 주소 정보는 보존하고 copy 표시를 지운 다음 한 번 이어간다', async () => {
    const route = { path: '/plans/47', query: { copy: '1', day: '2' }, hash: '#sheet' };
    const replace = vi.fn(async (location) => { Object.assign(route, location); });
    const copy = vi.fn(() => expect(route.query.copy).toBeUndefined());
    await resumePlanCopy(route, replace, copy);
    await resumePlanCopy(route, replace, copy);
    expect(replace).toHaveBeenCalledExactlyOnceWith({ path: '/plans/47', query: { day: '2' }, hash: '#sheet' });
    expect(copy).toHaveBeenCalledTimes(1);
  });

  it('주소 정리가 취소되면 복사 확인을 열지 않는다', async () => {
    const copy = vi.fn();
    await resumePlanCopy({ query: { copy: '1' } }, vi.fn().mockResolvedValue(new Error('이동 취소')), copy);
    expect(copy).not.toHaveBeenCalled();
  });
});
