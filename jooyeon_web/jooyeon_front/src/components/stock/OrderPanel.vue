'''<template>
  <div class="place-order-card">
    <div class="tabs">
      <button :class="{ active: activeTab === 'buy' }" @click="setActiveTab('buy')">매수</button>
      <button :class="{ active: activeTab === 'sell' }" @click="setActiveTab('sell')">매도</button>
      <button :class="{ active: activeTab === 'pending' }" @click="setActiveTab('pending')">미체결</button>
    </div>

    <!-- 매수/매도 탭 -->
    <div v-if="activeTab === 'buy' || activeTab === 'sell'" class="order-form">
      <div class="form-section">
        <label class="form-label">주문 방식</label>
        <div class="btn-group">
          <button :class="{ active: priceType === 'limit' }" @click="setPriceType('limit')">지정가</button>
          <div class="tooltip-container">
            <button :class="{ active: priceType === 'market' }" @click="setPriceType('market')">시장가</button>
            <div class="tooltip">시장가 주문은 현재가 기준 ±5% 범위 내에서 체결될 수 있습니다.</div>
          </div>
        </div>
      </div>

      <div class="form-section">
        <label class="form-label">주문 가격</label>
        <div v-if="priceType === 'limit'" class="input-group">
          <button @click="changePrice(-priceStep)" class="control-btn">-</button>
          <input
            type="number"
            v-model="price"
            @input="handlePriceInput"
            class="price-input"
          />
          <span class="unit">원</span>
          <button @click="changePrice(priceStep)" class="control-btn">+</button>
        </div>
        <div v-else class="market-price-display">
          <span>{{ formattedCurrentPrice }}</span>
        </div>
      </div>
      
      <div class="form-section">
        <label class="form-label">주문 수량</label>
        <div class="input-group">
          <button @click="changeQuantity(-1)" class="control-btn">-</button>
          <input type="number" v-model="quantity" placeholder="수량 입력" class="quantity-input" />
          <button @click="changeQuantity(1)" class="control-btn">+</button>
        </div>
        <div class="percentage-buttons">
          <button @click="setQuantityByPercentage(10)">10%</button>
          <button @click="setQuantityByPercentage(25)">25%</button>
          <button @click="setQuantityByPercentage(50)">50%</button>
          <button @click="setQuantityByPercentage(100)">최대</button>
        </div>
      </div>

      <div class="info-section">
        <div v-if="activeTab === 'buy'" class="info-row">
          <span>구매 가능 금액</span>
          <span class="amount">{{ formatNumber(availableCash) }}원</span>
        </div>
        <div v-if="activeTab === 'sell'" class="info-row">
          <span>보유 수량</span>
          <span class="amount">{{ formatNumber(holdingQuantity) }}주</span>
        </div>
        <div class="info-row">
          <span>총 주문 금액</span>
          <span class="amount">{{ formatNumber(totalOrderAmount) }}원</span>
        </div>
      </div>
      
      <button @click="handleOrder" class="submit-btn" :class="activeTab">
        {{ activeTab === 'buy' ? '매수 주문' : '매도 주문' }}
      </button>
    </div>

    <!-- 미체결 탭 -->
    <div v-if="activeTab === 'pending'" class="pending-orders">
      <div v-if="pendingOrders.length === 0" class="no-orders">
        미체결 내역이 없습니다.
      </div>
      <ul v-else class="order-list">
        <li v-for="order in pendingOrders" :key="order.offerId" class="order-item">
          <div class="order-info">
            <span :class="order.type === 'BUY' ? 'buy' : 'sell'">{{ order.type === 'BUY' ? '매수' : '매도' }}</span>
            <span v-if="!order.isMarket">{{ formatNumber(order.price) }}원</span>
            <span v-if="order.isMarket">시장가</span>
            <span>{{ order.notTraded }}주</span>
          </div>
          <button @click="handleCancelOrder(order.offerId)" class="cancel-btn">취소</button>
        </li>
      </ul>
    </div>

  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, onBeforeUnmount } from 'vue';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { placeBuyOrder, placeSellOrder, getOpenOffers, cancelOrder } from '@/api/trading/tradingApi';
import { useStockStore } from '@/stores/stock/stockInfo';
import { useAccountStore } from '@/stores/account';

const props = defineProps({
  stockCode: {
    type: String,
    required: true
  }
});

const authStore = useAuthStore();
const toastStore = useToastStore();
const stockInfoStore = useStockStore();
const accountStore = useAccountStore();

const activeTab = ref('buy');
const priceType = ref('limit'); // 'limit' or 'market'
const price = ref(0); // For limit orders
const isPriceManuallyEdited = ref(false); // 사용자가 가격을 직접 조작했는지 여부
const quantity = ref(null);
const priceStep = ref(100);
const pendingOrders = ref([]);

const availableCash = computed(() => accountStore.availableCash);
const holdingForStock = computed(() => accountStore.getHoldingByStockCode(props.stockCode));
const holdingQuantity = computed(() => holdingForStock.value?.quantity || 0);

const currentMarketPrice = computed(() => stockInfoStore.stock?.closePrice || 0);

watch(() => props.stockCode, (newVal, oldVal) => {
  if (newVal !== oldVal) {
    price.value = 0;
    quantity.value = null;
    isPriceManuallyEdited.value = false;
  }
});

watch(
  currentMarketPrice,
  (newPrice) => {
    const next = Number(newPrice) || 0;
    if (next <= 0) return;
    // 사용자가 가격을 건드리지 않은 경우에만 현재가를 자동 반영
    if (!isPriceManuallyEdited.value) {
      price.value = next;
    }
  },
  { immediate: true }
);

const orderPrice = computed(() => {
  return priceType.value === 'market' ? currentMarketPrice.value : price.value;
});

const formattedPrice = computed(() => `${price.value.toLocaleString('ko-KR')} 원`);
const formattedCurrentPrice = computed(() => `${currentMarketPrice.value.toLocaleString('ko-KR')} 원`);
const totalOrderAmount = computed(() => {
  if (!quantity.value || quantity.value <= 0) return 0;
  return orderPrice.value * quantity.value;
});

const formatNumber = (num) => num ? num.toLocaleString('ko-KR') : '0';

const changePrice = (amount) => {
  const newPrice = price.value + amount;
  if (newPrice > 0) {
    price.value = newPrice;
    isPriceManuallyEdited.value = true;
  }
};

const handlePriceInput = () => {
  isPriceManuallyEdited.value = true;
};

const changeQuantity = (amount) => {
  const newQuantity = (quantity.value || 0) + amount;
  if (newQuantity >= 0) quantity.value = newQuantity;
};

const setPriceType = (type) => {
  priceType.value = type;
  // 탭 전환 시에도 현재가를 즉시 반영
  const next = Number(currentMarketPrice.value) || 0;
  if (next > 0) price.value = next;
};

const setQuantityByPercentage = (percentage) => {
  const percent = percentage / 100;
  if (activeTab.value === 'buy') {
    if (orderPrice.value > 0) {
      quantity.value = Math.floor((availableCash.value * percent) / orderPrice.value);
    }
  } else { // 'sell'
    quantity.value = Math.floor(holdingQuantity.value * percent);
  }
};

const setActiveTab = (tab) => {
  activeTab.value = tab;
  if (tab === 'pending' && authStore.isLoggedIn) {
    fetchOpenOffers();
  }
};

const fetchOpenOffers = async () => {
  if (!props.stockCode || !authStore.isLoggedIn) return;
  try {
    const response = await getOpenOffers(props.stockCode);
    pendingOrders.value = response.data;
  } catch (error) {
    console.error('미체결 내역 조회 실패:', error);
    toastStore.showToast('미체결 내역을 불러오는 데 실패했습니다.', 'error');
  }
};

const handleOrder = async () => {
  if (!authStore.isLoggedIn) {
    toastStore.showToast('로그인이 필요합니다.', 'error');
    return;
  }
  if (!quantity.value || quantity.value <= 0) {
    toastStore.showToast('주문 수량을 입력해주세요.', 'error');
    return;
  }

  const orderData = {
    stockCode: props.stockCode,
    quantity: quantity.value,
    price: orderPrice.value, // Use computed orderPrice

  };

  try {
    if (activeTab.value === 'buy') {
      await placeBuyOrder(orderData.stockCode, orderData.quantity, priceType.value === 'market' ?orderData.price :orderData.price*1.001 , priceType.value === 'market');
      toastStore.showToast('매수 주문이 접수되었습니다.', 'success');
    } else {
      await placeSellOrder(orderData.stockCode, orderData.quantity, priceType.value === 'market' ?orderData.price :orderData.price*0.999, priceType.value === 'market');
      toastStore.showToast('매도 주문이 접수되었습니다.', 'success');
    }
    quantity.value = null;
    // Refresh account data after order
    await accountStore.fetchAccount();
    await accountStore.fetchHoldings();
  } catch (error) {
    console.error('주문 실패:', error);
    toastStore.showToast(error.response?.data?.message || '주문 처리 중 오류가 발생했습니다.', 'error');
  }
};

const handleCancelOrder = async (offerId) => {
  try {
    await cancelOrder(offerId);
    toastStore.showToast('주문이 취소되었습니다.', 'success');
    fetchOpenOffers(); // Refresh list
    // Refresh account data after cancellation
    await accountStore.fetchAccount();
  } catch (error) {
    console.error('주문 취소 실패:', error);
    toastStore.showToast(error.response?.data?.message || '주문 취소 중 오류가 발생했습니다.', 'error');
  }
};

const timers = { cash: null, holding: null, pending: null };
const debounced = (key, fn) => {
  if (timers[key]) clearTimeout(timers[key]);
  timers[key] = setTimeout(() => { fn(); timers[key] = null; }, 120);
};

watch(
  [() => toastStore.isVisible, () => toastStore.type, () => toastStore.message],
  ([visible, type, msg]) => {
    if (!visible) return;

    const t = String(type ?? '').toLowerCase(); // success | partial | canceled | open ...
    const m = String(msg ?? '');

    const isBuy  = /매수|BUY/i.test(m);
    const isSell = /매도|SELL/i.test(m);

    const isFilled   = t === 'success'  || /(FILLED|완료|체결완료)/i.test(m);
    const isPartial  = t === 'partial'  || /(PARTIAL|부분체결)/i.test(m);
    const isCanceled = t === 'canceled' || /(CANCELED|취소)/i.test(m);

    // FILLED/PARTIAL/CANCELED 모두 갱신
    if (isFilled || isPartial || isCanceled) {
      debounced('cash', () => accountStore.fetchAccount());
      debounced('holding', () => accountStore.fetchHoldings());
    }

    if (activeTab.value === 'pending' && authStore.isLoggedIn && props.stockCode) {
      debounced('pending', () => fetchOpenOffers());
    }
  }
);

onBeforeUnmount(() => {
  Object.values(timers).forEach(t => t && clearTimeout(t));
});

watch(activeTab, (newTab) => {
  if (newTab === 'pending' && authStore.isLoggedIn) {
    fetchOpenOffers();
  }
});

onMounted(() => {
  if (authStore.isLoggedIn) {
    accountStore.fetchAccount();
    accountStore.fetchHoldings();
  }
});
</script>

<style scoped>
.place-order-card {
  background-color: #fff;
  border: 1px solid #e9ecef;
  border-radius: 16px;
  padding: 12px 24px;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
}
.tabs {
  display: flex;
  margin-bottom: 12px;
  border-bottom: 1px solid #dee2e6;
}
.tabs button {
  flex: 1;
  padding: 8px;
  border: none;
  background-color: transparent;
  font-size: 16px;
  cursor: pointer;
  transition: all 0.2s;
  color: #868e96;
  border-bottom: 2px solid transparent;
}
.tabs button.active {
  color: #212529;
  font-weight: 600;
  border-bottom-color: #212529;
}
.order-form, .pending-orders {
  display: flex;
  flex-direction: column;
}
.form-section {
  margin-bottom: 8px;
}
.form-label {
  display: block;
  font-size: 14px;
  font-weight: 500;
  margin-bottom: 8px;
}
.btn-group {
  display: flex;
  width: 100%;
}
.btn-group button {
  flex: 1;
  padding: 8px;
  border: 1px solid #dee2e6;
  background-color: #f8f9fa;
  font-size: 15px;
  cursor: pointer;
  transition: all 0.2s;
}
.btn-group button:first-child { border-radius: 8px 0 0 8px; border-right: none; }
.btn-group .tooltip-container { flex: 1; position: relative; }
.btn-group .tooltip-container button { width: 100%; border-radius: 0 8px 8px 0; }

.tooltip-container .tooltip {
  visibility: hidden;
  width: 220px;
  background-color: #555;
  color: #fff;
  text-align: center;
  border-radius: 6px;
  padding: 8px;
  position: absolute;
  z-index: 1;
  bottom: 125%;
  left: 50%;
  margin-left: -110px;
  opacity: 0;
  transition: opacity 0.3s;
  font-size: 12px;
}
.tooltip-container:hover .tooltip { visibility: visible; opacity: 1; }

.btn-group button.active {
  background-color: #fff;
  color: #343a40;
  border-color: #495057;
  font-weight: 600;
}
.input-group {
  display: flex;
  align-items: center;
  width: 100%;
  border: 1px solid #dee2e6;
  border-radius: 8px;
  overflow: hidden;
}
.control-btn {
  background-color: #f8f9fa;
  border: none;
  font-size: 20px;
  padding: 6px 16px;
  cursor: pointer;
  color: #495057;
}
.price-input, .quantity-input {
  flex-grow: 1;
  border: none;
  text-align: center;
  font-size: 16px;
  padding: 8px 0;
  width: 100%;
  -moz-appearance: textfield;
}
.market-price-display {
    padding: 8px 0;
    text-align: center;
    font-size: 17px;
    color: #343a40;
    border: 1px solid #dee2e6;
    border-radius: 8px;
}
.percentage-buttons {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  margin-top: 12px;
}
.percentage-buttons button {
  background: #F7F8FA;
  border: 1px solid #E4E5E7;
  border-radius: 6px;
  padding: 6px;
  cursor: pointer;
  transition: background-color .2s;
}
.percentage-buttons button:hover { background-color: #eef2ff; }

input::-webkit-outer-spin-button,
input::-webkit-inner-spin-button {
  -webkit-appearance: none;
  margin: 0;
}
.info-section { margin: 24px 0; }
.info-row {
  display: flex;
  justify-content: space-between;
  font-size: 15px;
  color: #495057;
  margin-bottom: 12px;
}
.info-row .amount { font-weight: 600; color: #212529; }
.submit-btn { width: 100%; color: white; border: none; border-radius: 8px; padding: 12px 16px; font-size: 16px; font-weight: 600; cursor: pointer; transition: background-color .2s; }
.submit-btn.buy { background-color: #D64545; }
.submit-btn.buy:hover { background-color: #b83b3b; }
.submit-btn.sell { background-color: #4575D6; }
.submit-btn.sell:hover { background-color: #3a62b3; }
.pending-orders .no-orders { text-align: center; padding: 40px 0; color: #868e96; }
.order-list { list-style: none; padding: 0; margin: 0; }
.order-item { display: flex; justify-content: space-between; align-items: center; padding: 12px 8px; border-bottom: 1px solid #f1f3f5; }
.order-info { display: flex; align-items: center; gap: 16px; font-size: 15px; }
.order-info .buy { color: #D64545; font-weight: 600; }
.order-info .sell { color: #4575D6; font-weight: 600; }
.cancel-btn { background-color: #f1f3f5; border: 1px solid #dee2e6; color: #495057; font-size: 13px; padding: 6px 12px; border-radius: 6px; cursor: pointer; }

.input-group .unit {
  padding: 0 10px; /* Adjust padding as needed */
  color: #495057;
  font-size: 16px;
}
</style>
'''