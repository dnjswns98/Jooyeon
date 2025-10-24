package jooyeon.application.game.service;

import jooyeon.application.game.dto.response.*;
import jooyeon.application.game.entity.*;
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
public class GameNewsService {

    private final TurnsRepository turnsRepository;
    private final GameRepository gameRepository;
    private final GameNewsRepository gameNewsRepository;
    private final UserRepository userRepository;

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
