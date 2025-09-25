<template>
  <div class="realtime-stock-panel">
    <div class="panel-content">
      <div v-if="loading && stocks.length === 0">Loading...</div>
      <div v-else-if="stocks.length === 0" class="no-stocks">
        <p>주식 정보를 불러올 수 없습니다.</p>
      </div>
      <ul v-else class="stock-list">
        <li v-for="stock in stocks" :key="stock.stockCode" class="stock-item" @click="goToStockDetail(stock)">
          <div class="item-info">
            <span class="stock-name">{{ stock.name }}</span>
            <span class="stock-code">{{ stock.stockCode }}</span>
          </div>
          <div class="item-details">
            <span class="price">{{ stock.price ? stock.price.toLocaleString() : '-' }}원</span>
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
import { ref, onMounted, onUnmounted } from 'vue';
import { useRealtimeStockStore } from '../../stores/stock/realtimeStockStore';
import { storeToRefs } from 'pinia';
import { useRouter } from "vue-router";

const router = useRouter();

function goToStockDetail(stock) {
  router.push(`/stock/${stock.stockCode}/order`)
}

const realtimeStockStore = useRealtimeStockStore();
const { stocks, loading } = storeToRefs(realtimeStockStore);

onMounted(async () => {
  await realtimeStockStore.fetchRealtimeStocks();
  realtimeStockStore.subscribeToUpdates();
  realtimeStockStore.setupListeners();
});

onUnmounted(() => {
  realtimeStockStore.unsubscribeFromUpdates();
  realtimeStockStore.teardownListeners();
});
</script>

<style scoped>
.realtime-stock-panel {
  padding: 0px 16px;
}

.panel-header h3 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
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
  cursor: pointer; /* 기본 포인터 */
  transition: background-color 0.2s ease, transform 0.1s ease;
}

.stock-item:hover {
  background-color: #f8f9fa; /* 마우스 올렸을 때 배경 강조 */
  transform: translateX(2px); /* 살짝 밀리는 효과 */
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
