package com.chessd.chess.web_socket.message;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Jedna wiadomość z przeglądarki. Osobny, niezmienny obiekt dla każdej wiadomości, dzięki czemu
 * równoczesne wiadomości różnych graczy nie nadpisują sobie danych.
 * Nazwa gracza z przeglądarki jest pomijana: gracza rozpoznajemy po zalogowanej sesji.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ClientMessage(String message, String messageType, String gameId) {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public ClientMessage {
        message = message == null ? "" : message;
        messageType = messageType == null ? "" : messageType;
        gameId = gameId == null ? "" : gameId;
    }

    public static ClientMessage fromPayload(String payload) throws JsonProcessingException {
        return MAPPER.readValue(payload, ClientMessage.class);
    }
}
