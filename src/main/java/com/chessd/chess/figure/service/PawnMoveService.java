package com.chessd.chess.figure.service;

import com.chessd.chess.figure.entity.Figure;
import com.chessd.chess.figure.entity.Pawn;
import com.chessd.chess.move.service.MoveService;
import com.chessd.chess.figure.utils.Position;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

@Service
public class PawnMoveService implements FigureMoveService {
    private final MoveService moveService;

    @Autowired
    public PawnMoveService(@Lazy MoveService moveService) {
        this.moveService = moveService;
    }

    @Override
    public List<String> getAvailableMoves(Figure figure, HashMap<Position, Figure> board) {
        ArrayList<String> moves = new ArrayList<>();
        int direction = ((Pawn) figure).getDirection();
        int nextRow = figure.getRow() + direction;
        // Promocji jeszcze nie ma, więc pionek nie może wejść na ostatnią linię.
        if (nextRow <= 0 || nextRow >= 7) {
            return moves;
        }
        if (this.isEmpty(nextRow, figure.getCol(), board)) {
            moves.add(Position.fromRowCol(nextRow, figure.getCol()).orElseThrow().toString());
            boolean onStartRow = figure.getRow() == (direction == 1 ? 1 : 6);
            // Ruch o dwa pola tylko wtedy, gdy oba są wolne (pionek nie przeskakuje figur).
            if (onStartRow && this.isEmpty(nextRow + direction, figure.getCol(), board)) {
                moves.add(Position.fromRowCol(nextRow + direction, figure.getCol()).orElseThrow().toString());
            }
        }
        moves.addAll(availableTakes(figure, board));
        return moves;
    }

    private boolean isEmpty(int row, int col, HashMap<Position, Figure> board) {
        return board.get(Position.fromRowCol(row, col).orElseThrow()) == null;
    }

    public List<String> availableTakes(Figure figure, HashMap<Position, Figure> board) {
        ArrayList<String> moves = new ArrayList<>();
        int startRow = figure.getRow();
        int startCol = figure.getCol();
        for (int i = -1; i <= 1; i += 2) {
            int newRow = startRow + ((Pawn) figure).getDirection();
            int newCol = startCol + i;
            if (moveService.validRowCol(newRow, newCol)) {
                Figure toTake = board.get(Position.fromRowCol(newRow, newCol).orElseThrow());
                if (toTake != null && !toTake.getColor().equals(figure.getColor())) {
                    moves.add(toTake.getPosition().toString());
                }
            }
        }
        return moves;
    }
}
