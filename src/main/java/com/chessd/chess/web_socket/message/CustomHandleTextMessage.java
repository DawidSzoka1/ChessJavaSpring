package com.chessd.chess.web_socket.message;

import com.chessd.chess.figure.entity.Figure;
import com.chessd.chess.figure.repository.FigureDao;
import com.chessd.chess.figure.utils.Position;
import com.chessd.chess.game.entity.Game;
import com.chessd.chess.game.entity.GameType;
import com.chessd.chess.game.event.EndGameEvent;
import com.chessd.chess.game.service.GameService;
import com.chessd.chess.game.service.GameTypeService;
import com.chessd.chess.game.utils.GameResult;
import com.chessd.chess.user.entity.User;
import com.chessd.chess.user.service.UserService;
import com.chessd.chess.web_socket.utils.GameSessionRegistry;
import com.chessd.chess.web_socket.utils.MatchmakingMechanism;
import com.chessd.chess.web_socket.utils.UserHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.security.Principal;
import java.util.LinkedList;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.stream.Stream;

/**
 * Obsługuje wiadomości WebSocket: partię (ruchy, remis, poddanie) i szukanie przeciwnika.
 * Komponent jest wspólny dla wszystkich graczy, więc nie przechowuje danych pojedynczej wiadomości.
 */
@Slf4j
@Component
public class CustomHandleTextMessage {
    private final GameService gameService;
    private final MatchmakingMechanism matchmakingMechanism;
    private final UserService userService;
    private final UserHelper userHelper;
    private final FigureDao figureDao;
    private final GameTypeService gameTypeService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final GameSessionRegistry sessions;
    /**
     * Wiadomości z jednej partii są obsługiwane po kolei (różne partie mogą iść równolegle).
     */
    private final Object[] gameLocks = Stream.generate(Object::new).limit(64).toArray();

    @Autowired
    public CustomHandleTextMessage(GameService gameService,
                                   MatchmakingMechanism matchmakingMechanism,
                                   UserService userService,
                                   UserHelper userHelper,
                                   FigureDao figureDao,
                                   GameTypeService gameTypeService,
                                   ApplicationEventPublisher applicationEventPublisher,
                                   GameSessionRegistry sessions) {
        this.gameService = gameService;
        this.matchmakingMechanism = matchmakingMechanism;
        this.userService = userService;
        this.userHelper = userHelper;
        this.figureDao = figureDao;
        this.gameTypeService = gameTypeService;
        this.applicationEventPublisher = applicationEventPublisher;
        this.sessions = sessions;
    }

    /**
     * Obsługuje wiadomość z partii i wysyła odpowiedzi do gracza oraz do pozostałych połączeń w partii.
     */
    public void handleGameMessage(WebSocketSession session, ClientMessage message) {
        try {
            synchronized (gameLocks[Math.floorMod(message.gameId().hashCode(), gameLocks.length)]) {
                switch (message.messageType()) {
                    case "move", "take" -> this.move(session, message);
                    case "start" -> this.joinGame(session, message);
                    case "getMoves" -> this.send(session, this.possibleMoves(message));
                    case "offer_draw" -> this.sendToOpponent(session, message,
                            new MessageToJS("DRAWOFFER", "Propozycja remisu", true));
                    case "reject_draw" -> this.sendToOpponent(session, message,
                            new MessageToJS("DRAWREJECT", "Remis odrzucony", true));
                    case "accept_draw" -> this.acceptDraw(session, message);
                    case "surrender" -> this.surrender(session, message);
                    default -> this.send(session, this.pongMessage());
                }
            }
        } catch (RuntimeException e) {
            // Błędna wiadomość nie może zamknąć połączenia gracza.
            log.warn("Nie udało się obsłużyć wiadomości {}", message, e);
            this.send(session, this.error("Nie udało się obsłużyć wiadomości"));
        }
    }

    public void closeConnection(WebSocketSession session) {
        sessions.leave(session);
    }

