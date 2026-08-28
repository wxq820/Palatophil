package com.palatophil.module.coop.ws;

import com.palatophil.module.coop.service.SessionService;
import com.palatophil.module.coop.service.DraftService;
import com.palatophil.security.JwtTokenProvider;
import com.palatophil.security.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * WebSocket 处理：
 * - 路径 /ws/session
 * - JWT 握手鉴权（query token=xxx）
 * - 房间广播（sessionId 维度）
 * - 在线人数统计（ConcurrentHashMap sessionId -> AtomicInteger）
 */
@Slf4j
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class CoopWebSocketConfig implements WebSocketConfigurer {

    private final CoopWSHandler wsHandler;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(wsHandler, "/ws/session")
                .setAllowedOrigins("*");
    }
}
