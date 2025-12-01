<template>
  <div class="recently-viewed-panel">
    <div class="panel-content">

      <div v-if="viewedStocks.length === 0" class="no-stocks">
        <p>최근 본 주식이 없습니다.</p>
      </div>

      <ul v-else class="stock-list">
        <li v-for="stock in mergedStocks" :key="stock.stockCode" class="stock-item" @click="goToStockDetail(stock)">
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
            <span class="price">
              <template v-if="stock.price != null">
                {{ Number(stock.price).toLocaleString() }}원
              </template>
              <template v-else>-</template>
            </span>
            <span
              v-if="stock.changePercent != null"
              :class="['change', stock.isPositive ? 'positive' : 'negative']"
            >
              {{ stock.changePercent }}%
            </span>
            <span v-else class="change">-</span>
          </div>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup>
import { onMounted, computed, ref } from 'vue';
import { useRecentlyViewedStore } from '@/stores/recentlyViewedStore';
import { useStockListStore } from '@/stores/stockList';
import { storeToRefs } from 'pinia';
import { useRouter } from "vue-router";

const router = useRouter();

function goToStockDetail(stock) {
  router.push(`/stock/${stock.stockCode}/order`)
}

const recentlyViewedStore = useRecentlyViewedStore();
const stockListStore = useStockListStore();

const { stocks: viewedStocks } = storeToRefs(recentlyViewedStore);
const { stocks: globalStockMap } = storeToRefs(stockListStore);

const mergedStocks = computed(() => {
  return viewedStocks.value.map(viewedStock => {
    const realtimeData = globalStockMap.value.get(viewedStock.stockCode);
    return {
      ...viewedStock,
      price: realtimeData?.price,
      change: realtimeData?.change,
      changePercent: realtimeData?.changePercent,
      isPositive: realtimeData?.isPositive,
    };
  });
});

const imageErrors = ref({});

onMounted(() => {
  recentlyViewedStore.loadStocks();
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