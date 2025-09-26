<template>
  <div class="order-book-card">
    <div class="card-header">
      <h2>호가</h2>
      <button class="quick-order-btn">빠른 주문</button>
    </div>

    <div v-if="isLoggedIn && data" class="card-body">
      <div class="main-grid">
        <div class="trades-info">
          <div class="trade-intensity">
            <label>체결강도</label>
            <span class="value positive">{{ data.tradingIntensity }}</span>
          </div>
          <div class="recent-trades">
            <div v-for="(trade, i) in data.recentTrades" :key="i" class="trade-row" :class="trade.type">
              <span class="price">{{ formatNumber(trade.price) }}</span>
              <span class="volume">{{ formatNumber(trade.volume) }}</span>
            </div>
          </div>
        </div>

        <div class="order-book">
          <!-- 디버그 정보 -->
          <div v-if="currentTradePrice" style="font-size: 10px; color: #999; padding: 4px; border-bottom: 1px solid #eee;">
            Trade 현재가: {{ formatNumber(currentTradePrice) }}
          </div>
          
          <div
            v-for="ask in reversedAsks"
            :key="ask.price"
            class="order-row ask"
            :class="{ 'current-price': isCurrentPrice(ask.price) }"
          >
            <div class="volume-bar" :style="{ width: `${(ask.volume / maxVolume) * 100}%` }"></div>
            <span class="price-col">
              <span class="price">{{ formatNumber(ask.price) }}</span>
              <span class="change">{{ ask.changePercent.toFixed(2) }}%</span>
            </span>
            <span class="volume-col">{{ formatNumber(ask.volume) }}</span>
          </div>

          <div v-for="bid in data.bids" :key="bid.price" class="order-row bid" :class="{ 'current-price': isCurrentPrice(bid.price) }">
            <div class="volume-bar" :style="{ width: `${(bid.volume / maxVolume) * 100}%` }"></div>
             <span class="price-col">
              <span class="price">{{ formatNumber(bid.price) }}</span>
              <span class="change">{{ bid.changePercent.toFixed(2) }}%</span>
            </span>
            <span class="volume-col">{{ formatNumber(bid.volume) }}</span>
          </div>
        </div>

        <div class="daily-stats">
          <div class="stat-row">
            <span>시작</span><span class="value">{{ formatNumber(data.dailyStats.start) }}</span>
          </div>
          <div class="stat-row">
            <span>최고</span><span class="value positive">{{ formatNumber(data.dailyStats.high) }}</span>
          </div>
          <div class="stat-row">
            <span>최저</span><span class="value negative">{{ formatNumber(data.dailyStats.low) }}</span>
          </div>
          <hr/>
          <div class="stat-row">
            <span>거래량</span><span class="value">{{ formatNumber(data.dailyStats.volume) }}</span>
          </div>
          <div class="stat-row">
            <span>어제보다</span><span class="value">{{ data.dailyStats.changeFromPrev.toFixed(2) }}%</span>
          </div>
        </div>
      </div>
       <div class="card-footer">
        <span>판매대기</span>
        <div class="total-volume-bar">
          <div class="ask-bar" :style="{ width: `${askRatio}%` }">
             <span class="volume-text">{{ formatNumber(data.totalAskVolume) }}</span>
          </div>
          <div class="bid-bar" :style="{ width: `${bidRatio}%` }">
             <span class="volume-text right">{{ formatNumber(data.totalBidVolume) }}</span>
          </div>
        </div>
        <span>구매대기</span>
      </div>
    </div>

    <div v-else class="card-body empty-state">
      <p>호가를 보려면<br>증권 계좌가 필요해요</p>
      <button class="create-account-btn">5분만에 만들기</button>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, watch } from 'vue';
import { getLatestOrderBook } from '@/api/stock/tickApi';

const props = defineProps({
  isLoggedIn: {
    type: Boolean,
    default: true,
  },
  data: {
    type: Object,
    default: () => {},
  },
  currentTradePrice: {
    type: Number,
    default: 0,
  },
  symbol: {
    type: String,
    required: false,
    default: '',
  }
});

// 숫자 포맷팅 함수
const formatNumber = (num) => num.toLocaleString('ko-KR');

// 매도 호가는 역순으로 표시되어야 하므로 뒤집어줍니다.
const reversedAsks = computed(() => {
  return props.data ? [...props.data.asks].reverse() : [];
});

// 매수/매도량 시각화 막대의 너비를 계산하기 위해 최대 거래량을 구합니다.
const maxVolume = computed(() => {
  if (!props.data) return 0;
  const allVolumes = [...props.data.asks.map(a => a.volume), ...props.data.bids.map(b => b.volume)];
  return Math.max(...allVolumes);
});

// 하단 총 잔량 비율을 계산합니다.
const totalVolume = computed(() => {
    if (!props.data) return 1;
    return props.data.totalAskVolume + props.data.totalBidVolume;
});
const askRatio = computed(() => {
    if (!props.data) return 50;
    return (props.data.totalAskVolume / totalVolume.value) * 100;
});
const bidRatio = computed(() => {
    if (!props.data) return 50;
    return (props.data.totalBidVolume / totalVolume.value) * 100;
});

