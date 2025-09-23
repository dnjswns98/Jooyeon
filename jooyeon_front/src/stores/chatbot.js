import { defineStore } from 'pinia';
import http from '../api/axios';
import { useUiStore } from './ui';

export const useChatbotStore = defineStore('chatbot', {
  state: () => ({
    isOpen: false,
    isMinimized: false, // New state for minimization
    messages: [],
    currentMessage: '',
    isLoading: false,
    x: window.innerWidth - 370, // Default right position (350px width + 20px right margin)
    y: window.innerHeight - 520, // Default bottom position (500px height + 20px bottom margin)
  }),
  actions: {
    setChatbotPosition(newX, newY) {
      this.x = newX;
      this.y = newY;
    },
    openChatbot() {
      const uiStore = useUiStore();
      if (uiStore.isRightPanelOpen) {
        uiStore.closeRightPanel();
      }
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

      const userMessage = { text: messageText, sender: 'user' };
      this.messages.push(userMessage);
      this.currentMessage = '';
      this.isLoading = true;

      try {
        // Replace with actual chatbot API call
        const response = await http.post('/api/v1/chat/chatbot', { message: messageText });
        const botMessage = { text: response.data.message, sender: 'bot' };
        this.messages.push(botMessage);
      } catch (error) {
        console.error('Error sending message to chatbot:', error);
        this.messages.push({ text: '챗봇과 연결에 실패했습니다.', sender: 'bot' });
      } finally {
        this.isLoading = false;
      }
    },
  },
});