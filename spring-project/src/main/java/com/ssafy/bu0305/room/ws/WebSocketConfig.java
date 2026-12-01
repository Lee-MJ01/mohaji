package com.ssafy.bu0305.room.ws;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

import com.ssafy.bu0305.room.TripRoomMapper;

/** 여행방 실시간 연결: /ws 로 붙고, 방 소식은 /topic/rooms/{id}, 보내는 곳은 /app/** */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final long HEARTBEAT_MS = 10_000;

    private final RoomSocketRegistry registry;
    private final TripRoomMapper mapper;
    private final TaskScheduler brokerScheduler;

    // 스케줄러 빈은 이 설정 클래스를 상속한 지원 클래스가 만들므로, 순환을 피하려고 늦게 가져온다
    public WebSocketConfig(RoomSocketRegistry registry, TripRoomMapper mapper,
            @Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler brokerScheduler) {
        this.registry = registry;
        this.mapper = mapper;
        this.brokerScheduler = brokerScheduler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry endpoints) {
        // 개발 서버(5173)와 로컬 실행(8080)만 다른 출처로 허용한다. 운영은 같은 주소라 해당 없음
        endpoints.addEndpoint("/ws")
                .setAllowedOriginPatterns("http://localhost:5173", "http://localhost:8080")
                .addInterceptors(new LoginHandshakeInterceptor());
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry broker) {
        // 하트비트 10초 (스케줄러는 스프링이 만든 messageBrokerTaskScheduler)
        broker.enableSimpleBroker("/topic").setHeartbeatValue(new long[] { HEARTBEAT_MS, HEARTBEAT_MS })
                .setTaskScheduler(brokerScheduler);
        broker.setApplicationDestinationPrefixes("/app");
        // 한 사람에게는 발행한 순서대로 전달한다 (대화 순서 보장)
        broker.setPreservePublishOrder(true);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new RoomChannelInterceptor(mapper, registry));
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.setMessageSizeLimit(64 * 1024);
        // 연결이 붙고 끊길 때 레지스트리에 등록·해제
        registration.addDecoratorFactory(handler -> new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                registry.register(session);
                super.afterConnectionEstablished(session);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus closeStatus) throws Exception {
                registry.unregister(session.getId());
                super.afterConnectionClosed(session, closeStatus);
            }
        });
    }
}
