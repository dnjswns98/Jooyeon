package jooyeon.application.stock.service;

import jooyeon.application.stock.dto.request.FastApiNewsSearchRequestDto;
import jooyeon.application.stock.dto.request.NewsSearchRequestDto;
import jooyeon.application.stock.dto.response.NewsSearchResponseDto;
import jooyeon.application.trading.dto.response.TradeResponseDto;
import jooyeon.common.external.fastapi.FastApiClient;
import jooyeon.application.stock.dto.response.HoldingResponseDto;
import jooyeon.application.stock.dto.response.StockInfoResponseDto;
import jooyeon.application.stock.entity.Stocks;
import jooyeon.application.stock.repository.HoldingRepository;
import jooyeon.application.stock.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StockService {

    private final StockRepository stockRepository;
    private final HoldingRepository holdingRepository;
    private final FastApiClient fastApiClient;

    @Transactional(readOnly = true)
    public StockInfoResponseDto getStockInfo(String stockCode){
        Stocks stockInfo = stockRepository.findByStockCode(stockCode);

        return StockInfoResponseDto.fromEntity(stockInfo);
    }

    @Transactional(readOnly = true)
    public List<StockInfoResponseDto> getStockList() {
        // 기본 정렬: 시가총액 내림차순
        Sort sortSpec = Sort.by(Sort.Direction.DESC, "marketCap");
        return stockRepository.findAll(sortSpec)
                .stream()
                .map(StockInfoResponseDto::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<StockInfoResponseDto> getStockList(Pageable pageable) {
        // 외부에서 정렬을 주지 않은 경우에도 기본 정렬이 시가총액 내림차순이 되도록 보정
        Sort sort = pageable.getSort().isUnsorted()
                ? Sort.by(Sort.Direction.DESC, "marketCap")
                : pageable.getSort();

        Pageable adjusted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);

        return stockRepository.findAll(adjusted)
                .map(StockInfoResponseDto::fromEntity);
    }

    @Transactional(readOnly = true)
    public Page<StockInfoResponseDto> searchStocks(
            String query,
            Stocks.ExchangeCode exchange,   // nullable
            Stocks.StockStatus status,      // nullable
            int page,
            int size,
            String sort // ex) "name,asc" / "stockCode,asc" / "listDate,desc"
    ) {
        // 빈 문자열은 null 처리
        String q = (query == null || query.isBlank()) ? null : query.trim();

        // 기본 정렬: 시가총액 내림차순
        Sort sortSpec = Sort.by(Sort.Direction.DESC, "marketCap");
        if (sort != null && !sort.isBlank()) {
            String[] sp = sort.split(",", 2);
            String field = sp[0];
            Sort.Direction dir = (sp.length > 1 && sp[1].equalsIgnoreCase("desc"))
                    ? Sort.Direction.DESC : Sort.Direction.ASC;
            sortSpec = Sort.by(dir, field);
        }

        Pageable pageable = PageRequest.of(page, size, sortSpec);

        return stockRepository.searchStocks(q, exchange, status, pageable)
                .map(StockInfoResponseDto::fromEntity);
    }

    public Page<HoldingResponseDto> getMyHoldings(Long userId, Pageable pageable) {
        return holdingRepository.findHoldingsByUser(userId, pageable);
    }

    public Page<HoldingResponseDto> searchMyHoldings(Long userId, String q, Pageable pageable){
        String keyword = (q == null || q.isBlank()) ? null : q.trim();
        return holdingRepository.searchHoldingsByUser(userId, q, pageable);
    }

    @Transactional(readOnly = true)
    public NewsSearchResponseDto searchNews(NewsSearchRequestDto request) {
        Stocks stock = stockRepository.findById(request.getStockCode())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 주식 코드입니다: " + request.getStockCode()));

        String companyName = stock.getName();

        FastApiNewsSearchRequestDto fastApiRequest = new FastApiNewsSearchRequestDto(companyName, request.getMaxResults());

        return fastApiClient.searchNews(fastApiRequest);
    }

    @Transactional(readOnly = true)
    public Optional<HoldingResponseDto> getHoldingDetail(Long userId, String stockCode) {
        return holdingRepository.findHoldingDetailByUserAndStock(userId, stockCode);
    }
}
