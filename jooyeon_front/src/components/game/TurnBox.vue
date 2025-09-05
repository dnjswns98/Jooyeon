<script setup>
import { ref, computed } from 'vue';

const currentDate = ref(new Date('2025-08-18'));

const goToNextDay = () => {
  const nextDay = new Date(currentDate.value);
  nextDay.setDate(nextDay.getDate() + 1);
  currentDate.value = nextDay;
};

const formattedDate = computed(() => {
  const month = currentDate.value.getMonth() + 1;
  const day = currentDate.value.getDate();
  return `${month}월 ${day}일`;
});
</script>

<template>
  <div class="turn-container">
    <div class="turn-content">
    <span class="label">턴 진행률</span>
    
    <div class="date-display">
      <span class="date-text">{{ formattedDate }}</span>
    </div>

    <div class="next-day-button" @click="goToNextDay">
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
  background-color: #F9FAFB; 
}
.next-day-button:hover .button-text{
  color: #000; 
}
.next-day-button:hover .icon-wrapper svg path{
  stroke: #000; 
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