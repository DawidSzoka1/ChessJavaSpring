package com.chessd.chess.game.service;

import com.chessd.chess.figure.repository.FigureDao;
import com.chessd.chess.game.entity.Game;
import com.chessd.chess.game.entity.GameType;
import com.chessd.chess.game.utils.GameResult;
import com.chessd.chess.ranking.entity.Ranking;
import com.chessd.chess.ranking.entity.RankingPosition;
import com.chessd.chess.ranking.service.RankingPositionService;
import com.chessd.chess.ranking.service.RankingService;
import com.chessd.chess.user.entity.User;
import com.chessd.chess.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EndGameServiceImplTest {
    private final GameService gameService = mock(GameService.class);
    private final RankingPositionService rankingPositionService = mock(RankingPositionService.class);
    private final RankingService rankingService = mock(RankingService.class);
    private final UserService userService = mock(UserService.class);
    private final EndGameServiceImpl service = new EndGameServiceImpl(
            mock(FigureDao.class), gameService, rankingPositionService, rankingService, userService);

    private final GameType blitz = new GameType();
    private final Ranking blitzRanking = new Ranking();
    private User white;
    private User black;
    private RankingPosition whitePosition;
    private RankingPosition blackPosition;
    private Game game;

    private static User user(int id, int ranking) {
        User user = new User();
        user.setId(id);
        user.setRanking(ranking);
        return user;
    }

    private static RankingPosition rankingPosition(int points) {
        RankingPosition position = new RankingPosition();
        position.setPoints(points);
        return position;
    }

    @BeforeEach
    void setUp() {
        white = user(1, 100);
        black = user(2, 10);
        whitePosition = rankingPosition(1000);
        blackPosition = rankingPosition(15);
        game = new Game();
        game.setGameId("game-1");
        game.setWhite(white);
        game.setBlack(black);
        game.setGameType(blitz);

        when(gameService.getGameById("game-1")).thenReturn(Optional.of(game));
        when(rankingService.findByGameType(blitz)).thenReturn(blitzRanking);
        when(rankingPositionService.findByUserAndGameType(white, blitz)).thenReturn(whitePosition);
        when(rankingPositionService.findByUserAndGameType(black, blitz)).thenReturn(blackPosition);
        // Zachowanie jak w GameServiceImpl.endGame: wynik i zwycięzca
        doAnswer(invocation -> {
            Game ended = invocation.getArgument(0);
            GameResult result = invocation.getArgument(1);
            ended.setResult(result);
            ended.setWinner(result == GameResult.WHITE_WINS ? ended.getWhite()
                    : result == GameResult.BLACK_WINS ? ended.getBlack() : null);
            return null;
        }).when(gameService).endGame(any(), any());
    }

    @Test
    void winnerGainsAndLoserLosesPointsButNotBelowZero() {
        service.handleAfterGame(game, GameResult.WHITE_WINS);

        assertEquals(1020, whitePosition.getPoints());
        assertEquals(0, blackPosition.getPoints());
        assertEquals(120, white.getRanking());
        assertEquals(0, black.getRanking());
        verify(rankingPositionService).updateRanking(blitzRanking);
    }

    @Test
    void drawGivesPointsToBothPlayers() {
        service.handleAfterGame(game, GameResult.DRAW);

        assertEquals(1002, whitePosition.getPoints());
        assertEquals(17, blackPosition.getPoints());
        assertEquals(102, white.getRanking());
        assertEquals(12, black.getRanking());
    }

    @Test
    void finishedGameIsNotCountedTwice() {
        service.handleAfterGame(game, GameResult.WHITE_WINS);
        service.handleAfterGame(game, GameResult.BLACK_WINS);

        assertEquals(1020, whitePosition.getPoints());
        assertEquals(120, white.getRanking());
        verify(gameService, times(1)).endGame(any(), any());
    }

    @Test
    void gameTypeWithoutRankingStillUpdatesPlayerRanking() {
        when(rankingService.findByGameType(blitz)).thenReturn(null);
        when(rankingPositionService.findByUserAndGameType(any(), any())).thenReturn(null);

        service.handleAfterGame(game, GameResult.BLACK_WINS);

        assertEquals(80, white.getRanking());
        assertEquals(30, black.getRanking());
        verify(rankingPositionService, never()).updateRanking(any());
    }
}
