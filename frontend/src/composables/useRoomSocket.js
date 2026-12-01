import { onBeforeUnmount, ref } from 'vue';
import { Client } from '@stomp/stompjs';

const defaultFactory = (config) => new Client(config);

/**
 * 방 실시간 연결 (테스트에서는 factory 로 가짜 클라이언트를 넣는다).
 * - 연결될 때마다(처음·재접속) 구독하고 onReconnect 를 부른다 → 호출한 쪽이 방 전체 상태를 다시 받는다
 * - 구독이 거절되면(ERROR 프레임) 재접속을 멈추고 status = 'denied', onDenied 호출
 * - 연결 없이 2번 연달아 끊기면(서버가 로그인 만료로 거절하는 경우 등) onConnectFailed 를 부른다 (그 뒤에도 계속 안 붙으면 2번 실패할 때마다 다시, 연결되면 처음부터 센다)
 * status : 'connecting' | 'online' | 'offline' | 'denied'
 */
export function createRoomSocket(roomId, { onEvent, onReconnect, onDenied, onConnectFailed } = {}, factory = defaultFactory) {
  const status = ref('connecting');
  let stopped = false;
  let client = null;
  let failures = 0;

  const stop = () => {
    stopped = true;
    client?.deactivate();
  };

  const proto = location.protocol === 'https:' ? 'wss:' : 'ws:';
  client = factory({
    brokerURL: `${proto}//${location.host}/ws`,
    reconnectDelay: 3000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    onConnect: () => {
      if (stopped) return;
      status.value = 'online';
      failures = 0;
      client.subscribe(`/topic/rooms/${roomId}`, (frame) => {
        try {
          onEvent?.(JSON.parse(frame.body));
        } catch {
          /* 알아볼 수 없는 알림은 건너뛴다 */
        }
      });
      onReconnect?.();
    },
    onWebSocketClose: () => {
      if (stopped) return;
      status.value = 'offline';
      failures += 1;
      if (failures >= 2) {
        failures = 0; // 계속 안 붙으면 2번 실패할 때마다 다시 알린다
        onConnectFailed?.();
      }
    },
    onStompError: () => {
      if (stopped) return;
      status.value = 'denied';
      stop(); // 더 이상 다시 붙지 않는다
      onDenied?.();
    },
  });
  client.activate();

  return {
    status,
    stop,
    /** 보고 있는 계획안(없으면 null)을 서버에 알린다. 연결 중일 때만 보낸다 */
    setViewing(proposalId) {
      if (status.value !== 'online') return;
      client.publish({ destination: `/app/rooms/${roomId}/presence`, body: JSON.stringify({ viewingProposalId: proposalId ?? null }) });
    },
  };
}

/** 컴포넌트용 : 화면이 사라지면 연결을 닫는다 */
export function useRoomSocket(roomId, handlers, factory) {
  const socket = createRoomSocket(roomId, handlers, factory);
  onBeforeUnmount(socket.stop);
  return socket;
}
