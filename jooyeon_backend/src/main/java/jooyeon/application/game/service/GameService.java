package jooyeon.application.game.service;

import jakarta.annotation.Nullable;
import jooyeon.application.game.dto.request.StockRequestDto;
import jooyeon.application.game.dto.response.*;
import jooyeon.application.game.entity.*;
import jooyeon.application.game.entity.id.GameHoldingsId;
import jooyeon.application.game.repository.*;
import jooyeon.application.user.entity.Users;
import jooyeon.application.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GameService {

    private final TurnsRepository turnsRepository;
    private final GameChartsRepository gameChartsRepository;
    private final GameRepository gameRepository;
    private final GameHoldingsRepository gameHoldingsRepository;
    private final GameStockRepository gameStockRepository;
    private final GameNewsRepository gameNewsRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<StockListResponseDto> getStocksAtUserLatestDate(Long userId) {
        return buildStocksAtLatestDate(userId, null);
    }

    @Transactional(readOnly = true)
    public List<StockListResponseDto> searchStocks(Long userId, String keyword) {
        String k = (keyword == null) ? "" : keyword.trim();

        if(k.isEmpty()){
            return buildStocksAtLatestDate(userId, null);
        }

        List<String> codes = gameStockRepository.searchByKeyword(k)
                .stream().map(GameStocks::getStockCode).toList();

        if(codes.isEmpty()) return List.of();

        return buildStocksAtLatestDate(userId, new HashSet<>(codes));
    }

    private List<StockListResponseDto> buildStocksAtLatestDate(Long userId, @Nullable Set<String> codeFilter) {
        LocalDate latest = turnsRepository.findLatestTurnDateByUserId(userId);
        if (latest == null) return List.of();

        LocalDate prev = latest.minusDays(1);

        // 1) 오늘 OHLC 전체 로딩
        var todayAll = gameChartsRepository.findStockListByDateAndUserId(latest, userId);

        // 2) 검색일 때만 코드 필터링
        var todayList = (codeFilter == null)
                ? todayAll
                : todayAll.stream()
                .filter(r -> codeFilter.contains(r.stockCode()))
                .toList();

        if (todayList.isEmpty()) return List.of();

        // 3) 전일 종가 맵
        var prevCloseMap = gameChartsRepository.findCloseByDateAndUserId(prev, userId).stream()
                .collect(Collectors.toMap(
                        r -> (String) r[0],
                        r -> ((Number) r[1]).longValue()
                ));

        // 4) 등락 계산 (첫 턴 없음 가정 → prevClose 존재)
        List<StockListResponseDto> out = new ArrayList<>(todayList.size());
        for (var r : todayList) {
            long prevClose = prevCloseMap.get(r.stockCode());
            long changePrice = r.closePrice() - prevClose;
            Double changeRate = changeRate(prevClose, r.closePrice());

            out.add(new StockListResponseDto(
                    r.stockCode(), r.stockName(),
                    r.openPrice(), r.highPrice(),
                    r.lowPrice(), r.closePrice(),
                    changePrice, changeRate
            ));
        }
        return out;
    }

    private double changeRate(Long prevClose, Long currClose) {
        return Math.round(((currClose - prevClose) * 10000.0 / prevClose)) / 100.0;
    }

    @Transactional
    public HoldingResponseDto buyStock(Long userId, StockRequestDto request) {

        //유저의 현재 게임 정보와 최신 턴 날짜 조회
        Games game = gameRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저의 게임 정보를 찾을 수 없습니다."));
        LocalDate latestTurnDate = turnsRepository.findLatestTurnDateByUserId(userId);
        if (latestTurnDate == null) {
            throw new IllegalStateException("게임에 참여하고 있지 않습니다.");
        }


        // 매수하려는 주식의 현재 가격 정보 조회
        GameCharts chart = gameChartsRepository.findByTurn_UserIdAndTurn_TurnDateAndStock_StockCode(userId, latestTurnDate, request.stockCode())
                .orElseThrow(() -> new IllegalArgumentException("해당 주식의 차트 정보를 찾을 수 없습니다."));

        // 종가(close)를 매수 가격으로 결정
        long purchasePricePerShare = chart.getClose();
        long totalPurchaseAmount = purchasePricePerShare * request.quantity();

        // 보유 현금(withholding)이 총 매수 금액보다 많은지 확인
        if (game.getWithholding() < totalPurchaseAmount) {
            throw new IllegalStateException("보유 현금이 부족합니다.");
        }
        game.updateWithholding(game.getWithholding() - totalPurchaseAmount);
        GameHoldings holding = gameHoldingsRepository.findById(new GameHoldingsId(userId, request.stockCode()))
                .map(h -> {
                    // 이미 보유한 주식이면, 수량 및 평단가 업데이트
                    h.buy(request.quantity(), purchasePricePerShare);
                    return h;
                })
                .orElseGet(() -> {
                    // 새로 매수하는 주식이면, GameHoldings 엔티티 생성
                    GameStocks stock = gameStockRepository.findById(request.stockCode())
                            .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 주식 코드입니다."));

                    GameHoldings newHolding = GameHoldings.builder()
                            .user(game.getUser())
                            .stock(stock)
                            .quantity(request.quantity())
                            .totalPrice(totalPurchaseAmount)
                            .build();
                    return gameHoldingsRepository.save(newHolding);
                });
        long diffAmount = (chart.getClose() - holding.getAvgPrice()) * holding.getQuantity();
        double plRate = ((double) chart.getClose() / holding.getAvgPrice() - 1) * 100;

        return new HoldingResponseDto(

                holding.getStock().getStockCode(),
                holding.getStock().getName(),
                chart.getClose(),
                holding.getQuantity(),
                holding.getTotalPrice(),
                holding.getAvgPrice(),
                diffAmount,
                plRate
        );
    }

    @Transactional
    public HoldingResponseDto sellStock(Long userId, StockRequestDto request) {
        // 유저의 현재 게임 정보와 최신 턴 날짜 조회
        Games game = gameRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저의 게임 정보를 찾을 수 없습니다."));
        LocalDate latestTurnDate = turnsRepository.findLatestTurnDateByUserId(userId);
        if (latestTurnDate == null) {
            throw new IllegalStateException("게임에 참여하고 있지 않습니다.");
        }

        // 매도하려는 주식의 보유 정보 조회
        GameHoldings holding = gameHoldingsRepository.findById(new GameHoldingsId(userId, request.stockCode()))
                .orElseThrow(() -> new IllegalStateException("보유하고 있지 않은 주식입니다."));

        // 매도하려는 주식의 현재 가격 정보 조회
        GameCharts chart = gameChartsRepository.findByTurn_UserIdAndTurn_TurnDateAndStock_StockCode(userId, latestTurnDate, request.stockCode())
                .orElseThrow(() -> new IllegalArgumentException("해당 주식의 차트 정보를 찾을 수 없습니다."));

        long sellPricePerShare = chart.getClose();

        // 매도 처리
        holding.sell(request.quantity(), sellPricePerShare);

        // 현금 업데이트
        long totalSellAmount = sellPricePerShare * request.quantity();
        game.updateWithholding(game.getWithholding() + totalSellAmount);

        // 매도 후 남은 수량
        long remainingQuantity = holding.getQuantity();

        // 남은 수량이 0이면 보유 목록에서 삭제
        if (remainingQuantity == 0) {
            gameHoldingsRepository.delete(holding);
        }

        long diffAmount = (chart.getClose() - holding.getAvgPrice()) * holding.getQuantity();
        double plRate = holding.getAvgPrice() == 0 ? 0 : ((double) chart.getClose() / holding.getAvgPrice() - 1) * 100;


        return new HoldingResponseDto(
                holding.getStock().getStockCode(),
                holding.getStock().getName(),
                chart.getClose(),
                holding.getQuantity(),
                holding.getTotalPrice(),
                holding.getAvgPrice(),
                diffAmount,
                plRate
        );
    }

    @Transactional(readOnly = true)
    public List<HoldingResponseDto> getHoldings(Long userId) {
        return buildHoldings(userId, null);
    }

    @Transactional(readOnly = true)
    public List<HoldingResponseDto> searchHoldings(Long userId, String keyword) {
        return buildHoldings(userId, keyword);
    }

    @Transactional(readOnly = true)
    public List<HoldingResponseDto> buildHoldings(Long userId, @Nullable String keyword) {
        // 최신 날짜
        LocalDate latest = turnsRepository.findLatestTurnDateByUserId(userId);
        if (latest == null) return List.of();

        // 보유 목록 로딩
        final String k = (keyword == null) ? "" : keyword.trim();
        final List<Object[]> rows = k.isEmpty()
                ? gameHoldingsRepository.findUserHoldingsRaw(userId)
                : gameHoldingsRepository.findUserHoldingsRaw(userId, k);

        if (rows.isEmpty()) return List.of();

        // 최신 종가 맵 (유저 조건 포함 버전 권장)
        List<String> codes = rows.stream().map(r -> (String) r[4]).toList();
        Map<String, Long> priceMap = gameChartsRepository
                .findCloseByDateAndUserIdAndCodes(latest, userId, codes)
                .stream()
                .collect(Collectors.toMap(
                        r -> (String) r[0],
                        r -> ((Number) r[1]).longValue()
                ));

        List<HoldingResponseDto> list = new ArrayList<>(rows.size());
        for (Object[] r : rows) {
            String name = (String) r[0];
            long qty    = ((Number) r[1]).longValue();
            long total  = ((Number) r[2]).longValue();
            long avg    = ((Number) r[3]).longValue();
            String code = (String) r[4];

            long curr   = priceMap.get(code);
            long diff   = curr - avg;                 // 현재시세 - 평단가
            Double rate = changeRate(avg, curr);      // 수익률(%)

            list.add(new HoldingResponseDto(code, name, curr, qty, total, avg, diff, rate));
        }
        return list;
    }

    //차트조회
    public List<ChartDataResponseDto> getChartData(Long userId, String stockCode) {
        LocalDate endDate = turnsRepository.findLatestTurnDateByUserId(userId);
        if (endDate == null) {
            // 게임 시작 전이거나 턴 데이터가 없는 경우 빈 리스트 반환
            return List.of();
        }
        LocalDate startDate = endDate.minusDays(9);

        return gameChartsRepository.findChartData(userId, stockCode, startDate, endDate);
    }

    @Transactional(readOnly = true)
    public PortfolioSummaryResponseDto getSummary(Long userId) {
        // 1) 현금
        Games game = gameRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("게임 정보가 없습니다."));
        long available = game.getWithholding(); // 주문가능(현금)

        // 2) 최신 턴 날짜
        LocalDate latest = turnsRepository.findLatestTurnDateByUserId(userId);

        long holdingsValue = 0L; // 잔고 평가
        long totalBuyCost  = 0L; // 총 구매 금액

        if (latest != null) {
            // 3) 보유 + 현재가 맵
            List<Object[]> rows = gameHoldingsRepository.findUserHoldingsRaw(userId);
            Map<String, Long> priceMap = gameChartsRepository.findCloseByDateAndUserId(latest, userId)
                    .stream().collect(Collectors.toMap(
                            r -> (String) r[0],
                            r -> ((Number) r[1]).longValue()
                    ));

            for (Object[] r : rows) {
                long qty        = ((Number) r[1]).longValue();
                long totalPrice = ((Number) r[2]).longValue();
                String code     = (String) r[4];

                long curr = priceMap.getOrDefault(code, 0L);
                holdingsValue += curr * qty;
                totalBuyCost  += totalPrice;
            }
        }

        // 4) 합산 지표
        long estimatedAsset = holdingsValue + available;           // 추정자산
        long evalProfit     = holdingsValue - totalBuyCost;        // 평가손익
        long seedMoney = 50_000_000L;
        double profitRate   = pct(estimatedAsset - seedMoney, seedMoney); // 수익률

        return new PortfolioSummaryResponseDto(
                profitRate,
                evalProfit,
                holdingsValue,
                seedMoney,
                available,
                estimatedAsset
        );
    }

    private double pct(long numerator, long denom) {
        if (denom == 0L) return 0.0;
        return Math.round((numerator * 10000.0 / denom)) / 100.0;
    }

    @Transactional
    public void deleteGame(Long userId) {
        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자: " + userId));

        if (gameRepository.findById(userId).isPresent()) {
            gameHoldingsRepository.deleteAllByUser(user);   // 보유종목
            gameChartsRepository.deleteAllByUserId(userId);  // 차트(턴 FK)
            turnsRepository.deleteAllByUser(user);          // 턴
            gameRepository.deleteById(userId);             // 게임
        }
    }

    /**
     * 사용자의 현재 턴에 해당하는 뉴스 목록을 조회합니다.
     * <p>
     * 1. 사용자의 가장 최근 턴 정보를 조회합니다.
     * 2. 해당 턴의 'groupId'를 사용해 관련된 모든 뉴스를 조회합니다.
     * 3. 각 뉴스가 유료인지 무료인지 판별하여 DTO로 변환합니다.
     * - 유료 뉴스: title, content 등 상세 정보 제외
     * - 무료 뉴스: 모든 정보 포함
     *
     * @param userId 사용자 ID
     * @return 변환된 뉴스 DTO 목록
     */
    public List<NewsResponseDto> getNewsForCurrentTurn(Long userId) {
        // 1. 사용자의 가장 최근 턴을 조회합니다.
        Optional<Turns> latestTurnOpt = turnsRepository.findTopByUser_UserIdOrderByTurnDateDesc(userId);
        if (latestTurnOpt.isEmpty()) {
            return List.of(); // 게임 진행 정보가 없으면 빈 목록 반환
        }
        Turns latestTurn = latestTurnOpt.get();
        Long groupId = latestTurn.getGroupId();
        LocalDate turnDate = latestTurn.getTurnDate();
        // 2. 해당 턴의 groupId로 모든 뉴스를 조회합니다.
        List<GameNews> newsList = gameNewsRepository.findAllByGroupId(groupId);

        // 3. 뉴스를 DTO로 변환합니다. 유료 여부에 따라 정보가 차등 제공됩니다.
        return newsList.stream()
                .map(news -> {
                    boolean isPaid = news.getPrice() != null && news.getPrice() > 0;
                    return NewsResponseDto.from(news, isPaid,turnDate, true);
                })
                .collect(Collectors.toList());
    }

    public List<NewsResponseDto> getNewsArchive(Long userId) {
        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + userId));

        // 1. 최신 10개 턴 조회 (내림차순)
        LocalDate endDate = turnsRepository.findLatestTurnDateByUserId(userId);
        if (endDate == null) {
            return List.of();
        }
        LocalDate startDate = endDate.minusDays(9);
        List<Turns> turns = turnsRepository.findByUserAndTurnDateBetweenOrderByTurnDateDesc(user, startDate, endDate);

        if (turns.isEmpty()) {
            return List.of();
        }

        // 2. 턴에서 groupId를 추출하여 관련된 모든 뉴스를 한 번에 조회
        List<Long> groupIds = turns.stream().map(Turns::getGroupId).distinct().toList();
        Map<Long, List<GameNews>> newsByGroupId = gameNewsRepository.findAllByGroupIdIn(groupIds)
                .stream()
                .collect(Collectors.groupingBy(GameNews::getGroupId));

        // 3. 최신 턴 정보 확인 (내림차순이므로 첫 번째 요소가 최신 턴)
        Turns latestTurn = turns.get(0);
        final Long purchasedNewsIdOnLatestTurn = latestTurn.getBuyNews() != null ? latestTurn.getBuyNews().getId() : -1L;

        List<NewsResponseDto> response = new ArrayList<>();

        // 4. 턴을 순회하며 DTO 생성 (이미 내림차순으로 정렬되어 있음)
        for (Turns turn : turns) {
            List<GameNews> newsForThisTurn = newsByGroupId.getOrDefault(turn.getGroupId(), List.of());
            LocalDate turnDate = turn.getTurnDate(); // 해당 턴의 날짜를 가져옴

            if (turn.equals(latestTurn)) {
                // 현재 턴: 무료 또는 구매한 뉴스만 상세 정보 포함
                for (GameNews news : newsForThisTurn) {
                    boolean isFree = news.getPrice() == null || news.getPrice() <= 0;
                    boolean isPurchased = news.getId().equals(purchasedNewsIdOnLatestTurn);
                    if (isFree || isPurchased) {
                        response.add(NewsResponseDto.from(news, false, turnDate,true)); // 날짜 정보와 함께 DTO 생성
                    }
                }
            } else {
                // 과거 턴: 모든 뉴스 상세 정보 포함
                for (GameNews news : newsForThisTurn) {
                    response.add(NewsResponseDto.from(news, false, turnDate,false)); // 날짜 정보와 함께 DTO 생성
                }
            }
        }
        return response;
    }

    @Transactional
    public NewsResponseDto buyNews(Long userId, Long newsId) {
        // 1. 최신 턴 조회
        Turns latestTurn = turnsRepository.findTopByUser_UserIdOrderByTurnDateDesc(userId)
                .orElseThrow(() -> new IllegalStateException("게임 진행 정보가 없습니다."));

        // 2. 해당 턴에 이미 구매한 뉴스가 있는지 확인
        if (latestTurn.getBuyNews() != null) {
            throw new IllegalStateException("이미 이번 턴에 뉴스를 구매했습니다.");
        }

        // 3. 구매할 뉴스 정보 조회
        GameNews newsToBuy = gameNewsRepository.findById(newsId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 뉴스입니다."));

        // 4. 무료 뉴스인지 확인
        if (newsToBuy.getPrice() == null || newsToBuy.getPrice() <= 0) {
            throw new IllegalArgumentException("무료 뉴스는 구매할 수 없습니다.");
        }

        // 5. 사용자 게임 정보 및 현금 확인
        Games game = gameRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("게임 정보가 없습니다."));

        if (game.getWithholding() < newsToBuy.getPrice()) {
            throw new IllegalStateException("보유 현금이 부족합니다.");
        }

        // 6. 구매 처리
        game.updateWithholding(game.getWithholding() - newsToBuy.getPrice());
        latestTurn.setBuyNews(newsToBuy);

        // 7. 구매한 뉴스 정보 반환 (전체 내용 공개)
        return NewsResponseDto.from(newsToBuy, false, latestTurn.getTurnDate(),true);
    }

    public LocalDate checkGameExists(Long userId) {
        return turnsRepository.findLatestTurnDateByUserId(userId);
    }

    @Transactional(readOnly = true)
    public NewsDetailResponseDto getNewsDetails(Long userId, Long newsId) {
        // 1. 뉴스 정보 조회
        GameNews newsToView = gameNewsRepository.findById(newsId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 뉴스입니다."));

        // 2. 해당 뉴스가 속한 턴 정보 조회
        Turns newsTurn = turnsRepository.findByUser_UserIdAndGroupId(userId, newsToView.getGroupId())
                .orElseThrow(() -> new IllegalStateException("뉴스에 대한 접근 권한을 확인할 수 없습니다."));

        // 3. 사용자의 최신 턴 날짜 조회
        LocalDate latestTurnDate = turnsRepository.findLatestTurnDateByUserId(userId);

        // 4. 접근 권한 확인
        boolean hasAccess = false;
        boolean detail = false;
        if (newsTurn.getTurnDate().isBefore(latestTurnDate)) {
            // 과거 턴의 뉴스는 항상 접근 가능
            hasAccess = true;
            detail = true;
        } else if (newsTurn.getTurnDate().equals(latestTurnDate)) {
            // 현재 턴의 뉴스는 무료이거나 구매한 경우 접근 가능
            boolean isFree = newsToView.getPrice() == null || newsToView.getPrice() <= 0;
            boolean isPurchased = newsTurn.getBuyNews() != null && newsTurn.getBuyNews().getId().equals(newsId);
            if (isFree || isPurchased) {
                hasAccess = true;
                detail = false;
            }
        }

        if (!hasAccess) {
            throw new IllegalStateException("이 뉴스에 대한 접근 권한이 없습니다. 먼저 구매해야 할 수 있습니다.");
        }

        // 5. DTO로 변환하여 반환
        return NewsDetailResponseDto.from(newsToView, detail);
    }
}
