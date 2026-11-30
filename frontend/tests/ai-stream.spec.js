import { describe, expect, it } from 'vitest';
import { createSseParser } from '@/api/ai';

function collect() {
  const got = [];
  const parser = createSseParser((name, data) => got.push([name, data]));
  return { got, parser };
}

describe('SSE 파서', () => {
  it('한 번에 온 이벤트 여러 개를 순서대로 돌려 준다', () => {
    const { got, parser } = collect();
    parser.push('event:step\ndata:{"text":"a"}\n\nevent:answer\ndata:{"text":"b"}\n\n');
    expect(got).toEqual([['step', { text: 'a' }], ['answer', { text: 'b' }]]);
  });

  it('조각난 청크도 이벤트 1개로 합친다', () => {
    const { got, parser } = collect();
    parser.push('event:st');
    parser.push('ep\ndata:{"text":"동선을');
    expect(got).toHaveLength(0);
    parser.push(' 짜요"}\n\n');
    expect(got).toEqual([['step', { text: '동선을 짜요' }]]);
  });

  it('빈 줄이 조각 사이에서 끊겨도 합친다', () => {
    const { got, parser } = collect();
    parser.push('event:step\ndata:{"text":"x"}\n');
    parser.push('\nevent:done\ndata:{}\n\n');
    expect(got.map((g) => g[0])).toEqual(['step', 'done']);
  });

  it('done 이후 이벤트는 무시한다', () => {
    const { got, parser } = collect();
    parser.push('event:done\ndata:{}\n\nevent:answer\ndata:{"text":"늦음"}\n\n');
    parser.push('event:step\ndata:{"text":"또"}\n\n');
    parser.end();
    expect(got).toEqual([['done', {}]]);
  });
});
