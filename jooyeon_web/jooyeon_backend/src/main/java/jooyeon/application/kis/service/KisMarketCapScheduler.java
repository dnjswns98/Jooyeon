package jooyeon.application.kis.service;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jooyeon.application.stock.entity.Stocks;
import jooyeon.application.stock.repository.StockRepository;

//import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class KisMarketCapScheduler {

    private final StockRepository repo;
    private final KisQuoteClient kis;

    @Value("${app.color}") String myColor;
    @Autowired StringRedisTemplate redis;

    /** 매일 01:00 Asia/Seoul */
    @Scheduled(cron = "0 0 1 * * *", zone = "Asia/Seoul")
    @Transactional
    public void updateAllMarketCapsNightly() {
        String active = redis.opsForValue().get("active:color");
        if (!myColor.equals(active)) {
            log.info("Skip scheduler on {} (active={})", myColor, active);
            return;
        }

        int updated = 0, skipped = 0, errors = 0;

        for (Stocks s : repo.findAll()) {
            try {
                Long cap = kis.getMarketCapHtsAvls(s.getStockCode());
                if (cap == null) {
                    skipped++;
                    log.debug("[KIS] skip {} (companyCode={}) : cap null", s.getStockCode(), s.getCompanyCode());
                    continue;
                }
                s.updateMarketCap(cap);   // <- 엔티티 메서드 필요
                repo.save(s);             // <- 명시 저장(확실히 UPDATE 나가게)
                updated++;
            } catch (Exception e) {
                errors++;
                log.error("[KIS] update failed for {} (companyCode={}): {}",
                          s.getStockCode(), s.getCompanyCode(), e.getMessage(), e);
            }
        }
        log.info("[KIS] market_cap update done: updated={}, skipped={}, errors={}", updated, skipped, errors);
    }

    /** 테스트용: 앞에서 N개 */
    @Transactional
    public int updateFirstN(int limit) {
        int cnt = 0, updated = 0, skipped = 0;
        for (Stocks s : repo.findAll()) {
            if (cnt++ >= limit) break;
            Long cap = kis.getMarketCapHtsAvls(s.getStockCode());
            if (cap == null) {
                skipped++;
                continue;
            }
            s.updateMarketCap(cap);
            repo.save(s);
            updated++;
        }
        log.info("[KIS][TEST] updated={}, skipped={}", updated, skipped);
        return updated;
    }
}