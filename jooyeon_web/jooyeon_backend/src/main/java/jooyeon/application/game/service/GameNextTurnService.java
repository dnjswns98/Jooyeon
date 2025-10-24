package jooyeon.application.game.service;

import jooyeon.application.game.dto.fastapi.*;
import jooyeon.application.game.dto.response.NextTurnResponseDto;
import jooyeon.application.game.entity.Games;
import jooyeon.application.game.entity.Turns;
import jooyeon.application.game.repository.*;
import jooyeon.application.game.service.payload.GamePayloadFactory;
import jooyeon.application.user.repository.UserRepository;
import jooyeon.common.external.fastapi.FastApiClient;
import jooyeon.application.user.entity.Users;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class GameNextTurnService {

    private final GameRepository gameRepo;
    private final TurnsRepository turnsRepo;
    private final GameNewsRepository newsRepo;
    private final GameChartsRepository chartsRepo;
    private final GamePayloadFactory payloadFactory;
    private final UserRepository userRepo;
    private final FastApiClient fastApi;

    private final GameService gameService;

    /**
     * 다음 턴:
     *  - 마지막 턴 +1 생성
     *  - 동시에 마지막 턴 -9 제거(10일 창 유지) → 차트/턴 모두
     *  - 사용하지 않은 groupId 선택
     *  - /ai/predict 호출(마지막 턴 -9 ~ 마지막 턴 OHLC 10일 + 새 groupId 1개)
     *  - 응답(종목당 하루치) 신규 턴 차트 적재
     *  - 응답 DTO: turnDate, groupId
     */
    @Transactional
    public NextTurnResponseDto next(Long uid) {
        Users user = userRepo.findById(uid)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + uid));

        Games game = gameRepo.findById(uid)
                .orElseThrow(() -> new IllegalStateException("진행 중 게임 없음"));

        LocalDate last = turnsRepo.findLatestTurnDateByUserId(uid);
        if (last == null) throw new IllegalStateException("기존 턴 없음");

        LocalDate next = last.plusDays(1);
        LocalDate drop = last.minusDays(9);
        LocalDate rangeStart = drop;
        LocalDate rangeEnd   = last;

        LocalDate finishedAt = game.getFinishedAt();

        // last >= finishedAt 이면 종료
        if (finishedAt != null && !last.isBefore(finishedAt)) {
            gameService.deleteGame(uid);

            return new NextTurnResponseDto(null, null);
        }

        // 1) 미사용 groupId 선택
        List<Long> all = new ArrayList<>(newsRepo.findAllDistinctGroupIds());
        Set<Long> used = new HashSet<>(turnsRepo.findUsedGroupIdByUser(user));
        all.removeIf(used::contains);
        if (all.isEmpty()) throw new IllegalStateException("사용 가능한 뉴스 그룹이 없습니다.");
        Collections.shuffle(all);
        Long groupId = all.get(0);

        // 2) 새 턴 생성 (buyNews=null)
        Turns newTurn = turnsRepo.save(
                Turns.builder().user(user).turnDate(next).groupId(groupId).build()
        );

        // 3) predict 요청 바디(10일치 주식 ohlc+ groupId)
        Map<String, StockSeriesDto> stockSeries =
                payloadFactory.buildPredictPayloadForRange(user, rangeStart, rangeEnd);
        var req = new FastApiPredictDto(groupId, stockSeries);

        // 4) FastAPI 호출 & 신규 턴에 적재 (응답: { code: [1 bar] })
        var resp = fastApi.predict(req);
        resp.forEach((code, bars) -> {
            if (bars == null || bars.isEmpty()) return;
            DayBarDto b = bars.get(0);
            chartsRepo.insert(newTurn.getTurnId(), code, b.open(), b.close(), b.high(), b.low());
        });

        // 5) 맨 앞 날짜의 차트 → 턴 순서로 삭제
//        chartsRepo.deleteByUserIdAndDate(uid, drop);
//        turnsRepo.deleteByUserAndDate(user, drop);

        // 6) 게임 nowDate +1
        game.nextDay();

        // 7) 응답: 새 턴 날짜 + 선택된 그룹
        return new NextTurnResponseDto(next, game.getFinishedAt());
    }
}
