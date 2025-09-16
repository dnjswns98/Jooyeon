package jooyeon.application.stock.service;

import jooyeon.application.stock.dto.StockInfoResponseDto;
import jooyeon.application.stock.entity.Stocks;
import jooyeon.application.stock.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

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

    @Transactional(readOnly = true)
    public List<StockInfoResponseDto> getStockList() {
        return stockRepository.findAll()
                .stream()
                .map(StockInfoResponseDto::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<StockInfoResponseDto> getStockList(Pageable pageable) {
        return stockRepository.findAll(pageable)
                .map(StockInfoResponseDto::fromEntity);
    }
}
