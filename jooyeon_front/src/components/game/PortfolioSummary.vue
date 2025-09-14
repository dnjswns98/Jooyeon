<script setup>
import { computed } from 'vue';
import { useGameStore } from '@/stores/game';

const gameStore = useGameStore();

const summary = computed(() => gameStore.portfolioSummary || {
  profitRate: 0,
  evalProfit: 0,
  holdingsValue: 0,
  seedMoney: 50000000,
  availableCash: 50000000,
  estimatedAsset: 50000000
});

const formatPrice = (num) => num ? num.toLocaleString() + '원' : '0원';
const formatRate = (rate) => {
  if (rate === undefined || rate === null) return '0.00%';
  const sign = rate > 0 ? '+' : '';
  return sign + rate.toFixed(2) + '%';
};
</script>

<template>
  <div class="summary-container">
    <div class="return-rate-section">
      <span class="label">수익률</span>
      <span :class="['rate', summary.profitRate >= 0 ? 'positive' : 'negative']">
        {{ formatRate(summary.profitRate) }}
      </span>
    </div>
    <ul class="asset-details">
      <li><span>평가손익</span><span>{{ formatPrice(summary.evalProfit) }}</span></li>
      <li><span>잔고평가</span><span>{{ formatPrice(summary.holdingsValue) }}</span></li>
      <li><span>시드머니</span><span>{{ formatPrice(summary.seedMoney) }}</span></li>
      <li><span>주문가능</span><span>{{ formatPrice(summary.availableCash) }}</span></li>
      <li><span>추정자산</span><span>{{ formatPrice(summary.estimatedAsset) }}</span></li>
    </ul>
  </div>
</template>

<style scoped>
.summary-container {
  width: 100%;
  background-color: #FFFFFF;
  border: 1px solid #E4E5E7;
  border-radius: 12px;
  padding: 24px;
  font-family: "Noto Sans KR", sans-serif;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
}
.return-rate-section {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  padding-bottom: 16px;
  border-bottom: 1px solid #F0F2F5;
}
.label { font-size: 16px; font-weight: 500; color: #5E6165; }
.rate { font-size: 24px; font-weight: 700; }
.rate.positive { color: #D64545; }
.rate.negative { color: #4575D6; }
.asset-details {
  list-style: none;
  padding: 16px 0 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.asset-details li {
  display: flex;
  justify-content: space-between;
  font-size: 14px;
}
.asset-details li span:first-child { color: #5E6165; }
.asset-details li span:last-child { font-weight: 700; color: #242930; }
</style>