package com.chessd.chess.game.service;

import com.chessd.chess.figure.entity.Figure;
import com.chessd.chess.game.entity.Game;
import com.chessd.chess.game.entity.GameType;
import com.chessd.chess.game.utils.GameResult;
import com.chessd.chess.figure.utils.Position;
import com.chessd.chess.user.entity.User;
import org.springframework.data.domain.Page;
import java.util.List;
import java.util.HashMap;
import java.util.Optional;

public interface GameService {
    void startGame(Game game);

    /**
     * Sprawdza i wykonuje ruch.
     *
     * @return true, jeśli ruch był biciem
     */
    boolean move(String gameId, String from, String to, User user) throws Exception;

    void endGame(Game game, GameResult result);

    Page<Game> getGamesByPlayer(int pageNumber, int pageSize, User user);

    int countWonGames(User user);

    int countLostGames(User user);

    int countDrawGames(User user);

    Page<Game> getAllGames(int pageNumber, int pageSize);

    Page<Game> getAllLiveGames(int pageNumber, int pageSize);

    Page<Game> getAllEndedGames(int pageNumber, int pageSize);

    Optional<Game> getGameById(String gameId);

    void save(Game game);

    void update(Game game);

    void delete(Game game);

    HashMap<Position, Figure> getBoard(Game game);

    Figure[][] getBoardAsTable(Game game);

    List<Game> findAllByGameType(GameType gameType);

    void setGameTypeNull(GameType gameType);
}
