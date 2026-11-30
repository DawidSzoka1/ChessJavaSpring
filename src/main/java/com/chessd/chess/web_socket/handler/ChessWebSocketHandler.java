package com.chessd.chess.web_socket.handler;

import com.chessd.chess.web_socket.message.ClientMessage;
import com.chessd.chess.web_socket.message.CustomHandleTextMessage;
import com.chessd.chess.web_socket.message.MessageToJS;
import com.chessd.chess.web_socket.utils.SafeSession;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Handles WebSocket communication for the chess application.
 * This class extends {@link TextWebSocketHandler} to manage text-based WebSocket messages.
 * It processes messages sent by the client, delegates game logic to {@link CustomHandleTextMessage},
 * and responds with appropriate messages to the client.
 */
@Component
public class ChessWebSocketHandler extends TextWebSocketHandler {
    private final CustomHandleTextMessage customHandleTextMessage;

    @Autowired
    public ChessWebSocketHandler(CustomHandleTextMessage customHandleTextMessage) {
        this.customHandleTextMessage = customHandleTextMessage;
    }

    @Override
    public void afterConnectionEstablished(@NotNull WebSocketSession session) throws Exception {
        SafeSession.of(session)
                .sendMessage(new TextMessage(new MessageToJS("start", "game starts now", true).toJson()));
    }

    /**
     * Parses the message and passes it on. {@link CustomHandleTextMessage} sends all responses itself.
     *
     * @param session the {@link WebSocketSession} representing the connection.
     * @param message the {@link TextMessage} received from the client.
     * @throws Exception if the message is not valid JSON.
     */
    @Override
    protected void handleTextMessage(@NotNull WebSocketSession session, @NotNull TextMessage message) throws Exception {
        customHandleTextMessage.handleGameMessage(
                SafeSession.of(session), ClientMessage.fromPayload(message.getPayload()));
    }

    @Override
    public void afterConnectionClosed(@NotNull WebSocketSession session, @NotNull CloseStatus status) {
        customHandleTextMessage.closeConnection(SafeSession.of(session));
    }
}
