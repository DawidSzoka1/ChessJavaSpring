package com.chessd.chess.game.listener;

import com.chessd.chess.game.entity.Game;
import com.chessd.chess.game.event.AfterMoveEvent;
import com.chessd.chess.game.event.EndGameEvent;
import com.chessd.chess.game.service.CheckService;
import com.chessd.chess.game.service.GameService;
import com.chessd.chess.move.entity.Move;
import com.chessd.chess.move.service.MoveService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;


@Slf4j
@Component
public class AfterMoveListener {
    private final CheckService checkService;
    private final MoveService moveService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final GameService gameService;

    @Autowired
    public AfterMoveListener(CheckService checkService, MoveService moveService, ApplicationEventPublisher applicationEventPublisher, GameService gameService) {
        this.checkService = checkService;
        this.moveService = moveService;
        this.applicationEventPublisher = applicationEventPublisher;
        this.gameService = gameService;
    }


    @EventListener
    public void onAfterMove(AfterMoveEvent event) {
        this.saveMove(event);
        // Legalne ruchy muszą być policzone jako ostatnie: na ich podstawie EndGameListener rozpoznaje mata i pata.
        checkService.refreshAfterMove(event.getGame());
        applicationEventPublisher.publishEvent(new EndGameEvent(event));
    }

    private void saveMove(AfterMoveEvent event){
        Move move = new Move();
        Game game = event.getGame();
        move.setGameId(game);
        move.setUserId(event.getFigure().getOwnerId());
        move.setStartPosition(event.getFrom());
        move.setEndPosition(event.getTo());
        move.setTime(Timestamp.from(Instant.now()));
        move.setMoveId(game.getGameId().substring(0, 20) + move.getUserId().getId() + game.getMoveCount());
        game.setMoveCount(game.getMoveCount() + 1);
        moveService.save(move);
        gameService.save(game);
    }
}
