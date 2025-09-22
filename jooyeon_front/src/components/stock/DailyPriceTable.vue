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
      <div class="sort-options">
        <select v-model="sortKey">
          <option value="date">최신순</option>
          <option value="high">고가순</option>
          <option value="low">저가순</option>
          <option value="close">종가순</option>
        </select>
      </div>
    </div>

    <div class="table-container">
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

const activeTab = ref('realtime');
const sortKey = ref('date');

// 샘플 데이터
const dailyData = ref([
  { date: '08.27', close: 487936, change: -0.58, volume: 65519012, value: '32.2조원', open: 491202, high: 496017, low: 487308 },
  { date: '08.25', close: 479298, change: -0.03, volume: 86670327, value: '41.2조원', open: 472000, high: 487298, low: 467600 },
  { date: '08.24', close: 478500, change: +0.82, volume: 72000000, value: '34.8조원', open: 470000, high: 482000, low: 465000 },
  { date: '08.23', close: 471200, change: +0.64, volume: 68220421, value: '31.5조원', open: 472100, high: 476200, low: 468000 },
  { date: '08.22', close: 468900, change: -1.12, volume: 75100000, value: '35.0조원', open: 475000, high: 478000, low: 465500 },
]);

// 정렬 로직
const sortedData = computed(() => {
  const data = [...dailyData.value];
  if (sortKey.value !== 'date') {
    data.sort((a, b) => b[sortKey.value] - a[sortKey.value]);
  }
  // 'date'는 기본이 최신순이므로 별도 정렬 불필요
  return data;
});

// 헬퍼 함수
const formatNumber = (num) => num.toLocaleString('ko-KR');
const formatCurrency = (num) => `${formatNumber(num)}원`;
const getChangeClass = (change) => {
  if (change > 0) return 'positive';
  if (change < 0) return 'negative';
  return '';
};
</script>

<style scoped>
.quotes-card {
  background-color: #fff;
  border-radius: 12px;
  border: 1px solid #e9ecef;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
  padding: 20px;
  margin: 20px 0px auto;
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
  display: none; /* 이미지에는 헤더가 없으므로 숨김. 필요시 display: table-cell; 로 변경 */
}

tbody tr {
  border-bottom: 1px solid #f1f3f5;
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