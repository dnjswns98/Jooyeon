package jooyeon.application.game.service;

import jooyeon.application.game.dto.response.StockListResponseDto;
import jooyeon.application.game.repository.GameChartsRepository;
import jooyeon.application.game.repository.TurnsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GameService {

    private final TurnsRepository turnsRepository;
    private final GameChartsRepository gameChartsRepository;

    public List<StockListResponseDto> getStocksAtUserLatestTurn(Long userId) {
        Long latestTurnId = turnsRepository.findLatestTurnIdByUserId(userId);

        return gameChartsRepository.findStockListAtTurn(latestTurnId);
    }
}
