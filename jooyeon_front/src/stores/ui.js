import { defineStore } from 'pinia';
import { ref } from 'vue';
import { useChatbotStore } from './chatbot';

export const useUiStore = defineStore('ui', () => {
    const isRightPanelOpen = ref(false);
    const activePanel = ref(''); // e.g., '내 투자', '관심'

    function openRightPanel(panelName) {
        const chatbotStore = useChatbotStore();
        if (chatbotStore.isOpen) {
            chatbotStore.closeChatbot();
        }

        if (isRightPanelOpen.value && activePanel.value === panelName) {
            isRightPanelOpen.value = false;
            activePanel.value = '';
        } else {
            isRightPanelOpen.value = true;
            activePanel.value = panelName;
        }
    }

    function closeRightPanel() {
        isRightPanelOpen.value = false;
        activePanel.value = '';
    }

    return { isRightPanelOpen, activePanel, openRightPanel, closeRightPanel };
});