package com.chessd.chess.game.service;

import com.chessd.chess.figure.entity.Figure;
import com.chessd.chess.figure.entity.Pawn;
import com.chessd.chess.figure.repository.FigureDao;
import com.chessd.chess.figure.service.*;
import com.chessd.chess.figure.utils.CreatingFigures;
import com.chessd.chess.figure.utils.Position;
import com.chessd.chess.game.entity.Game;
import com.chessd.chess.move.service.MoveService;
import com.chessd.chess.move.service.MoveServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Zasady gry na prawdziwych serwisach ruchów, bez Springa i bez bazy.
 */
class CheckServiceImplTest {
    private static final String START = "Ra1 Nb1 Bc1 Qd1 Ke1 Bf1 Ng1 Rh1 Pa2 Pb2 Pc2 Pd2 Pe2 Pf2 Pg2 Ph2 "
            + "ra8 nb8 bc8 qd8 ke8 bf8 ng8 rh8 pa7 pb7 pc7 pd7 pe7 pf7 pg7 ph7";

    private final FigureDao figureDao = mock(FigureDao.class);
    private final GameService gameService = mock(GameService.class);
    private final CheckServiceImpl service = new CheckServiceImpl(figureDao, moveServices(), gameService);

    private static FigureMoveServiceFactory moveServices() {
        MoveService moveService = new MoveServiceImpl(null, null, null, null);
        GenericMoveService generic = new GenericMoveService();
        return new FigureMoveServiceFactory(List.of(
                new PawnMoveService(moveService), new KnightMoveService(moveService), new KingMoveService(moveService),
                new BishopMoveService(generic), new RookMoveService(generic), new QueenMoveService(generic)));
    }

    /**
     * Plansza z zapisu typu "Ke1 qd8": wielka litera to białe, mała to czarne.
     */
    private static HashMap<Position, Figure> board(String pieces) {
        HashMap<Position, Figure> board = new HashMap<>();
        for (String piece : pieces.split(" ")) {
            String color = Character.isUpperCase(piece.charAt(0)) ? "W" : "B";
            Position position = at(piece.substring(1));
            board.put(position, switch (Character.toLowerCase(piece.charAt(0))) {
                case 'p' -> new Pawn(color, position, null, List.of(), null);
                case 'n' -> CreatingFigures.putFigure("knight", color, position, null, null);
                case 'b' -> CreatingFigures.putFigure("bishop", color, position, null, null);
                case 'r' -> CreatingFigures.putFigure("rook", color, position, null, null);
                case 'q' -> CreatingFigures.putFigure("queen", color, position, null, null);
                case 'k' -> CreatingFigures.putFigure("king", color, position, null, null);
                default -> throw new IllegalArgumentException(piece);
            });
        }
        return board;
    }

    private static Position at(String field) {
        return Position.fromString(field).orElseThrow();
    }

    private HashMap<Position, Figure> afterMoves(String moves) {
        HashMap<Position, Figure> board = board(START);
        for (String move : moves.split(" ")) {
            String[] fields = move.split("-");
            Figure figure = board.get(at(fields[0]));
            assertTrue(service.getLegalMoves(figure, board).contains(fields[1]), "niedozwolony ruch " + move);
            board.remove(figure.getPosition());
            figure.setPosition(at(fields[1]));
            board.put(figure.getPosition(), figure);
        }
        return board;
    }

    private Set<String> legalMoves(String field, HashMap<Position, Figure> board) {
        return Set.copyOf(service.getLegalMoves(board.get(at(field)), board));
    }

    private long countMoves(String color, HashMap<Position, Figure> board) {
        return board.values().stream().filter(figure -> figure.getColor().equals(color))
                .mapToLong(figure -> service.getLegalMoves(figure, board).size()).sum();
    }

    @ParameterizedTest
    @CsvSource({
            "f2-f3 e7-e5 g2-g4 d8-h4, W",
            "e2-e4 e7-e5 d1-h5 b8-c6 f1-c4 g8-f6 h5-f7, B"
    })
    void checkmateLeavesNoLegalMovesAndKingInCheck(String moves, String loser) {
        HashMap<Position, Figure> board = afterMoves(moves);

        assertTrue(service.isInCheck(loser, board));
        assertEquals(0, countMoves(loser, board));
    }

    @Test
    void stalemateLeavesNoLegalMovesWithoutCheck() {
        HashMap<Position, Figure> board = afterMoves("e2-e3 a7-a5 d1-h5 a8-a6 h5-a5 h7-h5 h2-h4 a6-h6 a5-c7 f7-f6 "
                + "c7-d7 e8-f7 d7-b7 d8-d3 b7-b8 d3-h7 b8-c8 f7-g6 c8-e6");

        assertFalse(service.isInCheck("B", board));
        assertEquals(0, countMoves("B", board));
    }

