package jooyeon.application.stock.service;

import jooyeon.application.stock.dto.StockInfoResponseDto;
import jooyeon.application.stock.entity.Stocks;
import jooyeon.application.stock.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class StockService {

    private final StockRepository stockRepository;

    @Transactional(readOnly = true)
    public StockInfoResponseDto getStockInfo(String stockCode){
        Stocks stockInfo = stockRepository.findByStockCode(stockCode);

        return StockInfoResponseDto.fromEntity(stockInfo);
    }
}
