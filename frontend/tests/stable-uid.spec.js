import { describe, expect, it } from 'vitest';
import { buildPlanBody, daysFromDetail, newBlock, newUid, nextBlockUid } from '@/utils/plan';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

describe('안정 ID (14_plan_uid.sql)', () => {
  it('새 uid 는 UUID v4, 매번 다르다', () => {
    const a = newUid(); const b = newUid();
    expect(a).toMatch(UUID);
    expect(a).not.toBe(b);
    expect(nextBlockUid()).toMatch(UUID);
    expect(newBlock({ areaCode: 1 }).uid).toMatch(UUID);
  });

  it('crypto.randomUUID 가 없어도 v4 형식', () => {
    const orig = globalThis.crypto.randomUUID;
    Object.defineProperty(globalThis.crypto, 'randomUUID', { value: undefined, configurable: true });
    try {
      expect(newUid()).toMatch(UUID);
    } finally {
      Object.defineProperty(globalThis.crypto, 'randomUUID', { value: orig, configurable: true });
    }
  });

  it('서버가 준 블록 uid 는 그대로 쓰고, 저장 본문에 다시 실어 보낸다 (저장해도 유지)', () => {
    const regions = [{ uid: 'r-1', dayNo: 1, sidoCode: 6, gugunCode: null, name: '부산', mode: null }];
    const items = [{ uid: 'i-1', regionIdx: 0, dayNo: 1, attractionNo: 9 }];
    const days = daysFromDetail(regions, items, 1);
    expect(days[0][0].uid).toBe('r-1');

    const body = buildPlanBody({ title: 't', startDate: '2026-12-20', endDate: '2026-12-20', days });
    expect(body.regions[0].uid).toBe('r-1');
    expect(body.items[0].uid).toBe('i-1');
  });

  it('예전 계획(블록 uid 없음)은 새 uid 를 만든다', () => {
    const days = daysFromDetail([{ dayNo: 1, sidoCode: 1, name: '서울' }], [], 1);
    expect(days[0][0].uid).toMatch(UUID);
  });
});
