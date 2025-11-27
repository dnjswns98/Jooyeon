import { defineStore } from 'pinia';
import http from '../api/axios';

export const useChatbotStore = defineStore('chatbot', {
  state: () => ({
    isOpen: false,
    isMinimized: false, // New state for minimization
    messages: [],
    currentMessage: '',
    isLoading: false,
    x: window.innerWidth - 670, // Default right position (350px width + 20px right margin)
    y: window.innerHeight - 720, // Default bottom position (500px height + 20px bottom margin)
  }),
  actions: {
    setChatbotPosition(newX, newY) {
      this.x = newX;
      this.y = newY;
    },
    openChatbot() {
      this.isOpen = true;
      this.isMinimized = false; // Always open full panel initially
    },
    closeChatbot() {
      this.isOpen = false;
      this.isMinimized = false; // Reset minimization state on close
      this.currentMessage = '';
    },
    minimizeChatbot() {
      this.isMinimized = true;
    },
    restoreChatbot() {
      this.isMinimized = false;
    },
    async sendMessage(messageText = this.currentMessage) {
      if (!messageText.trim() || this.isLoading) return;

      // 1. 사용자 메시지는 기존 구조 유지
      const userMessage = { type: 'text', data: { text: messageText }, sender: 'user' };
      this.messages.push(userMessage);
      this.currentMessage = '';
      this.isLoading = true;

      try {
        const response = await http.post('/api/v1/chat/chatbot', { message: messageText });
        
        // 2. 봇 메시지는 백엔드 응답 전체를 data에 저장
        const botMessage = { type: response.data.response_type, data: response.data, sender: 'bot' };
        this.messages.push(botMessage);

      } catch (error) {
        console.error('Error sending message to chatbot:', error);
        const errorData = { text: '챗봇과 연결에 실패했습니다.' };
        this.messages.push({ type: 'error', data: errorData, sender: 'bot' });
      } finally {
        this.isLoading = false;
      }
    },
  },
});
