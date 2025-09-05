<script setup>
import { ref } from 'vue';

const activeTab = ref('buy'); // 'buy' 또는 'sell'
const quantity = ref(0);
const price = ref(71200);

const formatPrice = (num) => num.toLocaleString();

const increaseQuantity = () => quantity.value++;
const decreaseQuantity = () => {
  if (quantity.value > 0) quantity.value--;
};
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
        <label>구매 가격</label>
        <span>{{ formatPrice(price) }}원</span>
      </div>
      <div class="form-row">
        <label>수량</label>
        <div class="quantity-control">
          <button @click="decreaseQuantity">-</button>
          <input type="number" v-model="quantity" placeholder="수량 입력">
          <button @click="increaseQuantity">+</button>
        </div>
      </div>
      <div class="percentage-buttons">
        <button>10%</button>
        <button>25%</button>
        <button>50%</button>
        <button>최대</button>
      </div>
      <hr class="divider" />
      <div class="form-row total">
        <label>구매가능 금액</label>
        <span>0원</span>
      </div>
      <div class="form-row total">
        <label>총 주문 금액</label>
        <span>{{ formatPrice(price * quantity) }}원</span>
      </div>
    </div>
    <button class="submit-button">{{ activeTab === 'buy' ? '구매하기' : '판매하기' }}</button>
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
.tabs button { flex: 1; padding: 10px; border: none; background-color: transparent; font-size: 14px; border-radius: 6px; cursor: pointer; }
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
.percentage-buttons { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; }
.percentage-buttons button { background: #F7F8FA; border: 1px solid #E4E5E7; border-radius: 6px; padding: 8px; cursor: pointer; }
.divider { border: none; border-top: 1px solid #F0F2F5; margin: 12px 0; }
.form-row.total label { font-size: 13px; }
.form-row.total span { font-size: 16px; }
.submit-button { width: 100%; padding: 14px; background-color: #D64545; color: white; border: none; border-radius: 8px; font-size: 16px; font-weight: 700; cursor: pointer; margin-top: 16px; }
</style>