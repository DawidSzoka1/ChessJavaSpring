package com.chessd.chess.web_socket.handler;

import com.chessd.chess.game.entity.GameType;
import com.chessd.chess.web_socket.message.ClientMessage;
import com.chessd.chess.web_socket.message.CustomHandleTextMessage;
import com.chessd.chess.web_socket.message.MessageToJS;
import com.chessd.chess.web_socket.utils.SafeSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Queue;

@Slf4j
@Component
public class MatchmakingHandler extends TextWebSocketHandler {

    /**
     * Kolejki graczy szukających partii. Każdy dostęp pod blokadą tego obiektu.
     */
    private final Map<GameType, Queue<WebSocketSession>> waitingPlayers = new LinkedHashMap<>();
    private final CustomHandleTextMessage customHandleTextMessage;

    @Autowired
    public MatchmakingHandler(CustomHandleTextMessage customHandleTextMessage) {
        this.customHandleTextMessage = customHandleTextMessage;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        SafeSession.of(session)
                .sendMessage(new TextMessage(new MessageToJS("start", "game starts now", true).toJson()));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        ClientMessage clientMessage = ClientMessage.fromPayload(message.getPayload());
        WebSocketSession safeSession = SafeSession.of(session);
        MessageToJS response;
        synchronized (waitingPlayers) {
            response = customHandleTextMessage.handleLobbyMessage(safeSession, clientMessage, waitingPlayers);
        }
        safeSession.sendMessage(new TextMessage(response.toJson()));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        // Gracz, który wyszedł z lobby, nie może zostać wylosowany jako przeciwnik.
        synchronized (waitingPlayers) {
            waitingPlayers.values().forEach(queue -> queue.remove(SafeSession.of(session)));
        }
    }
}
