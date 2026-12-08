import { beforeEach, describe, expect, it, vi } from 'vitest';
import { keepTasteAnswers, savePendingTaste } from './tastePending';

describe('로그인 후 취향 저장', () => {
  beforeEach(() => sessionStorage.clear());

  it('보관한 답을 한 번 저장하고 성공하면 지운다', async () => {
    const profile = { typeName: '여행자' };
    const save = vi.fn().mockResolvedValue(profile);
    keepTasteAnswers('AAAAAAAAAAAA');
    expect(await savePendingTaste(save)).toBe(profile);
    expect(await savePendingTaste(save)).toBeNull();
    expect(save).toHaveBeenCalledExactlyOnceWith('AAAAAAAAAAAA');
  });

  it('저장에 실패한 답은 다시 시도할 수 있다', async () => {
    const save = vi.fn().mockRejectedValueOnce(new Error('저장 실패')).mockResolvedValueOnce({});
    keepTasteAnswers('ABABABABABAB');
    await expect(savePendingTaste(save)).rejects.toThrow('저장 실패');
    await savePendingTaste(save);
    expect(save.mock.calls).toEqual([['ABABABABABAB'], ['ABABABABABAB']]);
  });
});
