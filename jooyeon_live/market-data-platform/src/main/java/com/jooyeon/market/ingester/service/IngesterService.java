package com.jooyeon.market.ingester.service;

import com.jooyeon.market.ingester.*;
import com.jooyeon.market.config.AppProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

@Service
public class IngesterService {

    @Autowired
    private AppProperties appProperties;
    
    @Autowired
    private KafkaProducer<String, byte[]> kafkaProducer;
    
    private final ObjectMapper mapper = new ObjectMapper();

    public void startIngestion() throws Exception {
        // Spring Boot Properties에서 설정값 가져오기
        String kafkaBootstrap = appProperties.kafka().bootstrap();
        String tradesTopic = appProperties.kafka().topic().trades();
        String quotesTopic = appProperties.kafka().topic().quotes();
        String kisBaseUrl = appProperties.kis().baseUrl();
        String kisWsUrl = appProperties.kis().wsUrl();
        String dbBaseUrl = appProperties.db().baseUrl();
        String dbWsUrl = appProperties.db().wsUrl();
        String kisKeysPath = appProperties.kis().keysPath();
        String dbKeysPath = appProperties.db().keysPath();
        int kisSlotsPerSess = appProperties.kis().slotsPerSession();
        int dbSlotsPerSess = appProperties.db().slotsPerSession();
        int fireEveryMs = appProperties.plan().intervalMs();
        boolean withQuotes = appProperties.plan().withQuotes();
        String kisSymbolsFile = appProperties.kis().symbolsFile();
        String dbSymbolsFile = appProperties.db().symbolsFile();

        // 심볼 소스 (CSV)
        // List<String> kisSymbols = Util.loadSymbols(kisSymbolsFile);
        List<String> dbSymbols = Util.loadSymbols(dbSymbolsFile);

        // // ===== KIS keys & sessions =====
        // // 키 로드
        // List<com.jooyeon.market.MarketDataPlatformApplication.KisApiKey> kisKeys = mapper.readValue(Files.readAllBytes(Path.of(kisKeysPath)),
        //         new TypeReference<List<com.jooyeon.market.MarketDataPlatformApplication.KisApiKey>>(){});
        // // 세션 생성
        // var kisSessions = new ArrayList<KisSession>();
        // for (var k : kisKeys ) {
        //     // ✔ 체결/호가 토픽을 각각 넘김
        //     kisSessions.add(new KisSession(kafkaBootstrap, tradesTopic, quotesTopic, kisBaseUrl, kisWsUrl, k));
        // }

        // // 연결
        // kisSessions.forEach(KisSession::connect);

        // var planner = new KisFixedPlanner(kisSlotsPerSess, kisSessions.size(), withQuotes, kisSymbols);
        // var plan = planner.plan();

        // // ✅ 1회 적용(세션 내부는 diff라서 중복 적용도 안전)
        // for (int i = 0; i < kisSessions.size(); i++) {
        //     var target = plan.get(i);
        //     System.out.printf("[PLAN] session#%d assigns %d symbols (withQuotes=%s)%n",
        //             i, target.size(), withQuotes);
        //     kisSessions.get(i).applyPlan(target, withQuotes);
        // }

        // ===== Db keys & sessions =====
        List<com.jooyeon.market.MarketDataPlatformApplication.DbApiKey> dbKeys = mapper.readValue(
                Files.readAllBytes(Path.of(dbKeysPath)),
                new TypeReference<List<com.jooyeon.market.MarketDataPlatformApplication.DbApiKey>>() {}
        );

        var dbSessions = new ArrayList<DbSession>();
        int sessionIdCounter = 0;
        for (var k : dbKeys) {
            final Supplier<DbAuth.AccessToken> tokenSup = () -> DbAuth.getOrIssueToken(dbBaseUrl, k.appKey, k.appSecret);

            // 선택: 선발급 1회 (실패해도 앱은 진행)
            try { tokenSup.get(); }
            catch (DbAuth.RateLimitedException r) { System.err.println("[DB] token prefetch rate-limited; will retry later"); }
            catch (Exception e) { System.err.println("[DB] token prefetch failed: " + e.getMessage()); }

            // 같은 키로 여러 세션 만들면 같은 tokenSup 주입 (DB증권은 세션 2개에 각각 50종목)
            dbSessions.add(new DbSession(sessionIdCounter++, kafkaBootstrap, tradesTopic, quotesTopic, dbWsUrl, tokenSup));
            dbSessions.add(new DbSession(sessionIdCounter++, kafkaBootstrap, tradesTopic, quotesTopic, dbWsUrl, tokenSup));
        }

        // ★ 6TPM(분당 6) 보호: 연결 사이에 약간 간격
        for (int i = 0; i < dbSessions.size(); i++) {
            if (i > 0) try { Thread.sleep(250); } catch (InterruptedException ignored) {}
            dbSessions.get(i).connect();
        }

        var dbPlanner = new DbFixedPlanner(dbSlotsPerSess, dbSessions.size(), dbSymbols);
        var dbPlan = dbPlanner.plan();

        for (int i = 0; i < dbSessions.size(); i++) {
            var target = dbPlan.get(i);
            System.out.printf("[Db PLAN] session#%d assigns %d symbols (withQuotes=%s)%n",
                    i, target.size(), withQuotes);
            System.out.printf("[Db PLAN] session#%d 구독 종목 목록: %s%n", i, target);
            dbSessions.get(i).applyPlan(target, withQuotes);
        }
    }
}