    private void joinGame(WebSocketSession session, ClientMessage message) {
        Optional<Game> game = gameService.getGameById(message.gameId());
        if (game.isEmpty()) {
            this.send(session, this.error("Nie ma takiej partii"));
            return;
        }
        sessions.join(message.gameId(), session);
        // Liczba ruchów pozwala przeglądarce wykryć, że coś zmieniło się między wczytaniem strony a połączeniem.
        this.send(session, new MessageToJS("START", String.valueOf(game.get().getMoveCount()), true));
        if (game.get().getResult() != GameResult.ONGOING) {
            this.send(session, new MessageToJS("END", game.get().getResult().name(), true));
        }
    }

    private void move(WebSocketSession session, ClientMessage message) {
        User user = this.loggedInUser(session);
        if (user == null) {
            this.send(session, this.error("Zaloguj sie!"));
            return;
        }
        String[] squares = message.message().split("-");
        boolean capture;
        try {
            capture = gameService.move(message.gameId(), squares[0], squares[1], user);
        } catch (Exception e) {
            this.send(session, this.error(this.rootMessage(e)));
            return;
        }
        this.send(session, new MessageToJS(capture ? "TAKE" : "MOVE", squares[1], true));
        MessageToJS enemyMove = new MessageToJS("ENEMY", message.message(), true);
        for (WebSocketSession other : sessions.inGame(message.gameId())) {
            if (!other.getId().equals(session.getId())) {
                this.send(other, enemyMove);
            }
        }
        this.announceEnd(message.gameId());
    }

    private void acceptDraw(WebSocketSession session, ClientMessage message) {
        Optional<Game> game = this.gameOfPlayer(session, message);
        if (game.isEmpty()) {
            return;
        }
        applicationEventPublisher.publishEvent(new EndGameEvent(this, game.get(), GameResult.DRAW));
        this.sendToOpponent(session, message, new MessageToJS("DRAWACCEPT", "Remis zaakceptowany", true));
        this.announceEnd(message.gameId());
    }

    private void surrender(WebSocketSession session, ClientMessage message) {
        Optional<Game> game = this.gameOfPlayer(session, message);
        if (game.isEmpty()) {
            return;
        }
        String userName = session.getPrincipal().getName();
        GameResult result = game.get().getWhite().getUserName().equals(userName)
                ? GameResult.BLACK_WINS : GameResult.WHITE_WINS;
        applicationEventPublisher.publishEvent(new EndGameEvent(this, game.get(), result));
        this.sendToAll(message.gameId(), new MessageToJS("SURRENDER", "Gracz: " + userName + " sie poddal", true));
        this.announceEnd(message.gameId());
    }

    /**
     * Gdy partia się skończyła (mat, pat, remis, poddanie), mówi o tym wszystkim połączeniom w partii.
     */
    private void announceEnd(String gameId) {
        gameService.getGameById(gameId)
                .filter(game -> game.getResult() != GameResult.ONGOING)
                .ifPresent(game -> this.sendToAll(gameId, new MessageToJS("END", game.getResult().name(), true)));
    }

    private MessageToJS possibleMoves(ClientMessage message) {
        Optional<Game> game = gameService.getGameById(message.gameId());
        Optional<Position> position = Position.fromString(message.message());
        if (game.isEmpty() || position.isEmpty()) {
            return new MessageToJS("MOVES", "", false);
        }
        Figure figure = figureDao.getFigureByPosition(position.get(), game.get());
        if (figure == null) {
            return new MessageToJS("MOVES", "", false);
        }
        return new MessageToJS("MOVES", String.join(",", figure.getMoves()), true);
    }

    /**
     * Partia, jeśli zalogowany użytkownik w niej gra. W przeciwnym razie wysyła błąd.
     */
    private Optional<Game> gameOfPlayer(WebSocketSession session, ClientMessage message) {
        Principal principal = session.getPrincipal();
        Optional<Game> game = gameService.getGameById(message.gameId())
                .filter(g -> principal != null
                        && (g.getWhite().getUserName().equals(principal.getName())
                        || g.getBlack().getUserName().equals(principal.getName())));
        if (game.isEmpty()) {
            this.send(session, this.error("Nie grasz w tej partii"));
        }
        return game;
    }

