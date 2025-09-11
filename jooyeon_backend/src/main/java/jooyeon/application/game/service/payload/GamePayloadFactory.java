package jooyeon.application.game.service.payload;

import jooyeon.application.game.dto.fastapi.DayBarDto;
import jooyeon.application.game.dto.fastapi.StockSeriesDto;
import jooyeon.application.game.entity.GameStocksStarter;
import jooyeon.application.game.repository.GameStockStarterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
@RequiredArgsConstructor
public class GamePayloadFactory {

    private final GameStockStarterRepository starterRepo;

    /**
     * starter 테이블의 모든 레코드를 종목/턴 오름차순으로 읽어
     * 종목별 10개 DayBarDto 리스트로 묶어 StockSeriesDto 맵을 만든다.
     * + sector(String) payload 구성
     */
    public Map<String, StockSeriesDto> buildStockPayloadFromStarter() {
        List<GameStocksStarter> rows = starterRepo.findAllWithStockOrderByCodeAndTurn();

        Map<String, String> sectorByCode = new LinkedHashMap<>();
        Map<String, List<DayBarDto>> barsByCode = new LinkedHashMap<>();

        for (GameStocksStarter r : rows) {
            String code = r.getStock().getStockCode();
            String sector = r.getStock().getSector().name();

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
