import { afterEach, describe, expect, it, vi } from 'vitest';
import { createSseParser, streamChat } from '@/api/ai';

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

describe('스트림 시작 전 오류 안내', () => {
  afterEach(() => vi.unstubAllGlobals());

  const respond = (status, body) => vi.stubGlobal('fetch', vi.fn().mockResolvedValue(
    new Response(body, { status, headers: { 'Content-Type': 'application/json' } }),
  ));

  it('429 는 서버가 알려 준 이유를 그대로 보여 준다', async () => {
    const message = '로그인하지 않으면 AI에게 10번까지 물어볼 수 있어요. 로그인하면 이어서 쓸 수 있어요.';
    respond(429, JSON.stringify({ message }));
    await expect(streamChat({ message: '안녕' }, () => {})).rejects.toMatchObject({ status: 429, message });
  });

  it('429 에 안내가 없으면 기본 문구를 쓴다', async () => {
    respond(429, '');
    await expect(streamChat({ message: '안녕' }, () => {})).rejects.toThrow('너무 자주 보냈어요');
  });
});