    private void sendToOpponent(WebSocketSession session, ClientMessage message, MessageToJS toSend) {
        Optional<Game> game = this.gameOfPlayer(session, message);
        if (game.isEmpty()) {
            return;
        }
        String white = game.get().getWhite().getUserName();
        String opponent = white.equals(session.getPrincipal().getName())
                ? game.get().getBlack().getUserName() : white;
        for (WebSocketSession other : sessions.inGame(message.gameId())) {
            if (other.getPrincipal() != null && other.getPrincipal().getName().equals(opponent)) {
                this.send(other, toSend);
            }
        }
    }

    private void sendToAll(String gameId, MessageToJS message) {
        sessions.inGame(gameId).forEach(session -> this.send(session, message));
    }

    /**
     * Zerwane połączenie jednego gracza nie może przerwać obsługi wiadomości drugiego.
     */
    private void send(WebSocketSession session, MessageToJS message) {
        if (!session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(new TextMessage(message.toJson()));
        } catch (IOException | RuntimeException e) {
            log.warn("Nie udało się wysłać wiadomości do sesji {}: {}", session.getId(), e.getMessage());
        }
    }

    private User loggedInUser(WebSocketSession session) {
        Principal principal = session.getPrincipal();
        return principal == null ? null : userService.findByUserName(principal.getName());
    }

    private MessageToJS error(String text) {
        return new MessageToJS("ERROR", "", text, false);
    }

    private String rootMessage(Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage();
    }

    /**
     * Constructs a "pong" message response to keep the WebSocket connection alive.
     *
     * @return a {@link MessageToJS} object representing the pong response.
     */
    private MessageToJS pongMessage() {
        return new MessageToJS("PONG", "pong", true);
    }

    /**
     * Obsługuje wiadomość z lobby. Kolejki są wspólne, więc wywołujący musi trzymać ich blokadę.
     */
    public MessageToJS handleLobbyMessage(WebSocketSession session, ClientMessage message,
                                          Map<GameType, Queue<WebSocketSession>> waitingPlayers) {
        return switch (message.messageType()) {
            case "queue" -> this.queueMessage(session, message, waitingPlayers);
            case "cancel" -> {
                waitingPlayers.values().forEach(queue -> queue.remove(session));
                yield new MessageToJS("CANCEL", message.gameId(), true);
            }
            default -> this.pongMessage();
        };
    }

    private MessageToJS queueMessage(WebSocketSession session, ClientMessage message,
                                     Map<GameType, Queue<WebSocketSession>> waitingPlayers) {
        GameType gameType = gameTypeService.findByType(message.message());
        if (gameType == null) {
            return new MessageToJS("BADREQUEST", "", false);
        }
        // Gracz czeka najwyżej w jednej kolejce, więc podwójne kliknięcie nie połączy go z samym sobą.
        waitingPlayers.values().forEach(queue -> queue.remove(session));
        Queue<WebSocketSession> waitingByGameType = waitingPlayers
                .computeIfAbsent(gameType, type -> new LinkedList<>());
        Map<String, Object> response = matchmakingMechanism.lookForOpponent(session, waitingByGameType);
        if (!(Boolean) response.get("result")) {
            waitingByGameType.add(session);
            return new MessageToJS("QUEUE", "waiting for other player..", true);
        }
        WebSocketSession opponent = (WebSocketSession) response.get("player2");
        String createdId = matchmakingMechanism.createGame(
                userHelper.userFromWebSession(session), userHelper.userFromWebSession(opponent), gameType);
        this.send(opponent, new MessageToJS("FOUND", createdId, true));
        return new MessageToJS("FOUND", createdId, true);
    }
}
