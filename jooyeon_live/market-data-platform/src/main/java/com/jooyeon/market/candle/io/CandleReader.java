package com.jooyeon.market.candle.io;

import com.jooyeon.market.candle.dto.CandleDto;
import java.util.List;
import java.util.function.Consumer;

public interface CandleReader {
    // 제한된 개수(배치) 로딩
    List<CandleDto> load(String symbol, String tf,
                         long fromInclusive, long untilExclusive,
                         int limit,
                         boolean includePartial);

    // 대용량 전체 스캔 → Consumer로 스트리밍 전달(NDJSON용)
    void scan(String symbol, String tf,
              long fromInclusive, long untilExclusive,
              boolean includePartial,
              Consumer<CandleDto> sink);
}
