<script setup>
const formatPrice = (num) => num.toLocaleString() + '원';
</script>

<template>
  <div class="summary-container">
    <div class="return-rate-section">
      <span class="label">수익률</span>
      <span class="rate positive">0.00%</span>
    </div>
    <ul class="asset-details">
      <li><span>평가손익</span><span>{{ formatPrice(0) }}</span></li>
      <li><span>신고가</span><span>{{ formatPrice(0) }}</span></li>
      <li><span>시드머니</span><span>{{ formatPrice(50000000) }}</span></li>
      <li><span>주문가능</span><span>{{ formatPrice(50000000) }}</span></li>
      <li><span>추정자산</span><span>{{ formatPrice(50000000) }}</span></li>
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