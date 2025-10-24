<template>
  <div class="loading-overlay">
    <div class="loading-content">
      <div class="chart-icon">
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M3 3v18h18" class="grid-line"/>
          <path d="m18.7 8.3-4.5 4.5-2.5-2.5-4.2 4.2" class="chart-line"/>
        </svg>
      </div>
      <p class="loading-text">시장 데이터를 불러오는 중...</p>
      <div class="loading-bar-container">
        <div class="loading-bar"></div>
      </div>
      <p class="sub-text">최신 정보로 업데이트하고 있습니다.</p>
    </div>
  </div>
</template>

<script setup>
// No script logic needed
</script>

<style scoped>
.loading-overlay {
  position: fixed;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  background-color: #1a1a1a; /* Darker background */
  display: flex;
  justify-content: center;
  align-items: center;
  z-index: 10000;
  color: white;
  text-align: center;
}

.loading-content {
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 80%;
  max-width: 400px;
}

.chart-icon {
  width: 60px;
  height: 60px;
  margin-bottom: 20px;
}

.chart-icon svg {
  width: 100%;
  height: 100%;
}

.grid-line {
    stroke: #34495e;
}

.chart-line {
  animation: chart-pulse 2s ease-in-out infinite;
}

@keyframes chart-pulse {
  0% {
    d: path("m18.7 8.3-4.5 4.5-2.5-2.5-4.2 4.2");
    stroke: #2ecc71;
  }
  50% {
    d: path("m18.7 14.3-4.5-4.5-2.5 2.5-4.2-4.2");
    stroke: #e74c3c;
  }
  100% {
    d: path("m18.7 8.3-4.5 4.5-2.5-2.5-4.2 4.2");
    stroke: #2ecc71;
  }
}

.loading-text {
  font-size: 1.5rem;
  font-weight: bold;
  margin-bottom: 15px;
  color: #ecf0f1;
}

.loading-bar-container {
  width: 100%;
  height: 8px;
  background-color: #34495e;
  border-radius: 4px;
  margin-bottom: 15px;
  overflow: hidden;
}

.loading-bar {
  width: 100%;
  height: 100%;
  background: linear-gradient(90deg, #2ecc71, #27ae60, #2ecc71);
  background-size: 200% 100%;
  border-radius: 4px;
  animation: shimmer 2s infinite;
}

@keyframes shimmer {
  0% {
    background-position: 200% 0;
  }
  100% {
    background-position: -200% 0;
  }
}

.sub-text {
  font-size: 1rem;
  color: #95a5a6;
}
</style>