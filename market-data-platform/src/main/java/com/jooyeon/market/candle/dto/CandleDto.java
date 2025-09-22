package com.jooyeon.market.candle.dto;

public record CandleDto(
        String symbol,
        String timeframe,
        long open, long high, long low, long close,
        long volume,
        long windowStart, long windowEnd,
        boolean isFinal,
        long wm
) {}
