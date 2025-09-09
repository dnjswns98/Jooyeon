package jooyeon.application.game.service;

import jooyeon.application.game.dto.response.StockListResponseDto;
import jooyeon.application.game.repository.GameChartsRepository;
import jooyeon.application.game.repository.TurnsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GameService {

    private final TurnsRepository turnsRepository;
    private final GameChartsRepository gameChartsRepository;

    public List<StockListResponseDto> getStocksAtUserLatestDate(Long userId) {
        LocalDate latest = turnsRepository.findLatestTurnDateByUserId(userId);

        LocalDate prev = latest.minusDays(1);
        var todayList = gameChartsRepository.findStockListByDateAndUserId(latest, userId);

        var prevCloseMap = gameChartsRepository.findCloseByDateAndUserId(prev, userId).stream()
                .collect(Collectors.toMap(
                        r -> (String) r[0],
                        r -> ((Number) r[1]).longValue()
                ));

        List<StockListResponseDto> filled = new ArrayList<>(todayList.size());
        for (var r : todayList) {
            Long prevClose = prevCloseMap.get(r.stockCode());
            long changePrice = r.closePrice() - prevClose;
            Double changeRate = changeRate(prevCloseMap.get(r.stockCode()), r.closePrice());
            filled.add(new StockListResponseDto(
                    r.stockCode(), r.stockName(),
                    r.openPrice(), r.highPrice(),
                    r.lowPrice(), r.closePrice(),
                    changePrice, changeRate
            ));
        }
        return filled;
    }

    private double changeRate(Long prevClose, Long currClose) {
        return Math.round(((currClose - prevClose) * 1000.0 / prevClose)) / 10.0;
    }
}
