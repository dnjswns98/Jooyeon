<script setup>
import { ref, onMounted } from 'vue';
import { checkGameExists, startGame } from '@/api/game/gameApi';
import { useGameStore } from '@/stores/game';
import TurnBox from '@/components/game/TurnBox.vue';
import StockListPanel from '@/components/game/StockListPanel.vue';
import News from '@/components/game/news.vue';
import OrderPanel from '@/components/game/OrderPanel.vue';
import PortfolioSummary from '@/components/game/PortfolioSummary.vue';
import StockChartPanel from '@/components/game/StockChartPanel.vue';
import NextTurnNewsModal from '@/components/game/NextTurnNewsModal.vue';

const hasGameStarted = ref(false);
const isLoading = ref(true);
const gameStore = useGameStore();

const checkStatus = async () => {
  try {
    const response = await checkGameExists();
    if (response.data) { // Check if date data actually exists
      gameStore.setCurrentTurnDate(response.data);
      hasGameStarted.value = true;
      await gameStore.fetchPortfolioData();
    } else {
      hasGameStarted.value = false;
    }
  } catch (error) {
    if (error.response && error.response.status === 404) {
      hasGameStarted.value = false;
    } else {
      console.error("Failed to check game status:", error);
      hasGameStarted.value = false; // Assume no game on error
    }
  } finally {
    isLoading.value = false;
  }
};

const handleStartGame = async () => {
  try {
    isLoading.value = true;
    await startGame();
    await checkStatus();
  } catch (error) {
    console.error("Failed to start game:", error);
    // Optionally show a toast message here
  } finally {
    isLoading.value = false;
  }
};

onMounted(checkStatus);
</script>

<template>
  <NextTurnNewsModal />
  <div v-if="isLoading" class="loading-container">
    <p>Loading...</p>
  </div>
  <div v-else class="game-view-wrapper">
    <div v-if="hasGameStarted" class="game-layout">
      <div class="left-column">
        <TurnBox />
        <StockListPanel class="stock-list-panel" />
      </div>
      <div class="center-column">
        <div class="placeholder-panel chart-panel">
          <StockChartPanel />
        </div>
        <div class="news-panel">
          <News />
        </div>
      </div>
      <div class="right-column">
        <div class="placeholder-panel order-panel">
          <OrderPanel />
        </div>
        <div class="placeholder-panel summary-panel">
          <PortfolioSummary />
        </div>
      </div>
    </div>
    <div v-else class="start-game-container">
      <h2>주식 시뮬레이션 게임</h2>
      <p>게임 기록이 없습니다. 새로운 게임을 시작하세요!</p>
      <button @click="handleStartGame" class="start-button">새 게임 시작</button>
    </div>
  </div>
</template>

<style scoped>
.game-view-wrapper, .loading-container {
  height: 100%;
}

.game-layout {
  display: grid;
  grid-template-columns: 380px 1fr 380px;
  gap: 24px;
  height: 100%;
}

.left-column, .center-column, .right-column {
  display: flex;
  flex-direction: column;
  gap: 24px;
  min-height: 0;
}

.stock-list-panel {
  flex-grow: 1;
  overflow-y: auto;
}

.chart-panel {
  flex-grow: 1;
}

.news-panel {
  flex: 0 1 350px; /* Do not grow, shrink if needed, start at 350px */
  min-height: 0;
  overflow-y: auto;
  background-color: #FFFFFF;
  border: 1px solid #E4E5E7;
  border-radius: 12px;
}
.placeholder-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: #F7F8FA;
  border-radius: 12px;
  color: #9CA3AF;
  font-weight: 500;
  box-sizing: border-box;
}

.summary-panel {
  min-height: 200px;
}

.start-game-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 100%;
  text-align: center;
}

.start-button {
  margin-top: 24px;
  padding: 12px 24px;
  border: none;
  border-radius: 8px;
  background-color: #4a90e2;
  color: white;
  font-size: 18px;
  font-weight: 700;
  cursor: pointer;
  transition: background-color 0.2s;
}

.start-button:hover {
  background-color: #357abd;
}
</style>
