<template>
  <div class="start-game-container">
    <h2>주식 시뮬레이션 게임</h2>
    <p>게임 기록이 없습니다. 새로운 게임을 시작하세요!</p>
    <button @click="emit('startGame')" class="start-button">새 게임 시작</button>
  </div>
</template>

<script setup>
import { defineEmits } from 'vue';

const emit = defineEmits(['startGame']);
</script>

<style scoped>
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
