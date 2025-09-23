<template>
  <div class="recently-viewed-panel">
    <div class="panel-content">
      <div v-if="loading && stocks.length === 0">Loading...</div>
      <div v-else-if="stocks.length === 0" class="no-stocks">
        <p>최근 본 주식이 없습니다.</p>
      </div>
      <ul v-else class="stock-list">
        <li v-for="stock in stocks" :key="stock.stockCode" class="stock-item">
          <div class="item-info">
            <span class="stock-name">{{ stock.name }}</span>
            <span class="stock-code">{{ stock.stockCode }}</span>
          </div>
          <div class="item-details">
            <span class="price">{{ stock.price.toLocaleString() }}원</span>
            <span :class="['change', stock.isPositive ? 'positive' : 'negative']">
              {{ stock.changePercent }}%
            </span>
          </div>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, watch } from 'vue';
import { useRecentlyViewedStore } from '@/stores/recentlyViewedStore';
import { useSidebarStockListStore } from '@/stores/sidebarStockList';
import { storeToRefs } from 'pinia';

const recentlyViewedStore = useRecentlyViewedStore();
const sidebarStockListStore = useSidebarStockListStore();

const { stocks, loading } = storeToRefs(sidebarStockListStore);

onMounted(() => {
  sidebarStockListStore.setupListeners();
  recentlyViewedStore.loadStocks();
  const stockCodes = recentlyViewedStore.stocks.map(s => s.stockCode);
  sidebarStockListStore.resetAndFetch(stockCodes);
  sidebarStockListStore.subscribeToUpdates(stockCodes);
});

watch(() => recentlyViewedStore.stocks, (newStocks, oldStocks) => {
  const oldStockCodes = oldStocks.map(s => s.stockCode);
  sidebarStockListStore.unsubscribeFromUpdates(oldStockCodes);

  const newStockCodes = newStocks.map(s => s.stockCode);
  sidebarStockListStore.subscribeToUpdates(newStockCodes);
  sidebarStockListStore.resetAndFetch(newStockCodes);
}, { deep: true });

onUnmounted(() => {
  const stockCodes = sidebarStockListStore.stocks.map(s => s.stockCode);
  sidebarStockListStore.unsubscribeFromUpdates(stockCodes);
  sidebarStockListStore.teardownListeners();
});
</script>

<style scoped>
.recently-viewed-panel {
  padding: 0px 16px;
}

.no-stocks {
  text-align: center;
  color: #868e96;
  padding: 20px;
}

.stock-list {
  list-style: none;
  padding: 0;
  margin: 0;
}

.stock-item {
  display: flex;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px solid #e9ecef;
}

.item-info {
  display: flex;
  flex-direction: column;
}

.stock-name {
  font-weight: 500;
}

.stock-code {
  font-size: 12px;
  color: #868e96;
}

.item-details {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
}

.price {
  font-size: 14px;
  font-weight: 500;
}

.change.positive {
  color: #d64545;
}

.change.negative {
  color: #4575d6;
}
</style>
