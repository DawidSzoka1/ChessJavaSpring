package com.chessd.chess.web_socket.message;

import com.chessd.chess.figure.repository.FigureDao;
import com.chessd.chess.game.entity.Game;
import com.chessd.chess.game.entity.GameType;
import com.chessd.chess.game.event.EndGameEvent;
import com.chessd.chess.game.exception.InvalidMove;
import com.chessd.chess.game.service.GameService;
import com.chessd.chess.game.service.GameTypeService;
import com.chessd.chess.game.utils.GameResult;
import com.chessd.chess.user.entity.User;
import com.chessd.chess.user.service.UserService;
import com.chessd.chess.web_socket.utils.GameSessionRegistry;
import com.chessd.chess.web_socket.utils.MatchmakingMechanism;
import com.chessd.chess.web_socket.utils.UserHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CustomHandleTextMessageTest {
    private static final String GAME_ID = "game";

    private final GameService gameService = mock(GameService.class);
    private final UserService userService = mock(UserService.class);
    private final GameTypeService gameTypeService = mock(GameTypeService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CustomHandleTextMessage handler = new CustomHandleTextMessage(
            gameService, new MatchmakingMechanism(gameService, null), userService, mock(UserHelper.class),
            mock(FigureDao.class), gameTypeService, events, new GameSessionRegistry());

    private final User whiteUser = user("white");
    private final User blackUser = user("black");
    private final WebSocketSession white = session("white");
    private final WebSocketSession black = session("black");
    private final WebSocketSession spectator = session("spectator");
    private Game game;

    private static User user(String name) {
        User user = new User();
        user.setUserName(name);
        return user;
    }

    private static WebSocketSession session(String userName) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(userName);
        when(session.isOpen()).thenReturn(true);
        when(session.getPrincipal()).thenReturn(() -> userName);
        return session;
    }

    @BeforeEach
    void setUp() {
        game = new Game(GAME_ID);
        game.setWhite(whiteUser);
        game.setBlack(blackUser);
        game.setResult(GameResult.ONGOING);
        when(gameService.getGameById(GAME_ID)).thenReturn(Optional.of(game));
        when(userService.findByUserName("white")).thenReturn(whiteUser);
        when(userService.findByUserName("black")).thenReturn(blackUser);
        for (WebSocketSession session : List.of(white, black, spectator)) {
            handler.handleGameMessage(session, message("start", "start"));
            clearInvocations(session);
        }
    }

    private static ClientMessage message(String type, String text) {
        return new ClientMessage(text, type, GAME_ID);
    }

    /**
     * Wysłane wiadomości jako "TYP:treść", w kolejności wysłania.
     */
    private static List<String> sentTo(WebSocketSession session) throws IOException {
        ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
        verify(session, atLeast(0)).sendMessage(sent.capture());
        return sent.getAllValues().stream().map(text -> {
            try {
                MessageToJS message = MessageToJS.fromJson(text.getPayload());
                return message.getType() + ":" + message.getContent();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }).toList();
    }

    @Test
    void moveReachesEveryoneElseInTheGame() throws Exception {
        handler.handleGameMessage(white, message("move", "e2-e4"));

        assertEquals(List.of("MOVE:e4"), sentTo(white));
        assertEquals(List.of("ENEMY:e2-e4"), sentTo(black));
        assertEquals(List.of("ENEMY:e2-e4"), sentTo(spectator));
    }

    @Test
    void serverDecidesWhetherTheMoveIsACapture() throws Exception {
        when(gameService.move(GAME_ID, "e4", "d5", whiteUser)).thenReturn(true);

        handler.handleGameMessage(white, message("move", "e4-d5"));

        assertEquals(List.of("TAKE:d5"), sentTo(white));
    }

    @Test
    void rejectedMoveIsNotShownToTheOpponent() throws Exception {
        when(gameService.move(any(), any(), any(), any())).thenThrow(new InvalidMove("Niedozwolony ruch"));

        handler.handleGameMessage(white, message("move", "e2-e5"));

        assertTrue(sentTo(white).getFirst().startsWith("ERROR:"));
        assertEquals(List.of(), sentTo(black));
    }

    @Test
    void brokenConnectionOfOnePlayerDoesNotStopTheMove() throws Exception {
        doThrow(new IOException("broken pipe")).when(black).sendMessage(any());

        handler.handleGameMessage(white, message("move", "e2-e4"));

        assertEquals(List.of("MOVE:e4"), sentTo(white));
        assertEquals(List.of("ENEMY:e2-e4"), sentTo(spectator));
    }

    @Test
    void finishedGameIsAnnouncedToBothPlayersAfterTheLastMove() throws Exception {
        when(gameService.move(any(), any(), any(), any())).thenAnswer(call -> {
            game.setResult(GameResult.BLACK_WINS);
            return false;
        });

        handler.handleGameMessage(black, message("move", "d8-h4"));

        assertEquals(List.of("MOVE:h4", "END:BLACK_WINS"), sentTo(black));
        assertEquals(List.of("ENEMY:d8-h4", "END:BLACK_WINS"), sentTo(white));
    }

    @Test
    void playerIsTakenFromTheLoginAndNotFromTheMessage() throws Exception {
        ClientMessage forged = ClientMessage.fromPayload(
                "{\"message\":\"e2-e4\",\"messageType\":\"move\",\"gameId\":\"game\",\"userName\":\"white\"}");

        handler.handleGameMessage(black, forged);

        verify(gameService).move(GAME_ID, "e2", "e4", blackUser);
    }

    @Test
    void surrenderEndsTheGameForTheLoggedInPlayer() {
        handler.handleGameMessage(black, message("surrender", "surrender"));

        ArgumentCaptor<EndGameEvent> event = ArgumentCaptor.forClass(EndGameEvent.class);
        verify(events).publishEvent(event.capture());
        assertEquals(GameResult.WHITE_WINS, event.getValue().getGameResult());
    }

    @Test
    void spectatorCannotSurrenderOrAcceptADraw() {
        handler.handleGameMessage(spectator, message("surrender", "surrender"));
        handler.handleGameMessage(spectator, message("accept_draw", ""));

        verifyNoInteractions(events);
    }

    @Test
    void drawOfferGoesOnlyToTheOpponent() throws Exception {
        handler.handleGameMessage(white, message("offer_draw", ""));

        assertEquals(List.of("DRAWOFFER:Propozycja remisu"), sentTo(black));
        assertEquals(List.of(), sentTo(white));
        assertEquals(List.of(), sentTo(spectator));
    }

    @Test
    void joiningReturnsTheNumberOfMovesSoTheBrowserCanCatchUp() throws Exception {
        game.setMoveCount(3);

        handler.handleGameMessage(white, message("start", "start"));

        assertEquals(List.of("START:3"), sentTo(white));
    }

    @Test
    void malformedMessageDoesNotCloseTheConnection() throws Exception {
        handler.handleGameMessage(white, message("move", "e2"));

        assertTrue(sentTo(white).getFirst().startsWith("ERROR:"));
    }

    @Test
    void clickingPlayTwiceDoesNotMatchThePlayerWithThemselves() {
        when(gameTypeService.findByType("Classical")).thenReturn(new GameType());
        Map<GameType, Queue<WebSocketSession>> queues = new HashMap<>();

        handler.handleLobbyMessage(white, message("queue", "Classical"), queues);
        MessageToJS second = handler.handleLobbyMessage(white, message("queue", "Classical"), queues);

        assertEquals("QUEUE", second.getType());
        assertEquals(1, queues.values().stream().mapToInt(Queue::size).sum());
    }

    @Test
    void playerWhoLeftTheLobbyIsNotMatched() {
        when(gameTypeService.findByType("Classical")).thenReturn(new GameType());
        Map<GameType, Queue<WebSocketSession>> queues = new HashMap<>();
        handler.handleLobbyMessage(white, message("queue", "Classical"), queues);
        when(white.isOpen()).thenReturn(false);

        assertEquals("QUEUE", handler.handleLobbyMessage(black, message("queue", "Classical"), queues).getType());
    }
}
