<template>
  <div class="my-investment-panel">
    <div class="panel-content">
      <div v-if="loading && holdings.length === 0">Loading...</div>
      <div v-else-if="holdings.length === 0" class="no-holdings">
        <p>보유 주식이 없습니다.</p>
      </div>
      <ul v-else class="holding-list">
        <li v-for="holding in holdings" :key="holding.stockCode" class="holding-item">
          <div class="item-info">
            <span class="stock-name">{{ holding.stockName }}</span>
            <span class="stock-code">{{ holding.stockCode }}</span>
          </div>
          <div class="item-details">
            <span class="quantity">{{ holding.quantity }}주</span>
            <span class="avg-price">평단 {{ holding.avgPrice.toLocaleString() }}원</span>
          </div>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup>
import { onMounted } from 'vue';
import { useHoldingStore } from '@/stores/holdingStore';
import { storeToRefs } from 'pinia';

const holdingStore = useHoldingStore();
const { holdings, loading } = storeToRefs(holdingStore);

onMounted(() => {
  holdingStore.reset();
  holdingStore.fetchHoldings();
});
</script>

<style scoped>
.my-investment-panel {
  padding: 16px;
}

.panel-header h3 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.panel-content {
  margin-top: 16px;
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

.quantity {
  font-size: 14px;
}

.avg-price {
  font-size: 12px;
  color: #868e96;
}
</style>
