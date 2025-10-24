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

    <div v-if="!chatbotStore.isMinimized" class="chat-messages" ref="messagesContainer">
      <div class="message bot">
        안녕하세요! 주식 투자 도우미입니다. 궁금한 것이 있으시면 언제든 물어보세요!
      </div>
      <div v-for="(message, index) in chatbotStore.messages" :key="index" :class="['message', message.sender]">
        <!-- User Message -->
        <div v-if="message.sender === 'user'">
          {{ message.data.text }}
        </div>

        <!-- Bot Message -->
        <div v-else>
          <!-- Order Type -->
          <div v-if="message.type === 'order' && message.data.order" class="bot-message-content">
            <strong class="content-title">📈 주문 요청이 처리되었습니다.</strong>
            <p v-if="message.data.message">{{ message.data.message }}</p>
            <p v-else>
              <b>종목:</b> {{ message.data.order.stock_name }} ({{ message.data.order.stock_code }})
              <br><b>수량:</b> {{ message.data.order.quantity }}주
              <br><b>주문:</b> <span :class="message.data.order.order_type">{{ message.data.order.order_type === 'buy' ? '매수' : '매도' }}</span>
            </p>
          </div>

          <!-- Stock Insight Type -->
          <div v-else-if="message.type === 'stock_insight' && message.data.stock_insight" class="bot-message-content">
            <strong class="content-title">🔍 {{ message.data.stock_insight.stock_name }} 분석</strong>
            <p>{{ message.data.message }}</p>
          </div>

          <!-- Glossary Explanation Type -->
          <div v-else-if="message.type === 'glossary_explanation' && message.data.glossary_explanation" class="bot-message-content">
            <strong class="content-title">📖 용어 설명: {{ message.data.glossary_explanation.query }}</strong>
            <p>{{ message.data.message }}</p>
          </div>
          
          <!-- Error Type -->
          <div v-else-if="message.type === 'error'" class="bot-message-content error-message">
             <p>{{ message.data.message || message.data.text }}</p>
          </div>

          <!-- Default Text Type -->
          <div v-else>
            {{ message.data.message || '응답이 없습니다.' }}
          </div>
        </div>
      </div>
        <div v-if="chatbotStore.isLoading" class="message bot typing-indicator">
            <span>.</span><span>.</span><span>.</span>
        </div>
    </div>

    <div v-if="!chatbotStore.isMinimized" class="chat-input-area">
      <div class="input-wrapper">
        <input
          type="text"
          v-model="chatbotStore.currentMessage"
          @keyup.enter="sendMessageAndScroll"
          placeholder="궁금한 것을 물어보세요..."
          :disabled="chatbotStore.isLoading"
        />
        <button class="send-btn" @click="sendMessageAndScroll" :disabled="chatbotStore.isLoading">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="22" y1="2" x2="11" y2="13"></line><polygon points="22 2 15 22 11 13 2 9 22 2"></polygon></svg>
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onUnmounted, watch, nextTick } from 'vue';
import { useChatbotStore } from '../../stores/chatbot';

const chatbotStore = useChatbotStore();
const messagesContainer = ref(null);

const scrollToBottom = () => {
  nextTick(() => {
    if (messagesContainer.value) {
      messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight;
    }
  });
};

const sendMessageAndScroll = () => {
  chatbotStore.sendMessage();
};

watch(() => chatbotStore.messages, () => {
  scrollToBottom();
}, { deep: true });

const isDragging = ref(false);
const startX = ref(0);
const startY = ref(0);
const initialX = ref(0);
const initialY = ref(0);

const startDrag = (e) => {
  if (e.target.closest('.header-right')) return;
  e.preventDefault();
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
  width: 380px;
  height: 550px;
  background-color: #fff;
  border-radius: 12px;
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.1);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  z-index: 1000;
  opacity: 0;
  transition: opacity 0.3s ease-out, height 0.3s ease-out, width 0.3s ease-out;
}

.chatbot-panel.is-open {
  opacity: 1;
}

.chatbot-panel.is-minimized {
  height: 50px;
  width: 250px;
  overflow: hidden;
}

.chatbot-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 16px;
  background-color: #2c3e50; /* Darker Header */
  color: #fff;
  border-top-left-radius: 12px;
  border-top-right-radius: 12px;
  cursor: grab;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.header-right button {
  background: none;
  border: none;
  color: #fff;
  cursor: pointer;
  padding: 4px;
}

.chat-messages {
  flex-grow: 1;
  padding: 16px;
  overflow-y: auto;
  background-color: #f4f6f8; /* Lighter background */
}

.message {
  padding: 10px 14px;
  border-radius: 16px;
  margin-bottom: 10px;
  max-width: 90%;
  word-wrap: break-word;
  line-height: 1.5;
}

.message.user {
  margin-left: auto;
  background-color: #3498db; /* Blue for user */
  color: #fff;
  border-bottom-right-radius: 4px;
}

.message.bot {
  margin-right: auto;
  background-color: #ecf0f1; /* Light gray for bot */
  color: #2c3e50;
  border-bottom-left-radius: 4px;
}

.bot-message-content .content-title {
  display: block;
  font-weight: bold;
  margin-bottom: 8px;
  color: #2c3e50;
}

.bot-message-content p {
  margin: 4px 0;
}

.bot-message-content span.buy {
  color: #e74c3c; /* Red for buy */
  font-weight: bold;
}

.bot-message-content span.sell {
  color: #3498db; /* Blue for sell */
  font-weight: bold;
}

.error-message {
    color: #e74c3c;
}

.typing-indicator {
    padding: 10px 14px;
}
.typing-indicator span {
    height: 8px;
    width: 8px;
    background-color: #bdc3c7;
    border-radius: 50%;
    display: inline-block;
    animation: bounce 1.3s infinite;
}
.typing-indicator span:nth-of-type(2) { animation-delay: 0.15s; }
.typing-indicator span:nth-of-type(3) { animation-delay: 0.3s; }

@keyframes bounce {
    0%, 100% { transform: translateY(0); }
    50% { transform: translateY(-6px); }
}

.chat-input-area {
  padding: 12px 16px;
  border-top: 1px solid #e9ecef;
  background-color: #fff;
}

.input-wrapper {
  display: flex;
  gap: 8px;
}

.input-wrapper input {
  flex-grow: 1;
  border: 1px solid #ced4da;
  border-radius: 20px;
  padding: 10px 16px;
  font-size: 14px;
}

.input-wrapper input:focus {
  outline: none;
  border-color: #80bdff;
  box-shadow: 0 0 0 0.2rem rgba(0, 123, 255, 0.25);
}

.send-btn {
  background-color: #2c3e50;
  border: none;
  border-radius: 50%;
  width: 42px;
  height: 42px;
  display: flex;
  justify-content: center;
  align-items: center;
  cursor: pointer;
  transition: background-color 0.2s;
}

.send-btn:hover {
  background-color: #34495e;
}

.send-btn:disabled {
  background-color: #95a5a6;
  cursor: not-allowed;
}

.send-btn svg {
  width: 20px;
  height: 20px;
  stroke: #fff;
}
</style>
