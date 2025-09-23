<template>
  <div
    class="chatbot-panel"
    :class="{ 'is-open': chatbotStore.isOpen, 'is-minimized': chatbotStore.isMinimized }"
    :style="{ transform: `translate(${chatbotStore.x}px, ${chatbotStore.y}px)` }"
  >
    <div class="chatbot-header" @mousedown="startDrag">
      <div class="header-left">
        <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"></path></svg>
        <span>주식 도우미</span>
        <span class="status-dot"></span>
      </div>
      <div class="header-right">
        <button class="header-btn" @click.stop="chatbotStore.isMinimized ? chatbotStore.restoreChatbot() : chatbotStore.minimizeChatbot()">
          <svg v-if="chatbotStore.isMinimized" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="3" width="18" height="18" rx="2" ry="2"></rect></svg>
          <svg v-else width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="5" y1="12" x2="19" y2="12"></line></svg>
        </button>
        <button class="header-btn" @click.stop="chatbotStore.closeChatbot"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18"></line><line x1="6" y1="6" x2="18" y2="18"></line></svg></button>
      </div>
    </div>

    <div v-if="!chatbotStore.isMinimized" class="chat-messages">
      <div class="message welcome-message">
        안녕하세요! 주식 투자 도우미입니다. 궁금한 것이 있으시면 언제든 물어보세요!
      </div>
      <div v-for="(message, index) in chatbotStore.messages" :key="index" :class="['message', message.sender]">
        {{ message.text }}
      </div>
    </div>

    <div v-if="!chatbotStore.isMinimized" class="chat-input-area">
      <div class="suggestions">
<!--        <button class="suggestion-btn" @click="chatbotStore.sendMessage('추천 종목')">추천 종목</button>-->
<!--        <button class="suggestion-btn" @click="chatbotStore.sendMessage('시장 전망')">시장 전망</button>-->
<!--        <button class="suggestion-btn" @click="chatbotStore.sendMessage('투자 전략')">투자 전략</button>-->
      </div>
      <div class="input-wrapper">
        <input
          type="text"
          v-model="chatbotStore.currentMessage"
          @keyup.enter="chatbotStore.sendMessage()"
          placeholder="궁금한 것을 물어보세요..."
        />
        <button class="send-btn" @click="chatbotStore.sendMessage()">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="22" y1="2" x2="11" y2="13"></line><polygon points="22 2 15 22 11 13 2 9 22 2"></polygon></svg>
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue';
import { useChatbotStore } from '../../stores/chatbot';

const chatbotStore = useChatbotStore();

const isDragging = ref(false);
const startX = ref(0);
const startY = ref(0);
const initialX = ref(0);
const initialY = ref(0);

const startDrag = (e) => {
  e.preventDefault(); // Prevent default browser behavior (e.g., text selection)
  isDragging.value = true;
  startX.value = e.clientX;
  startY.value = e.clientY;
  initialX.value = chatbotStore.x;
  initialY.value = chatbotStore.y;
  document.addEventListener('mousemove', doDrag);
  document.addEventListener('mouseup', stopDrag);
};

const doDrag = (e) => {
  if (!isDragging.value) return;
  const dx = e.clientX - startX.value;
  const dy = e.clientY - startY.value;
  chatbotStore.setChatbotPosition(initialX.value + dx, initialY.value + dy);
};

const stopDrag = () => {
  isDragging.value = false;
  document.removeEventListener('mousemove', doDrag);
  document.removeEventListener('mouseup', stopDrag);
};

onUnmounted(() => {
  document.removeEventListener('mousemove', doDrag);
  document.removeEventListener('mouseup', stopDrag);
});
</script>

<style scoped>
.chatbot-panel {
  position: fixed;
  width: 350px;
  height: 500px; /* Default height */
  background-color: #fff;
  border-radius: 12px;
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.1);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  z-index: 1000;
  opacity: 0;
  transition: opacity 0.3s ease-out, height 0.3s ease-out;
}

.chatbot-panel.is-open {
  opacity: 1;
}

.chatbot-panel.is-minimized {
  height: 50px; /* Height of the header */
  overflow: hidden;
}

.chatbot-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 16px;
  background-color: #28a745;
  color: #fff;
  border-top-left-radius: 12px;
  border-top-right-radius: 12px;
  cursor: grab; /* Indicate draggable */
}

.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.header-left svg {
  width: 20px;
  height: 20px;
  stroke: #fff;
}

.status-dot {
  width: 8px;
  height: 8px;
  background-color: #28a745;
  border-radius: 50%;
  border: 1px solid #fff;
}

.header-right button {
  background: none;
  border: none;
  color: #fff;
  cursor: pointer;
  padding: 4px;
}

.header-right svg {
  width: 18px;
  height: 18px;
  stroke: #fff;
}

.chat-messages {
  flex-grow: 1;
  padding: 16px;
  overflow-y: auto;
  background-color: #f8f9fa;
}

.message {
  background-color: #e9ecef;
  padding: 8px 12px;
  border-radius: 8px;
  margin-bottom: 8px;
  max-width: 80%;
  word-wrap: break-word;
}

.message.welcome-message {
  background-color: #d4edda;
  color: #155724;
}

.message.user {
  margin-left: auto;
  background-color: #007bff;
  color: #fff;
}

.message.bot {
  margin-right: auto;
  background-color: #e9ecef;
  color: #212529;
}

.chat-input-area {
  padding: 12px 16px;
  border-top: 1px solid #e9ecef;
  background-color: #fff;
}

.suggestions {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.suggestion-btn {
  background-color: #e9ecef;
  border: 1px solid #dee2e6;
  border-radius: 20px;
  padding: 6px 12px;
  font-size: 13px;
  cursor: pointer;
  transition: background-color 0.2s;
}

.suggestion-btn:hover {
  background-color: #dee2e6;
}

.input-wrapper {
  display: flex;
  gap: 8px;
}

.input-wrapper input {
  flex-grow: 1;
  border: 1px solid #ced4da;
  border-radius: 20px;
  padding: 8px 16px;
  font-size: 14px;
}

.input-wrapper input:focus {
  outline: none;
  border-color: #80bdff;
  box-shadow: 0 0 0 0.2rem rgba(0, 123, 255, 0.25);
}

.send-btn {
  background-color: #28a745;
  border: none;
  border-radius: 50%;
  width: 40px;
  height: 40px;
  display: flex;
  justify-content: center;
  align-items: center;
  cursor: pointer;
  transition: background-color 0.2s;
}

.send-btn:hover {
  background-color: #218838;
}

.send-btn svg {
  width: 20px;
  height: 20px;
  stroke: #fff;
  fill: #fff;
}
</style>
