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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EndGameServiceImpl implements EndGameService {
    static final int WIN_POINTS = 20;
    static final int LOSS_POINTS = 20;
    static final int DRAW_POINTS = 2;

    private final FigureDao figureDao;
    private final GameService gameService;
    private final RankingPositionService rankingPositionService;
    private final RankingService rankingService;
    private final UserService userService;

    @Autowired
    public EndGameServiceImpl(FigureDao figureDao, GameService gameService,
                              RankingPositionService rankingPositionService, RankingService rankingService,
                              UserService userService) {
        this.figureDao = figureDao;
        this.gameService = gameService;
        this.rankingPositionService = rankingPositionService;
        this.rankingService = rankingService;
        this.userService = userService;
    }

    @Override
    public boolean lookForEndGame(Game game, String color) {
        return figureDao.possibleMoveByColor(game, color);
    }

    @Override
    public void handleAfterGame(Game game) {
        this.handleAfterGame(game, null);
    }

    /**
     * Kończy partię i nalicza punkty. Partia, która już się skończyła (np. drugie „Poddaj się”
     * albo remis po macie), jest pomijana, żeby punkty nie naliczyły się dwa razy.
     */
    @Override
    @Transactional
    public void handleAfterGame(Game game, GameResult gameResult) {
        Game current = gameService.getGameById(game.getGameId()).orElse(game);
        if (current.getResult() != GameResult.ONGOING) {
            return;
        }
        GameResult result = gameResult == null ? GameResult.fromCheckStatus(current.getCheckStatus()) : gameResult;
        gameService.endGame(current, result);
        this.processPoints(current);
    }

    private void processPoints(Game game) {
        User white = game.getWhite();
        User black = game.getBlack();
        User winner = game.getWinner();
        if (winner == null) {
            this.addPoints(game, white, DRAW_POINTS);
            this.addPoints(game, black, DRAW_POINTS);
        } else {
            User loser = winner.equals(black) ? white : black;
            this.addPoints(game, winner, WIN_POINTS);
            this.addPoints(game, loser, -LOSS_POINTS);
        }
        Ranking ranking = rankingService.findByGameType(game.getGameType());
        if (ranking != null) {
            rankingPositionService.updateRanking(ranking);
        }
    }

    /**
     * Zmienia punkty gracza w rankingu trybu gry (jeśli ten tryb ma ranking) i ogólny ranking gracza
     * pokazywany w lobby („Twój ranking”). Punkty nie spadają poniżej zera.
     */
    private void addPoints(Game game, User user, int delta) {
        if (user == null) {
            return;
        }
        GameType gameType = game.getGameType();
        RankingPosition position = rankingPositionService.findByUserAndGameType(user, gameType);
        if (position != null) {
            position.setPoints(Math.max(position.getPoints() + delta, 0));
            rankingPositionService.save(position);
        }
        user.setRanking(Math.max(user.getRanking() + delta, 0));
        userService.save(user);
    }
}
