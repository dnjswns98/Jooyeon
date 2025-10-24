package jooyeon.application.game.service.payload;

import jooyeon.application.game.dto.fastapi.DayBarDto;
import jooyeon.application.game.dto.fastapi.StockSeriesDto;
import jooyeon.application.game.entity.GameStocksStarter;
import jooyeon.application.game.repository.GameChartsRepository;
import jooyeon.application.game.repository.GameStockStarterRepository;
import jooyeon.application.game.repository.projection.RangeBar;
import jooyeon.application.user.entity.Users;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

@Component
@RequiredArgsConstructor
public class GamePayloadFactory {

    private final GameStockStarterRepository starterRepo;
    private final GameChartsRepository chartsRepo;

    /**
     * starter 테이블의 모든 레코드를 종목/턴 오름차순으로 읽어
     * 종목별 10개 DayBarDto 리스트로 묶어 StockSeriesDto 맵을 만든다.
     * + sector(String) payload 구성
     */
    public Map<String, StockSeriesDto> buildStartPayloadFromStarter() {
        var rows = starterRepo.findAllWithStockOrderByCodeAndTurn();

        return assembleStock(rows);
    }

    /** predict용: [start..end] 10일 구간의 OHLC를 종목별로 묶어 sector와 함께 반환 */
    public Map<String, StockSeriesDto> buildPredictPayloadForRange(Users user,
                                                                   LocalDate start,
                                                                   LocalDate end) {
        var rows = chartsRepo.findBarsByUserAndDateRange(user, start, end);

        return assembleStock(rows);
    }

    public Map<String, StockSeriesDto> assembleStock(List<RangeBar> rows) {
        Map<String, List<DayBarDto>> barsByCode = new LinkedHashMap<>();
        Map<String, String> sectorByCode = new HashMap<>();

        for (var r : rows) {
            String code = r.getCode();
            String sector = r.getSector().name();

            sectorByCode.putIfAbsent(code, sector);

            barsByCode.computeIfAbsent(code, k -> new ArrayList<>())
                    .add(new DayBarDto(r.getOpen(), r.getClose(), r.getHigh(), r.getLow()));
        }

        Map<String, StockSeriesDto> stock = new LinkedHashMap<>();
        barsByCode.forEach((code, bars) -> {
            stock.put(code, new StockSeriesDto(sectorByCode.get(code), bars));
        });

        return stock;
    }
}
