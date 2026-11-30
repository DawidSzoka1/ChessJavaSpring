package com.chessd.chess.web_socket.utils;

import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

/**
 * Sesję WebSocket może obsługiwać naraz kilka wątków (odpowiedź dla gracza i ruch przeciwnika),
 * a zwykła sesja nie pozwala na równoczesne wysyłanie. Wszystko wysyłamy więc przez jeden dekorator na sesję.
 */
public final class SafeSession {
    private static final String KEY = SafeSession.class.getName();
    private static final int SEND_TIME_LIMIT_MS = 5_000;
    private static final int BUFFER_SIZE_LIMIT = 64 * 1024;

    private SafeSession() {
    }

    public static WebSocketSession of(WebSocketSession session) {
        return (WebSocketSession) session.getAttributes().computeIfAbsent(KEY,
                key -> new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT));
    }
}