// Trade의 현재가와 일치하는 호가인지 확인하는 함수
const isCurrentPrice = (price) => {
  if (!props.currentTradePrice || props.currentTradePrice <= 0) return false;
  return Math.abs(price - props.currentTradePrice) < 0.01; // 소수점 오차 고려
};

// 최신 OrderBook을 Redis에서 1회 초기 로드 (데이터가 없을 때만)
async function loadInitialOrderBook() {
  try {
    if (!props.symbol) return;
    if (props.data && props.data.asks && props.data.bids) return; // 이미 있음
    const res = await getLatestOrderBook(props.symbol);
    if (res?.status === 'success' && res.data) {
      // res.data는 Redis HSET의 문자열 맵 형태 → 표시용 구조로 변환은 부모에서 담당
      // 여기서는 이벤트로 부모에게 전달해 부모 상태를 업데이트하도록 함
      emit('initial-orderbook', { symbol: props.symbol, raw: res.data });
    }
  } catch (e) {
    // silent
  }
}

onMounted(loadInitialOrderBook);
watch(() => props.symbol, loadInitialOrderBook);

</script>

<style scoped>
/* 기본 카드 스타일 */
.order-book-card {
  background-color: #fff;
  border: 1px solid #e9ecef;
  border-radius: 16px;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
  color: #212529;
  font-size: 13px;
  flex:3;
}

/* 헤더 */
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid #f1f3f5;
}
.card-header h2 {
  margin: 0;
  font-size: 18px;
}
.quick-order-btn {
  background-color: #f1f3f5;
  border: none;
  border-radius: 8px;
  padding: 8px 12px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
}

/* 바디 */
.card-body { padding: 16px 12px; }
.main-grid { display: grid; grid-template-columns: 0.8fr 2fr 1fr; gap: 8px; }
.positive { color: #d93025; }
.negative { color: #1a73e8; }

/* 2-1. 체결 정보 */
.trades-info { font-size: 12px; }
.trade-intensity { margin-bottom: 10px; }
.trade-intensity .value { font-weight: bold; }
.recent-trades .trade-row { display: flex; justify-content: space-between; padding: 4px 0; }
.recent-trades .trade-row.ask { color: #1a73e8; }
.recent-trades .trade-row.bid { color: #d93025; }
.recent-trades .price { font-weight: 500; }

/* 2-2. 호가 */
.order-book { border-left: 1px solid #f1f3f5; border-right: 1px solid #f1f3f5; padding: 0 8px; }
.order-row { display: flex; justify-content: space-between; align-items: center; position: relative; height: 32px; }
.order-row .price-col { text-align: left; flex-grow: 1; padding: 0 8px; }
.order-row .volume-col { text-align: right; padding-right: 8px; }
.order-row .price { font-weight: 500; }
.order-row .change { display: block; font-size: 11px; color: #868e96; }
.volume-bar { position: absolute; top: 0; bottom: 0; right: 0; opacity: 0.15; z-index: 1; }
.order-row .price-col, .order-row .volume-col { position: relative; z-index: 2; }

.order-row.ask .price-col, .order-row.ask .change { color: #1a73e8; }
.order-row.bid .price-col, .order-row.bid .change { color: #d93025; }
.order-row.ask .volume-bar { background-color: #1a73e8; }
.order-row.bid .volume-bar { background-color: #d93025; }

/* 현재가 박스 스타일 (실시간으로 이동 가능) */
.order-row.current-price {
  border: 1px solid #495057 !important;
  border-radius: 8px;
  background-color: #f8f9fa !important;
  box-shadow: 0 2px 6px rgba(0,0,0,0.08);
  transform: scale(1.02);
}

/* 2-3. 당일 정보 */
.daily-stats { font-size: 12px; }
.stat-row { display: flex; justify-content: space-between; padding: 4px 0; }
.stat-row .value { font-weight: 500; }
.daily-stats hr { border: none; border-top: 1px solid #f1f3f5; margin: 4px 0; }

/* 2-4. 푸터 */
.card-footer { display: flex; align-items: center; justify-content: space-between; gap: 8px; font-size: 12px; color: #868e96; padding: 16px 4px 8px 4px; }
.total-volume-bar { flex-grow: 1; display: flex; height: 30px; border-radius: 4px; overflow: hidden; }
.ask-bar { background-color: rgba(26, 115, 232, 0.2); }
.bid-bar { background-color: rgba(217, 48, 37, 0.2); }
.volume-text { color: #212529; font-weight: 500; display: flex; height: 100%; align-items: center; padding: 0 8px; }
.volume-text.right { justify-content: flex-end; }


/* 3. 빈 상태 */
.empty-state { text-align: center; padding: 60px 20px; }
.empty-state p { font-size: 18px; line-height: 1.6; color: #495057; margin: 0 0 24px 0; }
.create-account-btn { background-color: #fff; border: 1px solid #ced4da; border-radius: 20px; padding: 12px 24px; font-size: 16px; font-weight: 500; cursor: pointer; }
</style>