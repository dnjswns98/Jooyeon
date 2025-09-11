package jooyeon.application.game.service;

import jooyeon.application.game.dto.start.DayBarDto;
import jooyeon.application.game.dto.start.FastApiStartDto;
import jooyeon.application.game.dto.start.StockSeriesDto;
import jooyeon.application.game.entity.GameStocksStarter;
import jooyeon.application.game.entity.Games;
import jooyeon.application.game.entity.Turns;
import jooyeon.application.game.repository.*;
import jooyeon.application.user.entity.Users;
import jooyeon.application.user.repository.UserRepository;
import jooyeon.common.external.fastapi.FastApiClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
public class GameStartService {

    private static final int DAYS = 10;
    private static final int finishedDays = 10;

    private final GameNewsRepository gameNewsRepository;
    private final TurnsRepository turnsRepository;
    private final GameChartsRepository gameChartRepository;
    private final GameRepository gamesRepository;
    private final GameHoldingsRepository gameHoldingsRepository;
    private final GameStockStarterRepository gameStockStarterRepository;
    private final UserRepository usersRepository;
    private final FastApiClient fastApiClient;

    /**
     * 게임 시작:
     * - 기존 게임이 있는 경우에만 유저 데이터 전체 제거(보유종목 → 차트 → 턴 → 게임 순)
     * - 뉴스 그룹 10개를 랜덤 선정 (과거 사용 그룹 제외 로직 없음)
     * - 오늘-9 ~ 오늘 턴 10개 생성
     * - FastAPI에서 받은 22종목×10일 OHLC를 턴별로 game_charts에 적재
     * - 반환: FastAPI 응답 그대로
     */
    @Transactional
    public Map<String, List<DayBarDto>> start(Long userId) {
        Users user = usersRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자: " + userId));

        // 0) 기존 게임이 있으면 전체 정리 (보유종목 → 차트 → 턴 → 게임)
        if (gamesRepository.findById(userId).isPresent()) {
            gameHoldingsRepository.deleteAllByUser(user);   // 보유종목
            gameChartRepository.deleteAllByUserId(userId);  // 차트(턴 FK)
            turnsRepository.deleteAllByUser(user);          // 턴
            gamesRepository.deleteById(userId);             // 게임
            gamesRepository.flush();
        }

        // 1) 모든 뉴스 그룹에서 10개 랜덤 선택 (과거 사용 그룹 제외 안 함)
        List<Long> pool = new ArrayList<>(gameNewsRepository.findAllDistinctGroupIds());
        if (pool.isEmpty()) {
            throw new IllegalStateException("뉴스 그룹이 없습니다.");
        }
        if (pool.size() < DAYS) {
            throw new IllegalStateException("사용 가능한 그룹 부족. 필요:" + DAYS + ", 보유:" + pool.size());
        }
        Collections.shuffle(pool);
        List<Long> selected = pool.subList(0, DAYS); // 중복X

        // 2) 기간 계산 (오늘-9 ~ 오늘)
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(DAYS - 1);

        // 3) 새 게임 생성 (nowDate=startDate, finishedAt=startDate.plusDays(DAYS))
        gamesRepository.save(new Games(user, startDate, 50_000_000L, finishedDays));

        // 4) 턴 10개 생성 (날짜 오름차순, groupId 매핑)
        List<LocalDate> dates = IntStream.range(0, DAYS)
                .mapToObj(i -> startDate.plusDays(i))
                .toList();

        for (int i = 0; i < DAYS; i++) {
            LocalDate d = dates.get(i);
            Long groupId = selected.get(i);

            if (!turnsRepository.existsByUserAndTurnDate(user, d)) {
                turnsRepository.save(
                        Turns.builder()
                                .user(user)
                                .turnDate(d)
                                .groupId(groupId)
                                .build()            // buyNews는 start 시 null
                );
            }
        }

        // 5) starter 테이블로 FastAPI 요청용 stock payload 구성 (22종목 × 10일)
        Map<String, StockSeriesDto> stockPayload = buildStockPayloadFromStarter();

        // 6) FastAPI 호출 → 22종목 × 10일 OHLC 수신
        Map<String, List<DayBarDto>> respStockMap =
                fastApiClient.start(new FastApiStartDto(selected, stockPayload));

        if (respStockMap == null || respStockMap.isEmpty()) {
            throw new IllegalStateException("FastAPI 응답에 stock 데이터가 없습니다.");
        }

        // 7) 방금 만든 턴 10개 로드(오름차순, turn_id 확보)
        List<Turns> turns = turnsRepository.findByUserAndTurnDateBetweenOrderByTurnDateAsc(user, startDate, endDate);
        if (turns.size() != DAYS) {
            throw new IllegalStateException("턴 생성 수가 10이 아닙니다. size=" + turns.size());
        }

        // 8) 각 종목의 10개 바 → 날짜순 턴에 매핑하여 차트 적재
        respStockMap.forEach((code, bars) -> {
            if (bars == null || bars.size() != DAYS) {
                throw new IllegalStateException("종목 " + code + " 의 바 개수 != " + DAYS);
            }
            for (int i = 0; i < DAYS; i++) {
                DayBarDto b = bars.get(i);
                Long turnId = turns.get(i).getTurnId(); // i=0 → startDate(오늘-9)
                gameChartRepository.insert(
                        turnId, code,
                        b.open(), b.close(), b.high(), b.low()
                );
            }
        });

        return respStockMap;
    }

    /**
     * starter 테이블의 모든 레코드를 종목/턴 오름차순으로 읽어
     * 종목별 10개 DayBarDto 리스트로 묶어 StockSeriesDto 맵을 만든다.
     * + sector(String) payload 구성
     */
    private Map<String, StockSeriesDto> buildStockPayloadFromStarter() {
        List<GameStocksStarter> rows = gameStockStarterRepository.findAllWithStockOrderByCodeAndTurn();

        Map<String, String> sectorByCode = new LinkedHashMap<>();
        Map<String, List<DayBarDto>> barsByCode = new LinkedHashMap<>();

        for (var s : rows) {
            String code = s.getStock().getStockCode();
            String sector = s.getStock().getSector().name(); // enum → string

            sectorByCode.putIfAbsent(code, sector);

            barsByCode.computeIfAbsent(code, k -> new ArrayList<>(finishedDays))
                    .add(new DayBarDto(s.getOpen(), s.getClose(), s.getHigh(), s.getLow()));
        }

        Map<String, StockSeriesDto> stock = new LinkedHashMap<>();
        barsByCode.forEach((code, bars) -> {
            if (bars.size() != DAYS) {
                throw new IllegalStateException("starter 데이터가 10개가 아님: " + code + " size=" + bars.size());
            }
            stock.put(code, new StockSeriesDto(sectorByCode.get(code), bars));
        });

        return stock;
    }
}
