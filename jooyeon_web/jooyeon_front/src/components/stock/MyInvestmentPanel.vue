<template>
  <div class="my-investment-panel">
    <div class="panel-content">
      <div v-if="loading && holdings.length === 0">Loading...</div>
      <div v-else-if="holdings.length === 0" class="no-holdings">
        <p>보유 주식이 없습니다.</p>
      </div>
      <ul v-else class="holding-list">
        <li v-for="holding in holdings" :key="holding.stockCode" class="holding-item" @click="goToStockDetail(holding)">
          <div class="avatar-container">
            <img 
              v-if="!imageErrors[holding.stockCode]"
              class="avatar-image" 
              :src="makeIconUrl(holding.stockCode)"
              @error="imageErrors[holding.stockCode] = true"
            />
            <span v-else class="avatar-fallback">{{ holding.stockName?.[0] || holding.stockCode?.[0] || 'S' }}</span>
          <div class="item-info">
            <span class="stock-name">{{ holding.stockName }}</span>
            <span class="stock-code">{{ holding.stockCode }}</span>
            <div class="quantity-price">
              <span class="quantity">{{ holding.quantity }}주</span>
              <span class="avg-price">평단 {{ holding.avgPrice.toLocaleString() }}원</span>
            </div>
          </div>
          </div>
          <div class="item-details" :class="getChangeClass(holding.avgPrice-holding.currentPrice)">
            <span class="current-price">{{ holding.currentPrice ? holding.currentPrice.toLocaleString() + '원' : '-' }}</span>
            <span class="change">
              {{holding.currentPrice ? (holding.avgPrice-holding.currentPrice>0? "+" : "-") :""}}{{ holding.currentPrice ? holding.avgPrice-holding.currentPrice  : '' }}
            </span>
            <span class="rate-of-return">{{ holding.rateOfReturn.toFixed(2) }}%</span>
          </div>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, ref } from 'vue';
import { useHoldingStore } from '@/stores/holdingStore';
import { storeToRefs } from 'pinia';
import { useRouter } from "vue-router";

const router = useRouter();

function goToStockDetail(stock) {
  router.push(`/stock/${stock.stockCode}/order`)
}
const holdingStore = useHoldingStore();
const { holdings, loading } = storeToRefs(holdingStore);
const imageErrors = ref({});

onMounted(() => {
  holdingStore.reset();
  holdingStore.setupListeners();
  holdingStore.fetchHoldings();
});

onUnmounted(() => {
  holdingStore.teardownListeners();
  holdingStore.unsubscribeFromTicks();
});

const getChangeClass = (changePercent) => {
  if (changePercent > 0) return 'positive';
  if (changePercent < 0) return 'negative';
  return 'neutral';
};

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
  width: 44px;
  height: 44px;
  object-fit: cover;
  border-radius: 12px;
}

.avatar-fallback {
  margin-right: 10px;
  width: 44px;
  height: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: #eef2ff;
  color: #4338ca;
  font-weight: 600;
  font-size: 16px;
  border-radius: 12px;
  flex-shrink: 0;
}
.panel-header h3 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}


.no-holdings {
  text-align: center;
  color: #868e96;
  padding: 20px;
}

.holding-list {
  list-style: none;
  padding: 0;
  margin: 0;
}

.holding-item {
  display: flex;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px solid #e9ecef;
  cursor: pointer; /* 기본 포인터 */
  transition: background-color 0.2s ease, transform 0.1s ease;
}

.holding-item:hover {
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

.quantity-price {
  display: flex;
  gap: 8px;
  font-size: 12px;
  color: #868e96;
  margin-top: 4px;
}

.item-details {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  font-size: 14px;
}

.current-price {
  font-weight: 500;
}

.change {
  font-size: 12px;
}

.rate-of-return {
  font-size: 12px;
  font-weight: 500;
}

.positive {
  color: #c84a31;
}

.negative {
  color: #1261c4;
}

.neutral {
  color: #333;
}
</style>
