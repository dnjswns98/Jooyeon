<template>
  <footer class="footer-bar">
    <div class="footer-content">
      <span>투자 유의사항</span>
      <span class="stock-item">일일변동률 <span class="negative">-0.6%</span></span>
      <span class="stock-item">코스피 <span class="positive">+0.16%</span></span>
      <span class="stock-item">코스닥 <span class="negative">-0.29%</span></span>
      <span class="stock-item">나스닥 <span class="positive">+0.87%</span></span>
      <span class="stock-item">S&P 500 <span class="positive">+0.46%</span></span>
    </div>
  </footer>
</template>

<script setup>
</script>

<style scoped>
.footer-bar {
  background-color: #343a40;
  color: #ced4da;
  padding: 10px 24px;
  font-size: 12px;
  box-shadow: 0 -2px 5px rgba(0, 0, 0, 0.1);
}

.footer-content {
  display: flex;
  align-items: center;
  gap: 16px;
  max-width: 1200px; /* 메인 컨텐츠와 너비 맞춤 */
  margin: 0 auto; /* 중앙 정렬 */
}

.stock-item {
  display: flex;
  align-items: center;
  gap: 4px;
}

.positive {
  color: #0d6efd; /* 이미지와 유사한 파란색 상승 */
  font-weight: 500;
}

.negative {
  color: #dc3545; /* 이미지와 유사한 빨간색 하락 */
  font-weight: 500;
}
</style>