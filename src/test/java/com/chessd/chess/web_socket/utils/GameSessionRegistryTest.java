package com.chessd.chess.web_socket.utils;

import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class GameSessionRegistryTest {
    private final GameSessionRegistry registry = new GameSessionRegistry();
    private final WebSocketSession white = mock(WebSocketSession.class);
    private final WebSocketSession black = mock(WebSocketSession.class);

    @Test
    void keepsBothPlayersWhenTheyJoinAtTheSameMoment() throws Exception {
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 2000; i++) {
                String gameId = "game-" + i;
                CyclicBarrier start = new CyclicBarrier(2);
                List<Future<?>> joins = List.of(
                        threads.submit(() -> joinAfter(start, gameId, white)),
                        threads.submit(() -> joinAfter(start, gameId, black)));
                for (Future<?> join : joins) {
                    join.get();
                }
                assertEquals(Set.of(white, black), Set.copyOf(registry.inGame(gameId)));
            }
        }
    }

    private Void joinAfter(CyclicBarrier start, String gameId, WebSocketSession session) throws Exception {
        start.await();
        registry.join(gameId, session);
        return null;
    }

    @Test
    void leavingRemovesOnlyThatSessionFromAllItsGames() {
        registry.join("first", white);
        registry.join("first", black);
        registry.join("second", white);

        registry.leave(white);

        assertEquals(List.of(black), registry.inGame("first"));
        assertEquals(List.of(), registry.inGame("second"));
    }

    @Test
    void leavingWithoutJoiningDoesNothing() {
        registry.leave(white);

        assertEquals(List.of(), registry.inGame("unknown"));
    }
}
