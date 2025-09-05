<script setup>
import { ref } from 'vue';

// '실시간 주가', '내 보유 주식' 탭의 활성 상태를 관리합니다.
const activeTab = ref('realtime'); // 'realtime' 또는 'owned'

// 표시할 주식 데이터 예시입니다.
const stocks = ref([
  { id: '005930', name: '삼성전자', price: 71200, change: 2.8 },
  { id: '000660', name: 'SK하이닉스', price: 92300, change: 3.7 },
  { id: '035420', name: 'NAVER', price: 178500, change: -3.5 },
  { id: '035720', name: '카카오', price: 45600, change: 1.2 },
]);

// 숫자를 통화 형식(예: 71,200)으로 변환하는 함수입니다.
const formatPrice = (price) => {
  return price.toLocaleString();
};
</script>

<template>
  <div class="stock-list-container">
    <div class="tabs">
      <button 
        :class="{ active: activeTab === 'realtime' }" 
        @click="activeTab = 'realtime'"
      >
        실시간 주가
      </button>
      <button 
        :class="{ active: activeTab === 'owned' }" 
        @click="activeTab = 'owned'"
      >
        내 보유 주식
      </button>
    </div>

    <div class="search-bar">
      <svg class="search-icon" xmlns="http://www.w.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
        <circle cx="11" cy="11" r="8"></circle>
        <line x1="21" y1="21" x2="16.65" y2="16.65"></line>
      </svg>
      <input type="text" placeholder="종목을 검색하세요">
    </div>

    <ul class="stock-list">
      <li v-for="stock in stocks" :key="stock.id" class="stock-item">
        <div class="stock-info">
          <span class="stock-name">{{ stock.name }}</span>
          <span class="stock-id">{{ stock.id }}</span>
        </div>
        <div class="stock-price-info">
          <span class="price">{{ formatPrice(stock.price) }}원</span>
          <span :class="['change', stock.change >= 0 ? 'positive' : 'negative']">
            {{ stock.change > 0 ? '+' : '' }}{{ stock.change.toFixed(1) }}%
          </span>
        </div>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.stock-list-container {
  width: 100%;
  max-width: 380px; 
  background-color: #FFFFFF;
  border: 1px solid #E4E5E7;
  border-radius: 12px;
  padding: 16px;
  font-family: "Noto Sans KR", sans-serif;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
  box-sizing: border-box;
  height: 100%; /* 부모로부터 높이를 100% 받음 */
  display: flex;
  flex-direction: column;
}

/* 탭 스타일 */
.tabs {
  display: flex;
  background-color: #F7F8FA;
  border-radius: 8px;
  padding: 4px;
  margin-bottom: 16px;
}

.tabs button {
  flex: 1;
  padding: 10px;
  border: none;
  background-color: transparent;
  color: #5E6165;
  font-size: 14px;
  font-weight: 500;
  border-radius: 6px;
  cursor: pointer;
  transition: background-color 0.2s, color 0.2s, box-shadow 0.2s;
}

.tabs button.active {
  background-color: #FFFFFF;
  color: #242930;
  font-weight: 700;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
}

.search-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  background-color: #F7F8FA;
  border-radius: 8px;
  margin-bottom: 16px;
}

.search-icon {
  color: #8C9199;
}

.search-bar input {
  flex: 1;
  border: none;
  background-color: transparent;
  outline: none;
  font-size: 14px;
  color: #242930;
}

.search-bar input::placeholder {
  color: #8C9199;
}

.stock-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
  flex-grow: 1; 
  overflow-y: auto; 
}

.stock-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 0;
}

.stock-info {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.stock-name {
  font-size: 16px;
  font-weight: 700;
  color: #242930;
}

.stock-id {
  font-size: 13px;
  color: #8C9199;
}

.stock-price-info {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
}

.price {
  font-size: 16px;
  font-weight: 700;
  color: #242930;
}

.change {
  font-size: 13px;
  font-weight: 500;
}

.change.positive {
  color: #D64545; /* 상승 (빨간색) */
}

.change.negative {
  color: #4575D6; /* 하락 (파란색) */
}
</style>