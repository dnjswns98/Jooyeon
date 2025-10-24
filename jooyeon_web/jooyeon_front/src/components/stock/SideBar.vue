<template>
  <aside class="sidebar">
    <div class="sidebar-header">
      <button class="toggle-btn" v-if="!uiStore.isRightPanelOpen"  @click="uiStore.openRightPanel(`내 투자`)">&lt;&lt;</button>
      <button class="toggle-btn" v-if="uiStore.isRightPanelOpen" @click="uiStore.closeRightPanel" >>>  </button>

    </div>
    <nav class="sidebar-nav">
      <ul>
        <li v-for="item in navItems" :key="item.name">
          <a
            href="#"
            class="nav-item"
            :class="{ active: uiStore.isRightPanelOpen && uiStore.activePanel === item.name }"
            @click.prevent="handleNavClick(item)"
          >
            <div class="icon-wrapper" v-html="item.icon"></div>
            <span>{{ item.name }}</span>
          </a>
        </li>
        <li>
          <a
              href="#"
              class="nav-item"
              :class="{ active: chatbotStore.isOpen}"
              @click.prevent="chatbotClick"
          >
            <div class="icon-wrapper">
              <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"></path></svg>`
            </div>
            <span>챗봇</span>
          </a>
        </li>
      </ul>
    </nav>
  </aside>
</template>

<script setup>
import { ref, computed } from 'vue';
import { useUiStore } from '@/stores/ui';
import { useChatbotStore } from '@/stores/chatbot';

const uiStore = useUiStore();
const chatbotStore = useChatbotStore();

const allNavItems = ref([
  {
    name: '내 투자',
    icon: `<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 3v18h18"/><path d="M18.7 8l-5.1 5.2-2.8-2.7L7 14.3"/></svg>`,
  },
  {
    name: '최근 본',
    icon: `<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="4" width="18" height="18" rx="2" ry="2"></rect><line x1="16" y1="2" x2="16" y2="6"></line><line x1="8" y1="2" x2="8" y2="6"></line><line x1="3" y1="10" x2="21" y2="10"></line></svg>`,
  },
  {
    name: '실시간',
    icon: `<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>`,
  },

]);

const navItems = computed(() => allNavItems.value);

const handleNavClick = (item) => {
    uiStore.openRightPanel(item.name);

};

function chatbotClick() {
  chatbotStore.isOpen ? chatbotStore.closeChatbot() : chatbotStore.openChatbot();
}
</script>

<style scoped>
.sidebar {
  background-color: #F7F8FA;
  border: 1px solid #e9ecef;
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 16px 8px;
  z-index: 1001; /* Should be on top of the panel */
}
.sidebar-header {
  margin-bottom: 24px;
}
.toggle-btn {
  background: none;
  border: none;
  color: #adb5bd;
  cursor: pointer;
  font-size: 16px;
}
.sidebar-nav ul {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.nav-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-decoration: none;
  color: #868e96;
  font-size: 12px;
  font-weight: 500;
  width: 64px;
  height: 64px;
  border-radius: 12px;
  transition: background-color 0.2s ease-in-out;
}
.nav-item.active {
  background-color: #e9edf2;
  color: #212529;
}
.icon-wrapper {
  height: 24px;
  margin-bottom: 4px;
}
:deep(svg) {
  width: 24px;
  height: 24px;
}
</style>