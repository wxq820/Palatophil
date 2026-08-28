package com.palatophil.module.coop.ws;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.palatophil.common.ErrorCode;
import com.palatophil.module.coop.service.DraftService;
import com.palatophil.module.coop.service.SessionService;
import com.palatophil.security.JwtTokenProvider;
import com.palatophil.security.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriTemplate;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * WebSocket 消息处理：
 *
 * 客户端 -> 服务端消息（type）：
 *   join        { sessionId, token }           入会
 *   leave       { sessionId }                  离开
 *   draft_update{ sessionId, payload }          草稿更新（仅本人 + 全量广播）
 *   draft_commit{ sessionId, payload }          草稿手动提交（本人 + 全量广播）
 *
 * 服务端 -> 客户端消息（type）：
 *   joined       { members[] }                  新成员加入广播
 *   left         { userId, nickname }           成员离开广播
 *   draft_update { userId, nickname, payload }   草稿更新广播
 *   draft_commit { userId, nickname, payload }   草稿提交广播
 *   member_list  { members[] }                  成员列表（入会成功后下发）
 *   closing      { sessionId, reason }          会话关闭通知
 *   error        { code, message }             错误通知
 *   pong         {}                             心跳响应
 *
 * 会话属性（session.getAttributes()）：
 *   userId       Long
 *   nickname     String
 *   sessionId    Long   当前所在房间
 *   auth         boolean 是否已鉴权
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CoopWSHandler extends TextWebSocketHandler {

    /** sessionId -> 在线人数 */
    private final Map<Long, AtomicInteger> roomCount = new ConcurrentHashMap<>();
    /** sessionId -> Set<WebSocketSession> */
    private final Map<Long, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();

    private final JwtTokenProvider jwtTokenProvider;
    private final SessionService sessionService;
    private final DraftService draftService;

    @Value("${palatophil.ws.heartbeat-interval-ms:25000}")
    private long heartbeatIntervalMs;

    // ======================== 连接生命周期 ========================

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        // 尝试 JWT 鉴权（query param token=xxx）
        String token = extractToken(session);
        if (token != null) {
            try {
                Claims claims = jwtTokenProvider.parse(token);
                Long userId = claims.get(JwtTokenProvider.CLAIM_USER_ID, Long.class);
                String role = claims.get(JwtTokenProvider.CLAIM_ROLE, String.class);
                session.getAttributes().put("userId", userId);
                session.getAttributes().put("auth", true);
                log.debug("WS 握手鉴权成功: userId={}", userId);
            } catch (JwtException e) {
                log.warn("WS 握手 token 无效: {}", e.getMessage());
            }
        }
        // 未鉴权也可以连（游客模式），但 join 时需要完整信息
        session.getAttributes().putIfAbsent("auth", false);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String raw = message.getPayload();
        JSONObject json;
        try {
            json = JSON.parseObject(raw);
        } catch (Exception e) {
            sendError(session, ErrorCode.BAD_REQUEST, "消息格式错误");
            return;
        }

        String type = json.getString("type");
        if (type == null) {
            sendError(session, ErrorCode.BAD_REQUEST, "缺少 type 字段");
            return;
        }

        switch (type) {
            case "join"      -> handleJoin(session, json);
            case "leave"     -> handleLeave(session, json);
            case "draft_update" -> handleDraftUpdate(session, json);
            case "draft_commit"  -> handleDraftCommit(session, json);
            case "ping"         -> send(session, Map.of("type", "pong"));
            default -> sendError(session, ErrorCode.BAD_REQUEST, "未知消息类型: " + type);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        Long userId = getUserId(session);
        Long sessionId = getCurrentRoom(session);
        if (userId != null && sessionId != null) {
            doLeave(sessionId, userId);
        }
        removeFromRoom(sessionId, session);
        log.info("WS 连接关闭: userId={} room={} reason={}", userId, sessionId, status);
    }

    // ======================== 消息处理 ========================

    private void handleJoin(WebSocketSession session, JSONObject json) {
        Long sessionId = json.getLong("sessionId");
        String nickname = json.getString("nickname");
        String token = json.getString("token");

        if (sessionId == null) {
            sendError(session, ErrorCode.BAD_REQUEST, "缺少 sessionId");
            return;
        }

        // 20 人限流（WS 连接维度）
        if (getRoomCount(sessionId) >= 20) {
            sendError(session, ErrorCode.SESSION_FULL, "会话人数已满");
            return;
        }

        // 已鉴权：token 优先；未鉴权：靠 nickname
        Long userId = null;
        if (token != null) {
            try {
                Claims claims = jwtTokenProvider.parse(token);
                userId = claims.get(JwtTokenProvider.CLAIM_USER_ID, Long.class);
            } catch (JwtException e) {
                sendError(session, ErrorCode.UNAUTHORIZED, "token 无效");
                return;
            }
        }

        // 更新 session 属性
        if (userId != null) session.getAttributes().put("userId", userId);
        session.getAttributes().put("nickname", nickname != null ? nickname : "用户");
        session.getAttributes().put("sessionId", sessionId);
        session.getAttributes().put("auth", userId != null);

        // 加入房间
        addToRoom(sessionId, session);

        // 通知其他成员
        List<?> members = sessionService.getOnlineMembers(sessionId).stream()
                .map(m -> Map.of(
                        "id", m.getId(),
                        "userId", m.getUserId() != null ? m.getUserId() : "",
                        "nickname", m.getNickname(),
                        "role", m.getRole()))
                .toList();

        // 发给新加入者
        send(session, Map.of(
                "type", "member_list",
                "sessionId", sessionId,
                "members", members));

        // 广播给其他人
        Map<String, Object> joinNotify = Map.of(
                "type", "joined",
                "userId", userId != null ? userId : "",
                "nickname", nickname != null ? nickname : "用户");
        broadcast(sessionId, joinNotify, session);

        log.info("WS 用户加入房间: sessionId={} userId={} nickname={}", sessionId, userId, nickname);
    }

    private void handleLeave(WebSocketSession session, JSONObject json) {
        Long sessionId = getCurrentRoom(session);
        Long userId = getUserId(session);
        if (sessionId == null || userId == null) return;
        doLeave(sessionId, userId);
        removeFromRoom(sessionId, session);
    }

    private void handleDraftUpdate(WebSocketSession session, JSONObject json) {
        Long sessionId = getCurrentRoom(session);
        Long userId = getUserId(session);
        String nickname = getNickname(session);
        String payload = json.getString("payload");

        if (sessionId == null) {
            sendError(session, ErrorCode.BAD_REQUEST, "请先加入会话");
            return;
        }
        if (userId == null || payload == null) {
            sendError(session, ErrorCode.BAD_REQUEST, "缺少参数");
            return;
        }

        // 存草稿（Redis + 定期 DB）
        draftService.saveDraft(sessionId, userId, payload);

        // 广播给所有人（含本人）
        Map<String, Object> msg = Map.of(
                "type", "draft_update",
                "userId", userId,
                "nickname", nickname,
                "payload", JSON.parseObject(payload));
        broadcast(sessionId, msg, null);
    }

    private void handleDraftCommit(WebSocketSession session, JSONObject json) {
        Long sessionId = getCurrentRoom(session);
        Long userId = getUserId(session);
        String nickname = getNickname(session);
        String payload = json.getString("payload");

        if (sessionId == null) {
            sendError(session, ErrorCode.BAD_REQUEST, "请先加入会话");
            return;
        }
        if (userId == null || payload == null) {
            sendError(session, ErrorCode.BAD_REQUEST, "缺少参数");
            return;
        }

        // 强制落 DB
        draftService.commitDraft(sessionId, userId, payload);

        // 广播给所有人
        Map<String, Object> msg = Map.of(
                "type", "draft_commit",
                "userId", userId,
                "nickname", nickname,
                "payload", JSON.parseObject(payload));
        broadcast(sessionId, msg, null);
    }

    // ======================== 内部方法 ========================

    private void doLeave(Long sessionId, Long userId) {
        sessionService.leave(sessionId, userId);
        Map<String, Object> msg = Map.of(
                "type", "left",
                "userId", userId,
                "nickname", getNicknameByUserId(sessionId, userId));
        broadcast(sessionId, msg, null);
    }

    private String getNicknameByUserId(Long sessionId, Long userId) {
        if (userId == null) return "用户";
        return sessionService.getOnlineMembers(sessionId).stream()
                .filter(m -> userId.equals(m.getUserId()))
                .findFirst()
                .map(m -> m.getNickname())
                .orElse("用户");
    }

    private void addToRoom(Long sessionId, WebSocketSession session) {
        rooms.computeIfAbsent(sessionId, k -> ConcurrentHashMap.newKeySet()).add(session);
        roomCount.computeIfAbsent(sessionId, k -> new AtomicInteger(0)).incrementAndGet();
    }

    private void removeFromRoom(Long sessionId, WebSocketSession session) {
        if (sessionId == null) return;
        Set<WebSocketSession> room = rooms.get(sessionId);
        if (room != null && room.remove(session)) {
            roomCount.getOrDefault(sessionId, new AtomicInteger(0)).decrementAndGet();
        }
    }

    private int getRoomCount(Long sessionId) {
        return roomCount.getOrDefault(sessionId, new AtomicInteger(0)).get();
    }

    private Long getCurrentRoom(WebSocketSession session) {
        Object v = session.getAttributes().get("sessionId");
        if (v instanceof Long) return (Long) v;
        if (v instanceof Integer) return ((Integer) v).longValue();
        return null;
    }

    private Long getUserId(WebSocketSession session) {
        Object v = session.getAttributes().get("userId");
        if (v instanceof Long) return (Long) v;
        if (v instanceof Integer) return ((Integer) v).longValue();
        return null;
    }

    private String getNickname(WebSocketSession session) {
        Object v = session.getAttributes().get("nickname");
        return v != null ? v.toString() : "用户";
    }

    private String extractToken(WebSocketSession session) {
        String uri = session.getUri() != null ? session.getUri().toString() : "";
        // query param: ?token=xxx
        int idx = uri.indexOf("token=");
        if (idx >= 0) {
            String rest = uri.substring(idx + 6);
            int end = rest.indexOf("&");
            return end >= 0 ? rest.substring(0, end) : rest;
        }
        return null;
    }

    private void broadcast(Long sessionId, Map<String, Object> msg, WebSocketSession exclude) {
        Set<WebSocketSession> room = rooms.get(sessionId);
        if (room == null) return;
        String json = JSON.toJSONString(msg);
        for (WebSocketSession s : room) {
            if (s != exclude && s.isOpen()) {
                try {
                    s.sendMessage(new TextMessage(json));
                } catch (IOException e) {
                    log.warn("WS 广播失败: {}", e.getMessage());
                }
            }
        }
    }

    private void send(WebSocketSession session, Map<String, Object> msg) {
        if (!session.isOpen()) return;
        try {
            session.sendMessage(new TextMessage(JSON.toJSONString(msg)));
        } catch (IOException e) {
            log.warn("WS 发送失败: {}", e.getMessage());
        }
    }

    private void sendError(WebSocketSession session, ErrorCode code, String message) {
        send(session, Map.of("type", "error", "code", code.getCode(), "message", message));
    }
}
