<template>
  <div class="realtime-stock-panel">
    <div class="panel-content">
      <div v-if="loading && stocks.size === 0">Loading...</div>
      <div v-else-if="stocks.size === 0 && !loading" class="no-stocks">
        <p>주식 정보를 불러올 수 없습니다.</p>
      </div>
      <ul v-else class="stock-list">
        <li v-for="stock in stocks.values()" :key="stock.stockCode" class="stock-item" @click="goToStockDetail(stock)">
          <div class="avatar-container">
            <img 
              v-if="!imageErrors[stock.stockCode]"
              class="avatar-image" 
              :src="makeIconUrl(stock.stockCode)"
              @error="imageErrors[stock.stockCode] = true"
            />
            <span v-else class="avatar-fallback">{{ stock.name?.[0] || stock.stockCode?.[0] || 'S' }}</span>
          <div class="item-info">
            <span class="stock-name">{{ stock.name }}</span>
            <span class="stock-code">{{ stock.stockCode }}</span>
          </div>
          </div>
          <div class="item-details">
            <span class="price">{{ stock.price ? stock.price.toLocaleString() : '-' }}원</span>
            <span :class="['change', stock.isPositive ? 'negative' : 'positive' ]">
              {{ stock.changePercent }}%
            </span>
          </div>
        </li>
      </ul>
      <div v-if="loading && hasMore" class="loading-indicator">
        <p>더 많은 주식 불러오는 중...</p>
      </div>
      <div v-if="!hasMore && stocks.size > 0 && !loading" class="no-more-stocks">
        <p>더 이상 불러올 주식이 없습니다.</p>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import { useRealtimeStockStore } from '../../stores/stock/realtimeStockStore';
import { storeToRefs } from 'pinia';
import { useRouter } from "vue-router";

const router = useRouter();

function goToStockDetail(stock) {
  router.push(`/stock/${stock.stockCode}/order`)
}

const realtimeStockStore = useRealtimeStockStore();
const { stocks, loading, hasMore } = storeToRefs(realtimeStockStore);
const imageErrors = ref({});

onMounted(async () => {
  if (realtimeStockStore.stocks.size === 0) {
    await realtimeStockStore.resetAndFetch();
  }
});
function makeIconUrl(code, size = 64) {
  if (!code) return "";
  const inner = `https://static.toss.im/png-icons/securities/icn-sec-fill-${code}.png`;
  return `https://thumb.tossinvest.com/image/resized/${size}x0/${encodeURIComponent(inner)}`;
}
</script>

<style scoped>
.avatar-container {
  display: flex;
}
.avatar-image {
  margin-right: 10px;
  width: 38px;
  height: 38px;
  object-fit: cover;
  border-radius: 50%;
}

.avatar-fallback {
  margin-right: 10px;
  width: 38px;
  height: 38px;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: #eef2ff;
  color: #4338ca;
  font-weight: 600;
  font-size: 14px;
  border-radius: 50%;
  flex-shrink: 0;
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
  cursor: pointer;
  transition: background-color 0.2s ease, transform 0.1s ease;
}

.stock-item:hover {
  background-color: #f8f9fa;
  transform: translateX(2px);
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

.loading-indicator, .no-more-stocks {
  text-align: center;
  padding: 10px;
  color: #868e96;
  font-size: 14px;
}
</style>