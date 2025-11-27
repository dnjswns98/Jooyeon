<script setup>
import { ref, computed, onMounted } from 'vue';
import { useGameStore } from '@/stores/game';
import { useToastStore } from '@/stores/toast';
import { buyStock, sellStock } from '@/api/game/gameApi';

const activeTab = ref('buy'); // 'buy' 또는 'sell'
const quantity = ref(0);

const gameStore = useGameStore();
const toastStore = useToastStore();

const price = computed(() => gameStore.selectedStockPrice);
const availableCash = computed(() => gameStore.portfolioSummary?.availableCash || 0);
const selectedStockCode = computed(() => gameStore.selectedStockCode);

const holdingForSelectedStock = computed(() => {
  if (!selectedStockCode.value || !gameStore.holdings) return { quantity: 0 };
  return gameStore.holdings.find(h => h.stockCode === selectedStockCode.value) || { quantity: 0 };
});

const formatPrice = (num) => num ? num.toLocaleString() : '0';

const increaseQuantity = () => quantity.value++;
const decreaseQuantity = () => {
  if (quantity.value > 0) quantity.value--;
};

const setQuantityByPercentage = (percentage) => {
  if (activeTab.value === 'buy') {
    if (price.value > 0) {
      const maxAffordable = Math.floor(availableCash.value * (percentage / 100) / price.value);
      quantity.value = maxAffordable;
    }
  } else { // sell
    const sellableQuantity = holdingForSelectedStock.value.quantity;
    quantity.value = Math.floor(sellableQuantity * (percentage / 100));
  }
};

const handleOrder = async () => {
  if (!selectedStockCode.value || quantity.value <= 0) {
    toastStore.showToast('주문 수량을 확인해주세요.', 'error');
    return;
  }

  try {
    const apiCall = activeTab.value === 'buy' ? buyStock : sellStock;
    await apiCall(selectedStockCode.value, quantity.value);
    toastStore.showToast(`${activeTab.value === 'buy' ? '매수' : '매도'} 주문이 완료되었습니다.`, 'success');
    quantity.value = 0;
    await gameStore.fetchPortfolioData(); // Refresh portfolio
  } catch (error) {
    console.error(`Order failed:`, error);
    toastStore.showToast(error.response?.data?.message || '주문 처리 중 오류가 발생했습니다.', 'error');
  }
};

onMounted(() => {
  gameStore.fetchPortfolioData();
});

</script>

<template>
  <div class="order-panel-container">
    <h2 class="panel-title">주문하기</h2>
    <div class="tabs">
      <button :class="{ active: activeTab === 'buy' }" @click="activeTab = 'buy'">매수</button>
      <button :class="{ active: activeTab === 'sell' }" @click="activeTab = 'sell'">매도</button>
    </div>

    <div class="order-form">
      <div class="form-row">
        <label>주문 가격</label>
        <span>{{ formatPrice(price) }}원</span>
      </div>
      <div class="form-row">
        <label>수량</label>
        <div class="quantity-control">
          <button @click="decreaseQuantity">-</button>
          <input type="number" v-model.number="quantity" placeholder="수량 입력">
          <button @click="increaseQuantity">+</button>
        </div>
      </div>
      <div class="percentage-buttons">
        <button @click="setQuantityByPercentage(10)">10%</button>
        <button @click="setQuantityByPercentage(25)">25%</button>
        <button @click="setQuantityByPercentage(50)">50%</button>
        <button @click="setQuantityByPercentage(100)">최대</button>
      </div>
      <hr class="divider" />
      <div class="form-row total">
        <label>{{ activeTab === 'buy' ? '주문가능 금액' : '보유 수량' }}</label>
        <span>{{ activeTab === 'buy' ? formatPrice(availableCash) + '원' : formatPrice(holdingForSelectedStock.quantity) + '주' }}</span>
      </div>
      <div class="form-row total">
        <label>총 주문 금액</label>
        <span>{{ formatPrice(price * quantity) }}원</span>
      </div>
    </div>
    <button @click="handleOrder" class="submit-button" :class="activeTab">{{ activeTab === 'buy' ? '매수하기' : '매도하기' }}</button>
  </div>
</template>

<style scoped>
.order-panel-container {
  width: 100%;
  background-color: #FFFFFF;
  border: 1px solid #E4E5E7;
  border-radius: 12px;
  padding: 16px;
  font-family: "Noto Sans KR", sans-serif;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
}
.panel-title { font-size: 18px; font-weight: 700; margin-bottom: 16px; }
.tabs { display: flex; background-color: #F7F8FA; border-radius: 8px; padding: 4px; margin-bottom: 16px; }
.tabs button { flex: 1; padding: 10px; border: none; background-color: transparent; font-size: 14px; border-radius: 6px; cursor: pointer; transition: background-color .2s, color .2s; }
.tabs button.active { background-color: #FFFFFF; font-weight: 700; box-shadow: 0 1px 3px rgba(0,0,0,0.1); }
.tabs button.active:first-child { color: #D64545; }
.tabs button.active:last-child { color: #4575D6; }
.order-form { display: flex; flex-direction: column; gap: 12px; }
.form-row { display: flex; justify-content: space-between; align-items: center; font-size: 14px; }
.form-row label { color: #5E6165; }
.form-row span { font-weight: 700; }
.quantity-control { display: flex; align-items: center; border: 1px solid #E4E5E7; border-radius: 6px; }
.quantity-control button { background: #F7F8FA; border: none; padding: 8px 12px; cursor: pointer; }
.quantity-control input { border: none; text-align: center; width: 80px; outline: none; }
/* Hide number input arrows */
.quantity-control input[type=number]::-webkit-inner-spin-button, 
.quantity-control input[type=number]::-webkit-outer-spin-button { 
  -webkit-appearance: none; 
  margin: 0; 
}
.quantity-control input[type=number] { -moz-appearance: textfield; }
.percentage-buttons { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; }
.percentage-buttons button { background: #F7F8FA; border: 1px solid #E4E5E7; border-radius: 6px; padding: 8px; cursor: pointer; transition: background-color .2s; }
.percentage-buttons button:hover { background-color: #eef2ff; }
.divider { border: none; border-top: 1px solid #F0F2F5; margin: 12px 0; }
.form-row.total label { font-size: 13px; }
.form-row.total span { font-size: 16px; }
.submit-button { width: 100%; padding: 14px; color: white; border: none; border-radius: 8px; font-size: 16px; font-weight: 700; cursor: pointer; margin-top: 16px; transition: background-color .2s; }
.submit-button.buy { background-color: #D64545; }
.submit-button.buy:hover { background-color: #b83b3b; }
.submit-button.sell { background-color: #4575D6; }
.submit-button.sell:hover { background-color: #3a62b3; }
</style>