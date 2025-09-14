<script setup>
import { ref, watch, onMounted, computed } from 'vue';
import { getStocks, getHoldings } from '@/api/game/gameApi';
import { useGameStore } from '@/stores/game';

const activeTab = ref('realtime'); // 'realtime' 또는 'owned'
const stocks = ref([]);
const searchQuery = ref('');
const gameStore = useGameStore();

const selectedStockCode = computed(() => gameStore.selectedStockCode);

const formatPrice = (price) => price ? price.toLocaleString() : '0';
const formatChange = (rate) => {
  if (rate === null || rate === undefined) return '0.00%';
  const sign = rate > 0 ? '+' : '';
  return sign + rate.toFixed(2) + '%';
};

let debounceTimer;
const fetchStocks = async () => {
  try {
    const apiCall = activeTab.value === 'realtime' ? getStocks : getHoldings;
    const response = await apiCall(searchQuery.value);
    stocks.value = response.data.map(stock => ({
      id: stock.stockCode,
      name: stock.stockName,
      price: activeTab.value === 'realtime' ? stock.closePrice : stock.avgPrice, // 보유주식은 평단가 표시
      change: stock.changeRate !== undefined ? stock.changeRate : stock.plRate, // 보유주식은 수익률 표시
    }));
    // Select the first stock by default if list is not empty
    if (stocks.value.length > 0 && !gameStore.selectedStockCode) {
      gameStore.selectStock(stocks.value[0]);
    }
  } catch (error) {
    console.error(`Failed to fetch ${activeTab.value} stocks:`, error);
    stocks.value = []; // 에러 발생 시 목록 비우기
  }
};

const handleStockClick = (stock) => {
  gameStore.selectStock(stock);
};

onMounted(fetchStocks);

watch(activeTab, () => {
    searchQuery.value = ''; // 탭 변경 시 검색어 초기화
    fetchStocks();
});

watch(searchQuery, () => {
  clearTimeout(debounceTimer);
  debounceTimer = setTimeout(() => {
    fetchStocks();
  }, 300); // 300ms 디바운스
});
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
      <svg class="search-icon" xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
        <circle cx="11" cy="11" r="8"></circle>
        <line x1="21" y1="21" x2="16.65" y2="16.65"></line>
      </svg>
      <input type="text" v-model="searchQuery" placeholder="종목을 검색하세요">
    </div>

    <ul class="stock-list">
      <li v-for="stock in stocks" :key="stock.id" class="stock-item"
          :class="{ selected: stock.id === selectedStockCode }"
          @click="handleStockClick(stock)">
        <div class="stock-info">
          <span class="stock-name">{{ stock.name }}</span>
          <span class="stock-id">{{ stock.id }}</span>
        </div>
        <div class="stock-price-info">
          <span class="price">{{ formatPrice(stock.price) }}원</span>
          <span :class="['change', stock.change >= 0 ? 'positive' : 'negative']">
            {{ formatChange(stock.change) }}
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
}

.stock-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px;
  border-radius: 8px;
  cursor: pointer;
  transition: background-color 0.2s;
}

.stock-item:hover {
  background-color: #f7f8fa;
}

.stock-item.selected {
  background-color: #eef2ff;
  border: 1px solid #4a90e2;
  padding: 7px; /* Adjust padding because of border */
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