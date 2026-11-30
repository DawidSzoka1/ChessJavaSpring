package com.chessd.chess.ranking.service;

import com.chessd.chess.game.entity.GameType;
import com.chessd.chess.ranking.entity.Ranking;
import com.chessd.chess.ranking.entity.RankingPosition;
import com.chessd.chess.ranking.repository.RankingPositionDao;
import com.chessd.chess.user.entity.User;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RankingPositionServiceImplTest {
    private final RankingPositionDao dao = mock(RankingPositionDao.class);
    private final RankingService rankingService = mock(RankingService.class);
    private final RankingPositionServiceImpl service = new RankingPositionServiceImpl(dao, rankingService);

    private static RankingPosition position(int points, int oldPosition) {
        RankingPosition position = new RankingPosition();
        position.setPoints(points);
        position.setPosition(oldPosition);
        return position;
    }

    @Test
    void updateRankingGivesSamePositionForSamePoints() {
        Ranking ranking = new Ranking();
        List<RankingPosition> sorted = List.of(position(50, 3), position(40, 1), position(40, 4), position(30, 2));
        when(dao.findAllByRankingOrderByPointsDesc(ranking)).thenReturn(sorted);

        service.updateRanking(ranking);

        assertEquals(List.of(1, 2, 2, 4), sorted.stream().map(RankingPosition::getPosition).toList());
    }

    @Test
    void updateRankingSavesOnlyChangedPositions() {
        Ranking ranking = new Ranking();
        List<RankingPosition> sorted = List.of(position(50, 1), position(40, 3));
        when(dao.findAllByRankingOrderByPointsDesc(ranking)).thenReturn(sorted);

        service.updateRanking(ranking);

        verify(dao, times(1)).save(any());
    }

    @Test
    void gameTypeWithoutRankingReturnsNull() {
        GameType rapid = new GameType();
        when(rankingService.findByGameType(rapid)).thenReturn(null);

        assertNull(service.findByUserAndGameType(new User(), rapid));
        verify(dao, never()).save(any());
    }
}
