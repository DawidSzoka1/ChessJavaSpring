package com.chessd.chess.game.service;

import com.chessd.chess.figure.entity.Figure;
import com.chessd.chess.figure.utils.Position;
import com.chessd.chess.game.entity.Game;

import java.util.HashMap;
import java.util.List;

public interface CheckService {
    /**
     * Po ruchu liczy od nowa legalne ruchy wszystkich figur (na aktualnej planszy), zapisuje je
     * i ustawia, czy gracz, który ma teraz ruch, jest szachowany.
     */
    void refreshAfterMove(Game game);

    /**
     * Ruchy figury, po których jej król nie jest atakowany. Puste dla wszystkich figur gracza
     * oznaczają mata (gdy jest szach) albo pata (gdy szacha nie ma).
     */
    List<String> getLegalMoves(Figure figure, HashMap<Position, Figure> board);

    boolean isInCheck(String color, HashMap<Position, Figure> board);

    boolean isKingSafeAfterMove(Figure figure, String move, Game game);
}