    @Test
    void refreshAfterMoveSavesLegalMovesForWholeBoardAndTheSideInCheck() {
        HashMap<Position, Figure> board = afterMoves("f2-f3 e7-e5 g2-g4 d8-h4");
        Game game = new Game("test");
        game.setNextMove("W");
        when(gameService.getBoard(game)).thenReturn(board);

        service.refreshAfterMove(game);

        assertEquals("W", game.getCheckStatus());
        assertTrue(board.values().stream().filter(figure -> figure.getColor().equals("W"))
                .allMatch(figure -> figure.getMoves().isEmpty()));
        verify(figureDao, times(32)).update(any());
    }

    @Test
    void kingCanCaptureUnprotectedCheckingPiece() {
        assertTrue(legalMoves("e8", afterMoves("e2-e4 e7-e5 d1-h5 b8-c6 h5-f7")).contains("f7"));
    }

    @Test
    void pieceThatHasJustMovedCanBeCaptured() {
        assertTrue(legalMoves("e4", afterMoves("e2-e4 d7-d5")).contains("d5"));
    }

    @Test
    void checkCanBeBlockedOrTheCheckingPieceCaptured() {
        HashMap<Position, Figure> board = board("Ke1 Rd2 Na6 re8 ka8");

        assertEquals(Set.of("e2"), legalMoves("d2", board));
        assertEquals(Set.of(), legalMoves("a6", board));
        // Goniec c6 może zbić wieżę albo zasłonić króla na e4.
        assertEquals(Set.of("e8", "e4"), legalMoves("c6", board("Ke1 Bc6 re8 ka7")));
    }

    @Test
    void pinnedPieceCannotExposeItsKing() {
        assertEquals(Set.of(), legalMoves("e2", board("Ke1 Ne2 re8 ka8")));
        assertEquals(Set.of("e3", "e4", "e5", "e6", "e7", "e8"),
                legalMoves("e2", board("Ke1 Re2 re8 ka8")));
    }

    @Test
    void kingCannotStepOntoAttackedFieldsOrRetreatAlongTheLineOfCheck() {
        assertEquals(Set.of("d1", "f1", "d2", "f2"), legalMoves("e1", board("Ke1 re8 ka8")));
        assertEquals(Set.of("d3", "d4", "d5", "f3", "f4", "f5"), legalMoves("e4", board("Ke4 re8 ka8")));
        assertFalse(legalMoves("e1", board("Ke1 ke3")).contains("e2"));
    }

    @Test
    void protectedCheckingPieceCannotBeCapturedByKing() {
        assertFalse(legalMoves("e1", board("Ke1 qe2 re8 ka8")).contains("e2"));
    }

    @Test
    void pawnGivesCheckOnlyDiagonally() {
        assertFalse(service.isInCheck("W", board("Ke4 pe5 ka8")));
        assertTrue(service.isInCheck("W", board("Ke4 pd5 ka8")));
        assertFalse(service.isInCheck("W", board("Ke4 pd3 ka8")));
    }

    @Test
    void pawnCannotJumpOverPieces() {
        assertEquals(Set.of(), legalMoves("f2", board("Ke1 Pf2 Nf3 ka8")));
        assertEquals(Set.of("f3"), legalMoves("f2", board("Ke1 Pf2 nf4 ka8")));
    }

    @Test
    void pawnAtTheEdgeOfTheBoardDoesNotThrow() {
        assertEquals(Set.of(), legalMoves("h7", board("Ke1 Ph7 ka8")));
        assertEquals(Set.of(), legalMoves("a2", board("Ke1 pa2 kh8")));
    }

    /**
     * Perft: liczba możliwych sekwencji ruchów od pozycji początkowej (znane wartości). Do czwartego półruchu
     * nie może wystąpić roszada, bicie w przelocie ani promocja, których aplikacja jeszcze nie obsługuje.
     */
    @ParameterizedTest
    @CsvSource({"1, 20, 0", "2, 400, 0", "3, 8902, 0", "4, 197281, 8"})
    void generatesExactlyTheLegalMoves(int depth, long positions, long checkmates) {
        long[] mates = {0};

        assertEquals(positions, perft(board(START), "W", depth, mates));
        assertEquals(checkmates, mates[0]);
    }

    private long perft(HashMap<Position, Figure> board, String color, int depth, long[] mates) {
        if (depth == 0) {
            // Pełne liczenie ruchów tylko przy szachu, żeby test był szybki.
            if (service.isInCheck(color, board) && countMoves(color, board) == 0) {
                mates[0]++;
            }
            return 1;
        }
        long positions = 0;
        for (Figure figure : List.copyOf(board.values())) {
            if (!figure.getColor().equals(color)) {
                continue;
            }
            Position from = figure.getPosition();
            for (String move : service.getLegalMoves(figure, board)) {
                HashMap<Position, Figure> next = new HashMap<>(board);
                next.remove(from);
                next.put(at(move), figure);
                figure.setPosition(at(move));
                positions += perft(next, color.equals("W") ? "B" : "W", depth - 1, mates);
                figure.setPosition(from);
            }
        }
        return positions;
    }
}
