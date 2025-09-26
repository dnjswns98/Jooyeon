<script setup>
import { computed } from 'vue';
import { useGameStore } from '@/stores/game';
import { nextTurn, getNewsForCurrentTurn } from '@/api/game/gameApi';
import { useToastStore } from '@/stores/toast';

const gameStore = useGameStore();
const toastStore = useToastStore();

const date = computed(() => gameStore.currentTurnDate);

const formattedDate = computed(() => {
  if (!date.value) return '-';
  const d = new Date(date.value);
  const month = d.getMonth() + 1;
  const day = d.getDate();
  return `${month}월 ${day}일`;
});

const handleNextTurn = async () => {
  gameStore.startLoading();
  try {
    const nextTurnResponse = await nextTurn();
    const newDate = nextTurnResponse.data.turnDate;
    gameStore.setCurrentTurnDate(newDate);

    const newsResponse = await getNewsForCurrentTurn();
    if (newsResponse.data && newsResponse.data.length > 0) {
        gameStore.setNextTurnNews(newsResponse.data);
        gameStore.openNextTurnNewsModal();
    }

    // Refresh all game data in parallel and increment turn counter
    await Promise.all([
        gameStore.fetchPortfolioData(),
        gameStore.fetchNewsArchive(),
        gameStore.fetchStockList()
    ]);
    gameStore.incrementTurnCounter();

    toastStore.showToast(`${formattedDate.value}으로 이동했습니다.`, 'success');
  } catch (error) {
    console.error("Failed to go to next turn:", error);
    toastStore.showToast('다음 턴으로 진행 중 오류가 발생했습니다.', 'error');
  } finally {
    gameStore.finishLoading();
  }
};

</script>

<template>
  <div class="turn-container">
    <div class="turn-content">
      <span class="label">현재 날짜</span>
      <div class="date-display">
        <span class="date-text">{{ formattedDate }}</span>
      </div>
      <div class="next-day-button" @click="handleNextTurn">
        <div class="icon-wrapper">
          <svg xmlns="http://www.w3.org/2000/svg" width="17" height="16" viewBox="0 0 17 16" fill="none">
            <path d="M4.67969 2L14.013 8L4.67969 14V2Z" stroke="white" stroke-width="1.33333" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
        </div>
        <span class="button-text">다음 턴</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.turn-container {
    max-width: 380px;
    display: flex;
    justify-content: center;
    border-radius: 12px;
    align-items: center;
    border: 1px solid #E4E5E7;
    background: #F7F8FA;
    box-shadow: 0 1px 2px -1px rgba(0, 0, 0, 0.10), 0 1px 3px 0 rgba(0, 0, 0, 0.10);
}
.turn-content{
    display: flex;
    align-items: center;
    gap: 1.0em;
    padding: 0.75em 2.5em;
}
.label {
  color: #1E2939;
text-align: center;
font-family: "Noto Sans KR";
font-size: 1em;
font-style: normal;
font-weight: 700;
}

.date-display {
    border-radius: 4px;
    background-color: #000;
    padding: 0.75em 1.0em;
    box-shadow: 0 2px 4px rgba(0, 0, 0, 0.15);
}

.date-text {
    color: #FFF;
    text-align: center;
    font-family: Geist;
    font-size: 1em;
    font-style: normal;
    font-weight: 700;
    white-space: nowrap;
}

.next-day-button {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 0.75em 1.0em;
  background-color: #000;
  border-radius: 4px;
  cursor: pointer;
  transition: background-color 0.2s;
  box-shadow: 0 2px 4px rgba(0, 0, 0, 0.15);
}

.next-day-button:hover {
  background-color: #333; 
}
.next-day-button:hover .button-text{
  color: #FFF; 
}
.next-day-button:hover .icon-wrapper svg path{
  stroke: #FFF; 
}
.icon-wrapper {
  display:flex;
  align-items:center;
}

.button-text {
  font-family: "Noto Sans KR";
  font-size : 1em;
  font-weight: 700;
  color: #FFF; 
}
</style>
