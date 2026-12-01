import { describe, expect, it, vi } from 'vitest';
import { createRoomSocket } from '@/composables/useRoomSocket';

/** 가짜 STOMP 클라이언트 : 필요한 콜백만 붙잡아 둔다 */
function fakeFactory() {
  const state = { subs: [], published: [], active: false, config: null };
  const factory = (config) => {
    state.config = config;
    return {
      activate() { state.active = true; },
      deactivate() { state.active = false; },
      subscribe(dest, cb) { state.subs.push({ dest, cb }); },
      publish(msg) { state.published.push(msg); },
    };
  };
  return { factory, state };
}

describe('useRoomSocket', () => {
  it('연결될 때마다 구독하고 onReconnect 를 부른다', () => {
    const { factory, state } = fakeFactory();
    const onReconnect = vi.fn();
    const onEvent = vi.fn();
    const s = createRoomSocket('r1', { onEvent, onReconnect }, factory);
    expect(s.status.value).toBe('connecting');
    expect(state.config.reconnectDelay).toBe(3000);
    state.config.onConnect();
    expect(s.status.value).toBe('online');
    expect(state.subs[0].dest).toBe('/topic/rooms/r1');
    state.subs[0].cb({ body: JSON.stringify({ type: 'CHAT', payload: {} }) });
    expect(onEvent).toHaveBeenCalledWith({ type: 'CHAT', payload: {} });
    state.config.onWebSocketClose();
    expect(s.status.value).toBe('offline');
    state.config.onConnect();
    expect(onReconnect).toHaveBeenCalledTimes(2);
    expect(state.subs).toHaveLength(2);
  });

  it('ERROR 프레임이면 재접속을 멈추고 denied', () => {
    const { factory, state } = fakeFactory();
    const onDenied = vi.fn();
    const s = createRoomSocket('r1', { onEvent: vi.fn(), onDenied }, factory);
    state.config.onConnect();
    state.config.onStompError({ headers: { message: 'x' } });
    expect(s.status.value).toBe('denied');
    expect(onDenied).toHaveBeenCalled();
    expect(state.active).toBe(false);
    // 이후 연결 끊김 알림이 와도 상태가 바뀌지 않고, 다시 붙지도 않는다
    state.config.onWebSocketClose();
    expect(s.status.value).toBe('denied');
    expect(state.active).toBe(false);
  });

  it('setViewing 은 접속 중일 때만 보낸다 / stop 은 연결을 닫는다', () => {
    const { factory, state } = fakeFactory();
    const s = createRoomSocket('r1', { onEvent: vi.fn() }, factory);
    s.setViewing(4);
    expect(state.published).toHaveLength(0);
    state.config.onConnect();
    s.setViewing(4);
    expect(state.published[0]).toEqual({ destination: '/app/rooms/r1/presence', body: JSON.stringify({ viewingProposalId: 4 }) });
    s.stop();
    expect(state.active).toBe(false);
  });

  it('연결 없이 2번 끊길 때마다 onConnectFailed 를 부른다', () => {
    const { factory, state } = fakeFactory();
    const onConnectFailed = vi.fn();
    createRoomSocket('r1', { onEvent: vi.fn(), onConnectFailed }, factory);
    state.config.onWebSocketClose();
    expect(onConnectFailed).not.toHaveBeenCalled();
    state.config.onWebSocketClose();
    expect(onConnectFailed).toHaveBeenCalledTimes(1);
    state.config.onWebSocketClose();
    expect(onConnectFailed).toHaveBeenCalledTimes(1);
    state.config.onWebSocketClose();
    state.config.onWebSocketClose();
    expect(onConnectFailed).toHaveBeenCalledTimes(2);
  });

  it('중간에 연결되면 실패 횟수가 0 으로 돌아간다', () => {
    const { factory, state } = fakeFactory();
    const onConnectFailed = vi.fn();
    createRoomSocket('r1', { onEvent: vi.fn(), onConnectFailed }, factory);
    state.config.onWebSocketClose();
    state.config.onConnect();
    state.config.onWebSocketClose();
    expect(onConnectFailed).not.toHaveBeenCalled();
    state.config.onWebSocketClose();
    expect(onConnectFailed).toHaveBeenCalledTimes(1);
    // 다시 연결되면 새 실패 묶음으로 다시 알린다
    state.config.onConnect();
    state.config.onWebSocketClose();
    state.config.onWebSocketClose();
    expect(onConnectFailed).toHaveBeenCalledTimes(2);
  });

  it('멈춘 뒤에는 onConnectFailed 를 부르지 않는다', () => {
    const { factory, state } = fakeFactory();
    const onConnectFailed = vi.fn();
    const s = createRoomSocket('r1', { onEvent: vi.fn(), onConnectFailed }, factory);
    s.stop();
    state.config.onWebSocketClose();
    state.config.onWebSocketClose();
    expect(onConnectFailed).not.toHaveBeenCalled();
  });
});
