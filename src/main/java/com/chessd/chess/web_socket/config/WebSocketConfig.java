package com.chessd.chess.web_socket.config;

import com.chessd.chess.web_socket.handler.ChessWebSocketHandler;
import com.chessd.chess.web_socket.handler.MatchmakingHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final ChessWebSocketHandler chessWebSocketHandler;
    private final MatchmakingHandler matchmakingHandler;
    // Dodatkowe dozwolone originy (np. inna domena frontu). Połączenia z tej samej domeny co aplikacja
    // są dozwolone zawsze. Uwaga: origin to schemat + host + port, bez ścieżki.
    private final String[] allowedOrigins;

    @Autowired
    public WebSocketConfig(ChessWebSocketHandler chessWebSocketHandler, MatchmakingHandler matchmakingHandler,
                           @Value("${app.websocket.allowed-origins:http://localhost:8080}") String[] allowedOrigins){
        this.chessWebSocketHandler = chessWebSocketHandler;
        this.matchmakingHandler = matchmakingHandler;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(chessWebSocketHandler, "/ws/chess")
                .setAllowedOrigins(allowedOrigins);

        registry.addHandler(matchmakingHandler, "/ws/play")
                .setAllowedOrigins(allowedOrigins);
    }
}
