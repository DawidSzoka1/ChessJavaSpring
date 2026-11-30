package com.chessd.chess.web_socket.utils;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Połączenia otwarte w każdej partii. Dołączanie i wychodzenie są atomowe: gdy obaj gracze łączą się
 * w tej samej chwili, zostają zapisane oba połączenia (wcześniej drugie potrafiło nadpisać pierwsze
 * i jeden z graczy nie dostawał ruchów).
 */
@Component
public class GameSessionRegistry {
    private final Map<String, Set<WebSocketSession>> sessionsByGame = new ConcurrentHashMap<>();

    public void join(String gameId, WebSocketSession session) {
        sessionsByGame.compute(gameId, (id, current) -> {
            Set<WebSocketSession> sessions = current == null ? ConcurrentHashMap.newKeySet() : current;
            sessions.add(session);
            return sessions;
        });
    }

    public void leave(WebSocketSession session) {
        for (String gameId : sessionsByGame.keySet()) {
            sessionsByGame.computeIfPresent(gameId, (id, sessions) -> {
                sessions.remove(session);
                return sessions.isEmpty() ? null : sessions;
            });
        }
    }

    public List<WebSocketSession> inGame(String gameId) {
        Set<WebSocketSession> sessions = sessionsByGame.get(gameId);
        return sessions == null ? List.of() : List.copyOf(sessions);
    }
}
