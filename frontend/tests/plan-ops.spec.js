import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';
import { OpError, applyOp, fromWire, normalizeDoc, toWire } from '@/utils/planOps';

/** 서버 테스트와 같이 읽는 공통 케이스 (docs/ROOM_PLAN_OPS.md 8절) */
// jsdom 환경이라 import.meta.url 이 file: 이 아니다 → 테스트는 frontend 폴더에서 돈다는 전제로 상대 경로
const FILE = resolve(process.cwd(), '../spring-project/src/test/resources/room-ops/cases.json');
const { attractions, cases } = JSON.parse(readFileSync(FILE, 'utf-8'));

/** 장소에 지역 정보(관광지 조회 값) 붙이기 · 비교 전에 표시용 값 떼기 */
const withRegion = (it) => ({ ...it, ...attractions[String(it.attractionNo)] });
const hydrate = (wire) => {
  const doc = fromWire(wire);
  return { ...doc, days: doc.days.map((bs) => bs.map((b) => ({ ...b, items: b.items.map(withRegion) }))) };
};
const strip = (doc) => {
  const w = toWire(doc);
  return {
    ...w,
    days: w.days.map((bs) => bs.map(({ uid, sidoCode, gugunCode, mode, items }) => ({
      uid, sidoCode, gugunCode, mode,
      items: items.map(({ areaCode: _a, siGunGuCode: _g, ...it }) => it),
    }))),
  };
};
const hydrateOp = (op) => (op.item ? { ...op, item: withRegion(op.item) } : op);

describe('applyOp — 공통 케이스', () => {
  cases.forEach((c) => {
    it(c.name, () => {
      let doc = hydrate(c.before);
      const failAt = c.error ? c.errorAt ?? c.ops.length - 1 : -1;
      c.ops.forEach((op, k) => {
        if (k === failAt) {
          let err;
          try { applyOp(doc, hydrateOp(op)); } catch (e) { err = e; }
          expect(err).toBeInstanceOf(OpError);
          expect(err.code).toBe(c.error);
          return;
        }
        doc = applyOp(doc, hydrateOp(op));
      });
      if (c.after) expect(strip(doc)).toEqual(c.after);
    });
  });
});

describe('applyOp — 화면 쪽 성질', () => {
  const base = () => hydrate(cases[0].before);

  it('원본을 바꾸지 않는다', () => {
    const doc = base();
    const snap = JSON.stringify(doc);
    applyOp(doc, { type: 'REMOVE_ITEM', uid: 'i1' });
    applyOp(doc, { type: 'UPDATE_ITEM', uid: 'i2', set: { memo: 'x' } });
    expect(JSON.stringify(doc)).toBe(snap);
  });

  it('바꾸지 않은 장소 객체는 그대로 공유한다 (표시 값 유지)', () => {
    const doc = base();
    doc.days[0][0].items[0].title = '해운대';
    const next = applyOp(doc, { type: 'UPDATE_ITEM', uid: 'i2', set: { pinned: true } });
    expect(next.days[0][0].items[0]).toBe(doc.days[0][0].items[0]);
    expect(next.days[0][0].items[1]).not.toBe(doc.days[0][0].items[1]);
    expect(next.days[0][0].items[1].pinned).toBe(true);
  });

  it('UPDATE_ITEM 은 허용 필드만, SET_PLAN 은 계획 값만', () => {
    const next = applyOp(base(), { type: 'UPDATE_ITEM', uid: 'i1', set: { attractionNo: 9, uid: 'z', cost: 5000 } });
    expect(next.days[0][0].items[0]).toMatchObject({ uid: 'i1', attractionNo: 1001, cost: 5000 });
    const p = applyOp(base(), { type: 'SET_PLAN', set: { isPublic: true, startDate: '2026-01-01', autoWalk: false } });
    expect(p.isPublic).toBeUndefined();
    expect(p.startDate).toBeUndefined();
    expect(p.autoWalk).toBe(false);
  });

  it('장소 개수·Day 수 상한, 같은 uid 거절', () => {
    expect(() => applyOp(base(), { type: 'ADD_ITEM', item: withRegion({ uid: 'i3', attractionNo: 1001 }), to: { blockUid: 'b1' } }, { maxItems: 2 }))
      .toThrow(expect.objectContaining({ code: 'INVALID_OP' }));
    expect(() => applyOp(base(), { type: 'ADD_DAY' }, { maxDays: 1 })).toThrow(expect.objectContaining({ code: 'INVALID_OP' }));
    expect(() => applyOp(base(), { type: 'ADD_ITEM', item: withRegion({ uid: 'i1', attractionNo: 1001 }), to: { blockUid: 'b1' } }))
      .toThrow(expect.objectContaining({ code: 'INVALID_OP' }));
    expect(() => applyOp(base(), { type: 'NOPE' })).toThrow(expect.objectContaining({ code: 'INVALID_OP' }));
  });

  it('normalizeDoc 은 남지 않은 블록의 교통편을 지운다', () => {
    const doc = { ...base(), transits: { b1: { mode: 'TRAIN' }, ghost: { mode: 'AIR' } } };
    expect(Object.keys(normalizeDoc(doc).transits)).toEqual(['b1']);
  });
});
