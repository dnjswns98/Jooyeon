package com.jooyeon.market.chart.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jooyeon.market.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * DB증권 API 키 관리자
 * 향후 여러 개의 키를 로드 밸런싱으로 사용할 수 있도록 준비
 */
@Slf4j
@Component
public class DbKeyManager {
    
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    
    private List<Map<String, String>> keysList;
    private AtomicInteger currentKeyIndex = new AtomicInteger(0);
    
    public DbKeyManager(AppProperties appProperties) {
        this.appProperties = appProperties;
        this.objectMapper = new ObjectMapper();
    }
    
    @PostConstruct
    public void init() {
        loadKeys();
    }
    
    /**
     * DB증권 키 목록 로드
     */
    private void loadKeys() {
        try {
            String keysPath = appProperties.db().keysPath();
            
            // 배열 형태의 키 파일 읽기 [{"appKey": "...", "appSecret": "..."}, ...]
            keysList = objectMapper.readValue(
                Files.readString(Paths.get(keysPath)),
                new TypeReference<List<Map<String, String>>>() {});
            
            if (keysList.isEmpty()) {
                throw new RuntimeException("DB증권 키 정보가 없습니다: " + keysPath);
            }
            
            log.info("DB증권 키 로드 완료: 사용 가능한 키 개수={}", keysList.size());
            
            // 키 유효성 검증
            for (int i = 0; i < keysList.size(); i++) {
                Map<String, String> key = keysList.get(i);
                String appKey = key.get("appKey");
                String appSecret = key.get("appSecret");
                
                if (appKey == null || appSecret == null || appKey.trim().isEmpty() || appSecret.trim().isEmpty()) {
                    log.warn("유효하지 않은 키 발견: index={}", i);
                } else {
                    log.debug("유효한 키 확인: index={}, appKey={}***", i, appKey.substring(0, Math.min(appKey.length(), 8)));
                }
            }
            
        } catch (Exception e) {
            log.error("DB증권 키 로드 실패", e);
            throw new RuntimeException("DB증권 키 로드 실패", e);
        }
    }
    
    /**
     * 다음 사용 가능한 키를 반환 (라운드 로빈 방식)
     * 현재는 첫 번째 키만 사용하지만, 향후 로드 밸런싱 지원 예정
     */
    public String[] getNextKey() {
        if (keysList.isEmpty()) {
            throw new RuntimeException("사용 가능한 DB증권 키가 없습니다");
        }
        
        // 현재는 첫 번째 키만 사용
        // 향후 로드 밸런싱을 위해 아래 코드 준비:
        // int index = currentKeyIndex.getAndUpdate(i -> (i + 1) % keysList.size());
        int index = 0;
        
        Map<String, String> selectedKey = keysList.get(index);
        String appKey = selectedKey.get("appKey");
        String appSecret = selectedKey.get("appSecret");
        
        if (appKey == null || appSecret == null) {
            throw new RuntimeException("유효하지 않은 DB증권 키: index=" + index);
        }
        
        log.debug("키 선택: index={}, appKey={}***", index, appKey.substring(0, Math.min(appKey.length(), 8)));
        return new String[]{appKey, appSecret};
    }
    
    /**
     * 특정 인덱스의 키 반환
     */
    public String[] getKeyByIndex(int index) {
        if (index < 0 || index >= keysList.size()) {
            throw new IllegalArgumentException("잘못된 키 인덱스: " + index);
        }
        
        Map<String, String> selectedKey = keysList.get(index);
        String appKey = selectedKey.get("appKey");
        String appSecret = selectedKey.get("appSecret");
        
        return new String[]{appKey, appSecret};
    }
    
    /**
     * 사용 가능한 키 개수 반환
     */
    public int getKeyCount() {
        return keysList != null ? keysList.size() : 0;
    }
    
    /**
     * 키 목록 재로드
     */
    public void reloadKeys() {
        log.info("DB증권 키 목록 재로드 시작");
        loadKeys();
    }
}
