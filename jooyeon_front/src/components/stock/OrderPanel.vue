<template>
  <div class="place-order-card">
    <h2 class="card-title">주문하기</h2>

    <div class="form-section">
      <label class="form-label">주문 유형</label>
      <div class="btn-group">
        <button
          :class="{ active: orderType === 'normal' }"
          @click="orderType = 'normal'"
        >일반 주문</button>
        <button
          :class="{ active: orderType === 'conditional' }"
          @click="orderType = 'conditional'"
        >조건 주문</button>
      </div>
    </div>

    <div class="form-section">
      <label class="form-label">구매 가격</label>
      <div class="btn-group">
        <button
          :class="{ active: priceType === 'limit' }"
          @click="priceType = 'limit'"
        >지정가</button>
        <button
          :class="{ active: priceType === 'market' }"
          @click="priceType = 'market'"
        >시장가</button>
      </div>
      <div v-if="priceType === 'limit'" class="input-group">
        <button @click="changePrice(-priceStep)" class="control-btn">-</button>
        <input type="text" :value="formattedPrice" readonly class="price-input" />
        <button @click="changePrice(priceStep)" class="control-btn">+</button>
      </div>
    </div>
    
    <div class="form-section">
      <label class="form-label">구매 수량</label>
      <div class="input-group">
        <button @click="changeQuantity(-1)" class="control-btn">-</button>
        <input type="number" v-model="quantity" placeholder="수량 입력" class="quantity-input" />
        <button @click="changeQuantity(1)" class="control-btn">+</button>
      </div>
      <div class="percent-group">
        <button @click="setQuantityByPercent(0.1)">10%</button>
        <button @click="setQuantityByPercent(0.25)">25%</button>
        <button @click="setQuantityByPercent(0.5)">50%</button>
        <button @click="setQuantityByPercent(1)">최대</button>
      </div>
    </div>

    <div class="info-section">
      <div class="info-row">
        <span>구매 가능 금액</span>
        <span class="amount">{{ formatNumber(availableFunds) }}원</span>
      </div>
      <div class="info-row">
        <span>총 주문 금액</span>
        <span class="amount">{{ formatNumber(totalOrderAmount) }}원</span>
      </div>
    </div>
    
    <button class="submit-btn">로그인하고 구매 예약하기</button>

  </div>
</template>

<script setup>
import { ref, computed } from 'vue';

// --- 상태 (State) ---
const orderType = ref('normal'); // 'normal' | 'conditional'
const priceType = ref('limit'); // 'limit' | 'market'
const price = ref(343912);
const quantity = ref(null);
const availableFunds = ref(10000000); // 예시: 구매 가능 금액 1,000만원
const priceStep = ref(100); // 가격 변경 단위

// --- 계산된 속성 (Computed) ---
// 가격을 통화 형식으로 변환
const formattedPrice = computed(() => {
  return `${price.value.toLocaleString('ko-KR')} 원`;
});

// 총 주문 금액 계산
const totalOrderAmount = computed(() => {
  if (priceType.value === 'market' || !quantity.value || quantity.value <= 0) {
    return 0;
  }
  return price.value * quantity.value;
});

// --- 메소드 (Methods) ---
const formatNumber = (num) => num.toLocaleString('ko-KR');

const changePrice = (amount) => {
  const newPrice = price.value + amount;
  if (newPrice > 0) {
    price.value = newPrice;
  }
};

const changeQuantity = (amount) => {
  const newQuantity = (quantity.value || 0) + amount;
   if (newQuantity >= 0) {
    quantity.value = newQuantity;
  }
};

const setQuantityByPercent = (percent) => {
  if (price.value > 0) {
    const maxQuantity = Math.floor(availableFunds.value / price.value);
    quantity.value = Math.floor(maxQuantity * percent);
  }
};

</script>

<style scoped>
.place-order-card {
  background-color: #fff;
  border: 1px solid #e9ecef;
  border-radius: 16px;
  padding: 24px;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
  flex: 2;
}
.card-title {
  font-size: 22px;
  font-weight: 600;
  margin: 0 0 24px 0;
}
.form-section {
  margin-bottom: 24px;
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
  padding: 12px;
  border: 1px solid #dee2e6;
  background-color: #f8f9fa;
  font-size: 15px;
  cursor: pointer;
  transition: all 0.2s;
}
.btn-group button:first-child {
  border-radius: 8px 0 0 8px;
  border-right: none;
}
.btn-group button:last-child {
  border-radius: 0 8px 8px 0;
}
.btn-group button.active {
  background-color: #4c6ef5;
  color: white;
  border-color: #4c6ef5;
}
/* 두 번째 버튼 그룹 활성 스타일 오버라이드 */
.form-section:nth-of-type(2) .btn-group button.active {
  background-color: #fff;
  color: #343a40;
  border-color: #495057;
  font-weight: 600;
}

.input-group {
  display: flex;
  align-items: center;
  width: 100%;
  margin-top: 12px;
  border: 1px solid #dee2e6;
  border-radius: 8px;
  overflow: hidden;
}
.control-btn {
  background-color: #f8f9fa;
  border: none;
  font-size: 20px;
  padding: 10px 16px;
  cursor: pointer;
  color: #495057;
}
.price-input, .quantity-input {
  flex-grow: 1;
  border: none;
  text-align: center;
  font-size: 16px;
  padding: 12px 0;
  width: 100%;
  -moz-appearance: textfield; /* Firefox */
}
input::-webkit-outer-spin-button,
input::-webkit-inner-spin-button {
  -webkit-appearance: none;
  margin: 0;
}


.percent-group {
  display: flex;
  justify-content: space-between;
  margin-top: 12px;
  gap: 8px;
}
.percent-group button {
  flex: 1;
  background-color: #f1f3f5;
  border: 1px solid #f1f3f5;
  border-radius: 8px;
  padding: 10px;
  font-size: 14px;
  cursor: pointer;
}
.info-section {
  margin: 32px 0;
}
.info-row {
  display: flex;
  justify-content: space-between;
  font-size: 15px;
  color: #495057;
  margin-bottom: 12px;
}
.info-row .amount {
  font-weight: 600;
  color: #212529;
}

.submit-btn {
  width: 100%;
  background-color: #fa5252;
  color: white;
  border: none;
  border-radius: 8px;
  padding: 16px;
  font-size: 16px;
  font-weight: 600;
  cursor: pointer;
}
</style>