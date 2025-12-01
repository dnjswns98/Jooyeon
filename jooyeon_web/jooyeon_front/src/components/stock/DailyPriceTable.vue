<template>
  <div class="quotes-card">
    <div class="card-header">
      <div class="title-tabs">
        <h2 class="title">일별 • 실시간 시세</h2>
        <div class="tabs">
          <button 
            :class="{ active: activeTab === 'realtime' }" 
            @click="activeTab = 'realtime'">
            실시간
          </button>
          <button 
            :class="{ active: activeTab === 'daily' }" 
            @click="activeTab = 'daily'">
            일별
          </button>
        </div>
      </div>
      <div class="sort-options" v-if="activeTab === 'daily'">
        <select v-model="sortKey">
          <option value="date">최신순</option>
          <option value="high">고가순</option>
          <option value="low">저가순</option>
          <option value="close">종가순</option>
        </select>
      </div>
    </div>

    <!-- 실시간 탭 -->
    <div v-if="activeTab === 'realtime'" class="table-container">
      <table>
        <thead>
          <tr>
            <th>체결가</th>
            <th>체결량 (주)</th>
            <th>등락률</th>
            <th>거래량 (주)</th>
            <th>시간</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="trade in visibleTrades" :key="trade.id">
            <td>{{ formatCurrency(trade.price) }}</td>
            <td :class="getVolumeClass(trade.side)">{{ formatNumber(trade.volume) }}</td>
            <td :class="getChangeClass(trade.changePercent)">{{ trade.changePercent }}%</td>
            <td>{{ formatNumber(trade.totalVolume) }}</td>
            <td>{{ trade.time }}</td>
          </tr>
          <tr v-if="props.realtimeTrades.length === 0">
            <td colspan="5" style="text-align: center; color: #868e96; padding: 20px;">
              실시간 체결 내역을 기다리는 중...
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 일별 탭 -->
    <div v-else class="table-container">
      <table>
        <thead>
          <tr>
            <th>일자</th>
            <th>종가</th>
            <th>등락률</th>
            <th>거래량</th>
            <th>거래대금</th>
            <th>시가</th>
            <th>고가</th>
            <th>저가</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="quote in sortedData" :key="quote.date">
            <td>{{ quote.date }}</td>
            <td>{{ formatCurrency(quote.close) }}</td>
            <td :class="getChangeClass(quote.change)">{{ quote.change.toFixed(2) }}%</td>
            <td>{{ formatNumber(quote.volume) }}</td>
            <td>{{ quote.value }}</td>
            <td>{{ formatCurrency(quote.open) }}</td>
            <td>{{ formatCurrency(quote.high) }}</td>
            <td>{{ formatCurrency(quote.low) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue';

// Props
const props = defineProps({
  symbol: {
    type: String,
    required: true
  },
  realtimeTrades: {
    type: Array,
    default: () => []
  }
});

const activeTab = ref('realtime');
const sortKey = ref('date');

// 가상 스크롤링을 위한 computed (성능 최적화)
const visibleTrades = computed(() => {
  // 최대 50개만 DOM에 렌더링 (성능 향상)
  return props.realtimeTrades.slice(0, 50);
});

// 일별 데이터
const dailyData = ref([
  { date: '09.22', close: 83800, change: +5.14, volume: 28863083, value: '2.4조원', open: 79900, high: 84000, low: 79900 },
  { date: '09.19', close: 79900, change: -0.74, volume: 31825156, value: '2.6조원', open: 80800, high: 81800, low: 79600 },
  { date: '09.18', close: 80600, change: +3.06, volume: 38295501, value: '3.1조원', open: 78400, high: 80600, low: 78300 },
  { date: '09.17', close: 78400, change: -1.25, volume: 33470054, value: '2.6조원', open: 79600, high: 79700, low: 77100 },
  { date: '09.16', close: 79600, change: +4.05, volume: 41433781, value: '3.2조원', open: 76300, high: 79600, low: 76300 },
  { date: '09.15', close: 76300, change: +1.19, volume: 30964276, value: '2.4조원', open: 75400, high: 77600, low: 75300 },
  { date: '09.12', close: 75300, change: +2.58, volume: 41419954, value: '3.1조원', open: 73400, high: 75600, low: 73100 },
]);

// 정렬 로직
const sortedData = computed(() => {
  const data = [...dailyData.value];
  if (sortKey.value !== 'date') {
    data.sort((a, b) => b[sortKey.value] - a[sortKey.value]);
  }
  return data;
});

// 헬퍼 함수
const formatNumber = (num) => num.toLocaleString('ko-KR');
const formatCurrency = (num) => `${formatNumber(num)}원`;
const getChangeClass = (change) => {
  const numChange = typeof change === 'string' ? parseFloat(change.replace(/[+%]/g, '')) : change;
  if (numChange > 0) return 'positive';
  if (numChange < 0) return 'negative';
  return '';
};
const getVolumeClass = (side) => {
  // 매수(buy) = 빨강(positive), 매도(sell) = 파랑(negative)
  return side === 'buy' ? 'positive' : 'negative';
};
</script>

<style scoped>
.quotes-card {
  background-color: #fff;
  border-radius: 12px;
  border: 1px solid #e9ecef;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
  padding: 16px;
  display: flex;
  flex-direction: column;
  height: 220px;
  flex-shrink: 0;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.title-tabs {
  display: flex;
  align-items: center;
  gap: 20px;
}

.title {
  font-size: 18px;
  font-weight: 600;
  margin: 0;
}

.tabs button {
  background: none;
  border: none;
  font-size: 16px;
  color: #868e96;
  padding: 8px 4px;
  cursor: pointer;
  font-weight: 500;
}

.tabs button.active {
  color: #4c6ef5;
  border-bottom: 2px solid #4c6ef5;
  font-weight: 600;
}

.sort-options select {
  border: 1px solid #dee2e6;
  border-radius: 6px;
  padding: 6px 10px;
  font-size: 14px;
}

.table-container {
  width: 100%;
  flex: 1;
  overflow-y: auto; /* 세로 스크롤 활성화 */
  border: 1px solid #e9ecef;
  border-radius: 8px;
  /* 성능 최적화 */
  will-change: scroll-position;
  transform: translateZ(0); /* 하드웨어 가속 */
  -webkit-overflow-scrolling: touch; /* iOS 스크롤 최적화 */
}

table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

th, td {
  padding: 12px 8px;
  text-align: right;
  vertical-align: middle;
}

th {
  background-color: #f8f9fa;
  font-weight: 600;
  color: #495057;
  border-bottom: 1px solid #dee2e6;
  position: sticky;
  top: 0;
  z-index: 10;
}

tbody tr {
  border-bottom: 1px solid #f1f3f5;
  /* 렌더링 최적화 */
  contain: layout style;
}

td:first-child {
  text-align: left;
  color: #495057;
}

.positive {
  color: #d93025;
}

.negative {
  color: #1a73e8;
}
</style>