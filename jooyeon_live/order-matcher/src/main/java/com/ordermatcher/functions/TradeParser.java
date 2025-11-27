package com.ordermatcher.functions;

import com.ordermatcher.model.Trade;
import com.ordermatcher.proto.TradeProtos;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.flink.api.common.functions.MapFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.google.protobuf.InvalidProtocolBufferException;

public class TradeParser implements MapFunction<byte[], Trade> {
    private static final Logger LOG = LoggerFactory.getLogger(TradeParser.class);

    @Override
    public Trade map(byte[] bytes) throws Exception {
        if (bytes == null || bytes.length == 0) {
            return null;
        }

        try {
            // 일단 기존 TradeMessage로 파싱 시도
            TradeProtos.TradeMessage protoMessage = TradeProtos.TradeMessage.parseFrom(bytes);
            
            // UnknownFields에서 실제 Trade 데이터 추출
            String unknownFields = protoMessage.getUnknownFields().toString();
            
            // 정규식으로 필요한 값들 추출
            Trade trade = new Trade();
            
            // Symbol 추출 (KIS + H0UNCNT0)
            trade.symbol = extractSymbol(unknownFields);
            if ("UNKNOWN".equals(trade.symbol)) {
                return null;
            }

            // Field 10 안의 실제 데이터 추출
            trade.ts = extractLong(unknownFields, "2: (\\d+)");        // timestamp
            trade.price = extractLong(unknownFields, "3: (\\d+)");     // price  
            trade.volume = extractLong(unknownFields, "4: (\\d+)");    // volume
            trade.side = extractString(unknownFields, "5: \"([BS])\""); // side
            trade.changePercent = extractString(unknownFields, "6: \"([^\"]+)\""); // changePercent
            trade.change = extractLong(unknownFields, "7: (\\d+)");    // change
            
            if (trade.isValidTrade()) {
                // 추가 상세 출력
                LOG.info("=== TRADE 정보임 ===");
                LOG.info("Trade Object: {}", trade.toString());
                return trade;
            }
            
            return null;
            
        } catch (Exception e) {
            LOG.error("Failed to parse", e);
            return null;
        }
    }

    private String extractSymbol(String unknownFields) {
        try {
            // 1차: 정확한 위치의 6자리 종목코드 (0으로 시작하는 것들)
            Pattern pattern1 = Pattern.compile("1: \"(0[0-9]{5})\"");
            Matcher matcher1 = pattern1.matcher(unknownFields);
            if (matcher1.find()) {
                return matcher1.group(1);
            }
            
            // 2차: 일반적인 6자리 종목코드 (하지만 타임스탬프 제외)
            Pattern pattern2 = Pattern.compile("1: \"([0-9]{6})\"");
            Matcher matcher2 = pattern2.matcher(unknownFields);
            if (matcher2.find()) {
                String candidate = matcher2.group(1);
                // 175859 같은 타임스탬프 일부는 제외
                if (!candidate.startsWith("175")) {
                    return candidate;
                }
            }
            
            // LOG.warn("No valid stock symbol found");
            
        } catch (Exception e) {
            LOG.warn("Failed to extract symbol", e);
        }
        return "UNKNOWN";
    }

    private Long extractLong(String text, String regex) {
        try {
            Pattern pattern = Pattern.compile(regex);
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                return Long.parseLong(matcher.group(1));
            }
        } catch (Exception e) {
            LOG.debug("Failed to extract long with regex: {}", regex);
        }
        return 0L;
    }

    private String extractString(String text, String regex) {
        try {
            Pattern pattern = Pattern.compile(regex);
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                return matcher.group(1);
            }
        } catch (Exception e) {
            LOG.debug("Failed to extract string with regex: {}", regex);
        }
        return "";
    }
}