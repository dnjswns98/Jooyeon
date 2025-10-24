<script setup>
import { ref, watch, onMounted, computed } from 'vue';
import { useGameStore } from '@/stores/game';

const activeTab = ref('realtime'); // 'realtime' 또는 'owned'
const searchQuery = ref('');
const gameStore = useGameStore();

const selectedStockCode = computed(() => gameStore.selectedStockCode);

const realtimeStocks = computed(() => gameStore.stockList);
const ownedStocks = computed(() => gameStore.holdings);

const filteredStocks = computed(() => {
    const source = activeTab.value === 'realtime' ? realtimeStocks.value : ownedStocks.value;
    if (!searchQuery.value) {
        return source;
    }
    return source.filter(stock => 
        stock.stockName.toLowerCase().includes(searchQuery.value.toLowerCase())
    );
});

const formatPrice = (price) => price ? price.toLocaleString() : '0';
const formatChange = (rate) => {
  if (rate === null || rate === undefined) return '0.00%';
  const sign = rate > 0 ? '+' : '';
  return sign + rate.toFixed(2) + '%';
};

const handleStockClick = (stock) => {
    gameStore.selectStock({
        id: stock.stockCode,
        name: stock.stockName,
    });
};

onMounted(() => {
    gameStore.fetchStockList();
    gameStore.fetchPortfolioData();
});

watch(realtimeStocks, (list) => {
    if (list && list.length > 0 && !gameStore.selectedStockCode) {
        gameStore.selectStock({ id: list[0].stockCode, name: list[0].stockName });
    }
});

watch(activeTab, () => {
    searchQuery.value = '';
});

const stocksToDisplay = computed(() => {
    if (!filteredStocks.value) return [];
    return filteredStocks.value.map(stock => {
        if (activeTab.value === 'realtime') {
            return {
                stockCode: stock.stockCode,
                stockName: stock.stockName,
                price: stock.closePrice,
                change: stock.changeRate,
            };
        }
        // '내 보유 주식' 탭
        return {
            stockCode: stock.stockCode,
            stockName: stock.stockName,
            avgPrice: stock.avgPrice,       // 평단가
            curPrice: stock.curPrice,       // 현재가
            quantity: stock.quantity,       // 보유수량
            plRate: stock.plRate,           // 수익률
        };
    });
});

</script>

<template>
  <div class="stock-list-container">
    <div class="stock-list-body">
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
          <li v-for="stock in stocksToDisplay" :key="stock.stockCode" class="stock-item"
              :class="{ selected: stock.stockCode === selectedStockCode , 'stock-item_holding': activeTab === 'owned'}"
              @click="handleStockClick(stock)"
              >
            <!-- 실시간 주가 탭 뷰 -->
            <template v-if="activeTab === 'realtime'">
              <div class="stock-info">
                <span class="stock-name">{{ stock.stockName }}</span>
                <span class="stock-id">{{ stock.stockCode }}</span>
              </div>
              <div class="stock-price-info">
                <span class="price">{{ formatPrice(stock.price) }}원</span>
                <span :class="['change', stock.change >= 0 ? 'positive' : 'negative']">
                  {{ formatChange(stock.change) }}
                </span>
              </div>
            </template>

            <!-- 내 보유 주식 탭 뷰 -->
            <template v-else>
              <div class="owned-stock-grid">
                <div class="stock-info">
                  <span class="stock-name">{{ stock.stockName }}</span>
                  <span class="stock-id">{{ stock.stockCode }}</span>
                </div>
                <div class="pl-rate" :class="[stock.plRate >= 0 ? 'positive' : 'negative']">
                    {{ formatChange(stock.plRate) }}
                </div>
                <div class="owned-info-item">
                    <span class="label">평단가</span>
                    <span class="value">{{ formatPrice(stock.avgPrice) }}원</span>
                </div>
                <div class="owned-info-item">
                    <span class="label">현재가</span>
                    <span class="value">{{ formatPrice(stock.curPrice) }}원</span>
                </div>
                <div class="owned-info-item">
                    <span class="label">보유수량</span>
                    <span class="value">{{ stock.quantity }}주</span>
                </div>
              </div>
            </template>
          </li>
        </ul>
      </div>
  </div>
</template>

<style scoped>
.stock-list-container {
  width: 100%;
  max-width: 380px; 
  background-color: #FFFFFF;
  border: 1px solid #E4E5E7;
  border-radius: 12px;
  padding: 10px 0px 10px 0px;
  font-family: "Noto Sans KR", sans-serif;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
}

.stock-list-body
{
  overflow-y: auto;
  padding: 16px;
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
.stock-item_holding{
  border: 1px solid #E4E5E7;
  box-shadow: 0 1px 2px -1px rgba(0, 0, 0, 0.10), 0 1px 3px 0 rgba(0, 0, 0, 0.10);
}
.stock-item:hover {
  background-color: #f7f8fa;
}

.stock-item.selected {
  background-color: #eef2ff;
  border: 1px solid #4a90e2;
  padding: 11px; /* Adjust padding because of border */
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

.change.positive, .pl-rate.positive {
  color: #D64545; /* 상승 (빨간색) */
}

.change.negative, .pl-rate.negative {
  color: #4575D6; /* 하락 (파란색) */
}

/* New styles for owned stocks grid */
.owned-stock-grid {
    width: 100%;
    display: grid;
    grid-template-columns: repeat(2, 1fr);
    grid-template-rows: auto auto;
    gap: 8px 12px;
    align-items: center;
}

.owned-stock-grid .stock-info {
    grid-column: 1 / 2;
    grid-row: 1 / 2;
}

.pl-rate {
    grid-column: 2 / 3;
    grid-row: 1 / 2;
    font-size: 18px;
    font-weight: 700;
    text-align: right;
}

.owned-info-item {
    display: flex;
    justify-content: space-between;
    align-items: baseline;
    background-color: #F7F8FA;
    padding: 6px 8px;
    border-radius: 4px;
}

.owned-info-item .label {
    font-size: 12px;
    font-weight: 500;
    color: #5E6165;
}

.owned-info-item .value {
    font-size: 13px;
    font-weight: 600;
    color: #242930;
}

.owned-stock-grid .owned-info-item:nth-of-type(3) {
    grid-column: 1 / -1; /* 보유수량은 한 줄 전체 차지 */
}

</style>