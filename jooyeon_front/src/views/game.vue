<script setup>
import TurnBox from '@/components/game/TurnBox.vue';
import StockListPanel from '@/components/game/StockListPanel.vue';
import News from '@/components/game/news.vue';
import OrderPanel from '@/components/game/OderPanel.vue';
import PortfolioSummary from '@/components/game/PortfolioSummary.vue';
import StockChartPanel from '@/components/game/StockChartPanel.vue';
</script>

<template>
  <div class="game-layout">
    <div class="left-column">
      <TurnBox />
      <StockListPanel class="stock-list-panel" />
    </div>

    <div class="center-column">
      <div class="placeholder-panel chart-panel">
        <StockChartPanel />
      </div>
      <News />
    </div>

    <div class="right-column">
      <div class="placeholder-panel order-panel">
        <OrderPanel />
      </div>
      <div class="placeholder-panel summary-panel">
        <PortfolioSummary/>
      </div>
    </div>
  </div>
</template>

<style scoped>

.game-layout {
  display: grid;
  
  grid-template-columns: 380px 1fr 380px; 
  gap: 24px; 
  height: 100%; 
  width: 100%;
}


.left-column, .center-column, .right-column {
  display: flex;
  flex-direction: column;
  gap: 24px; 
  height: 100%;
  min-height: 0; 
}

/* --- 각 컴포넌트의 높이 조절 --- */
.stock-list-panel {
  flex-grow: 1; 
}

.chart-panel {
  flex-grow: 1; 
}


.placeholder-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: #F7F8FA;
  border-radius: 12px;
  color: #9CA3AF;
  font-weight: 500;
  width: 100%;
  box-sizing: border-box;
}
.summary-panel {
  min-height: 200px; 
}
</style>