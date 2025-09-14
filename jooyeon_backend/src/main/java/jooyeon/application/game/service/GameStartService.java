package jooyeon.application.game.service;

import jooyeon.application.game.dto.fastapi.DayBarDto;
import jooyeon.application.game.dto.fastapi.FastApiStartDto;
import jooyeon.application.game.dto.fastapi.StockSeriesDto;
import jooyeon.application.game.entity.Games;
import jooyeon.application.game.entity.Turns;
import jooyeon.application.game.repository.*;
import jooyeon.application.game.service.payload.GamePayloadFactory;
import jooyeon.application.user.entity.Users;
import jooyeon.application.user.repository.UserRepository;
import jooyeon.common.external.fastapi.FastApiClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class GameStartService {

    private static final int DAYS = 10;
    private static final int finishedDays = 10;
    private static final long seedMoney = 50_000_000;

    private final GameNewsRepository gameNewsRepository;
    private final TurnsRepository turnsRepository;
    private final GameChartsRepository gameChartRepository;
    private final GameRepository gamesRepository;
    private final GameHoldingsRepository gameHoldingsRepository;
    private final GamePayloadFactory payloadFactory;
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

        // 1) 뉴스 그룹 10개 랜덤 뽑기
        List<Long> groups = new ArrayList<>(gameNewsRepository.findAllDistinctGroupIds());
        if (groups.size() < DAYS) throw new IllegalStateException("뉴스 그룹 부족");
        Collections.shuffle(groups);
        groups = groups.subList(0, DAYS);

        // 2) 기간 계산 (오늘-9 ~ 오늘)
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(DAYS - 1);

        // 3) 새 게임 생성 (nowDate=startDate, finishedAt=startDate.plusDays(DAYS))
        gamesRepository.save(new Games(user, startDate, seedMoney, finishedDays));

        // 4) 턴 10개 생성
        for (int i = 0; i < DAYS; i++) {
            turnsRepository.save(Turns.builder()
                    .user(user)
                    .turnDate(startDate.plusDays(i))
                    .groupId(groups.get(i))
                    .build());
        }

        // 5) starter 테이블로 FastAPI 요청용 stock payload 구성 (22종목 × 10일)
        Map<String, StockSeriesDto> stockPayload = payloadFactory.buildStartPayloadFromStarter();

        // 6) FastAPI 호출 → 22종목 × 10일 OHLC 수신
        Map<String, List<DayBarDto>> respStockMap =
                fastApiClient.start(new FastApiStartDto(groups, stockPayload));
        if (respStockMap == null || respStockMap.isEmpty()) {
            throw new IllegalStateException("FastAPI 응답에 stock 데이터가 없습니다.");
        }

        // 7) 방금 만든 턴 10개 로드
        List<Turns> turns = turnsRepository.findByUserAndTurnDateBetweenOrderByTurnDateAsc(user, startDate, endDate);
        if (turns.size() != DAYS) throw new IllegalStateException("턴 생성 수 불일치");

        // 8) 각 종목의 10개 바 → 날짜순 턴에 매핑하여 차트 적재
        respStockMap.forEach((code, bars) -> {
            if (bars == null || bars.size() != DAYS) {
                throw new IllegalStateException("바 개수 불일치: " + code);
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
}
