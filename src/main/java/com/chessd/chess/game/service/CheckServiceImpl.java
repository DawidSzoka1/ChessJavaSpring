package com.chessd.chess.game.service;

import com.chessd.chess.figure.entity.Figure;
import com.chessd.chess.figure.entity.Pawn;
import com.chessd.chess.figure.repository.FigureDao;
import com.chessd.chess.figure.service.FigureMoveServiceFactory;
import com.chessd.chess.figure.utils.Position;
import com.chessd.chess.game.entity.Game;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;

/**
 * Szach i legalność ruchów. Próbne ruchy wykonuje na kopii mapy z planszą, więc nie zmienia figur
 * (wcześniej przestawiał prawdziwe figury i cofał ruch).
 */
@Service
public class CheckServiceImpl implements CheckService {
    private final FigureDao figureDao;
    private final FigureMoveServiceFactory serviceFactory;
    private final GameService gameService;

    @Autowired
    public CheckServiceImpl(FigureDao figureDao, FigureMoveServiceFactory serviceFactory, GameService gameService) {
        this.figureDao = figureDao;
        this.serviceFactory = serviceFactory;
        this.gameService = gameService;
    }

    @Override
    public void refreshAfterMove(Game game) {
        HashMap<Position, Figure> board = gameService.getBoard(game);
        for (Figure figure : board.values()) {
            figure.setMoves(this.getLegalMoves(figure, board));
            figureDao.update(figure);
        }
        String color = game.getNextMove();
        game.setCheckStatus(this.isInCheck(color, board) ? color : "N");
        gameService.update(game);
    }

    @Override
    public List<String> getLegalMoves(Figure figure, HashMap<Position, Figure> board) {
        List<String> moves = serviceFactory.getMoveService(figure.getName()).getAvailableMoves(figure, board);
        moves.removeIf(move -> !this.isKingSafeAfterMove(figure, Position.fromString(move).orElseThrow(), board));
        return moves;
    }

    @Override
    public boolean isInCheck(String color, HashMap<Position, Figure> board) {
        return board.entrySet().stream()
                .filter(field -> this.isKing(field.getValue(), color))
                .anyMatch(field -> this.isAttacked(field.getKey(), color, board));
    }

    @Override
    public boolean isKingSafeAfterMove(Figure figure, String move, Game game) {
        return this.isKingSafeAfterMove(figure, Position.fromString(move).orElseThrow(), gameService.getBoard(game));
    }

    private boolean isKingSafeAfterMove(Figure figure, Position target, HashMap<Position, Figure> board) {
        HashMap<Position, Figure> afterMove = new HashMap<>(board);
        afterMove.remove(figure.getPosition());
        // Nadpisuje zbitą figurę, więc nie liczy się już ona jako atakująca.
        afterMove.put(target, figure);
        return !this.isInCheck(figure.getColor(), afterMove);
    }

    private boolean isKing(Figure figure, String color) {
        return figure.getName().equals("king") && figure.getColor().equals(color);
    }

    private boolean isAttacked(Position field, String color, HashMap<Position, Figure> board) {
        return board.values().stream()
                .filter(enemy -> !enemy.getColor().equals(color))
                .anyMatch(enemy -> this.attacks(enemy, field, board));
    }

    private boolean attacks(Figure figure, Position field, HashMap<Position, Figure> board) {
        int rows = field.getRow() - figure.getRow();
        int cols = Math.abs(field.getCol() - figure.getCol());
        if (figure instanceof Pawn pawn) {
            // Pionek atakuje tylko na ukos; jego ruch do przodu nie daje szacha.
            return rows == pawn.getDirection() && cols == 1;
        }
        return serviceFactory.getMoveService(figure.getName())
                .getAvailableMoves(figure, board)
                .contains(field.toString());
    }
}
