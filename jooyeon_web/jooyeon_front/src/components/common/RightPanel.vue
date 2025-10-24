<template>
  <div class="right-panel-content">
    <div class="panel-header">
      <h3>{{ uiStore.activePanel }}</h3>
    </div>
    <div class="panel-body" ref="panelBodyRef">
      <!-- Content for '내 투자' -->
      <MyInvestmentPanel v-if="uiStore.activePanel === '내 투자'" />
      <!-- Content for '실시간' -->
      <RealtimeStockPanel v-else-if="uiStore.activePanel === '실시간'" />
      <!-- Content for '최근 본' -->
      <RecentlyViewedPanel v-else-if="uiStore.activePanel === '최근 본'" />
      <!-- Placeholder for other panels -->
      <div v-else class="content-section">
        <div class="no-content">
          <p>{{ uiStore.activePanel }} 정보를 불러올 수 없습니다.</p>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted, nextTick } from 'vue'; // Added ref, onMounted, onUnmounted, nextTick
import { useUiStore } from '@/stores/ui';
import { useRealtimeStockStore } from '@/stores/stock/realtimeStockStore'; // Imported realtimeStockStore
import { storeToRefs } from 'pinia'; // Imported storeToRefs

import MyInvestmentPanel from '@/components/stock/MyInvestmentPanel.vue';
import RealtimeStockPanel from '@/components/stock/RealtimeStockPanel.vue';
import RecentlyViewedPanel from '@/components/stock/RecentlyViewedPanel.vue';

const uiStore = useUiStore();
const realtimeStockStore = useRealtimeStockStore(); // Initialized realtimeStockStore
const { loading, hasMore } = storeToRefs(realtimeStockStore); // Destructure loading and hasMore

const panelBodyRef = ref(null); // Ref for the panel-body

const handleScroll = () => {
  const container = panelBodyRef.value;
  if (container && uiStore.activePanel === '실시간') { // Only load more if RealtimeStockPanel is active
    const { scrollTop, scrollHeight, clientHeight } = container;
    if (scrollTop + clientHeight >= scrollHeight - 50 && !loading.value && hasMore.value) {
      realtimeStockStore.loadMoreStocks();
    }
  }
};

onMounted(() => {
  // Ensure DOM is updated before attaching scroll listener
  nextTick(() => {
    if (panelBodyRef.value) {
      panelBodyRef.value.addEventListener('scroll', handleScroll);
    }
  });
});

onUnmounted(() => {
  if (panelBodyRef.value) {
    panelBodyRef.value.removeEventListener('scroll', handleScroll);
  }
});
</script>

<style scoped>
.right-panel-content {
  width: 100%;
  height: 100%;
  background-color: #ffffff;
  border-left: 1px solid #e9ecef;
  box-shadow: -2px 0 8px rgba(0,0,0,0.1);
  display: flex;
  flex-direction: column;
}

.panel-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid #f1f3f5;
  flex-shrink: 0;
}

.panel-header h3 {
  font-size: 18px;
  font-weight: 600;
  margin: 0;
}

.close-btn {
  background: none;
  border: none;
  font-size: 16px;
  cursor: pointer;
  color: #868e96;
}

.panel-body {
  padding: 20px;
  overflow-y: auto;
  flex-grow: 1;
}

.filter-buttons {
  display: flex;
  gap: 8px;
  margin-bottom: 24px;
}

.filter-buttons button {
  background-color: #f1f3f5;
  border: none;
  border-radius: 16px;
  padding: 6px 12px;
  font-size: 13px;
  cursor: pointer;
}

.filter-buttons button.active {
  background-color: #e9ecef;
  font-weight: 600;
}

.no-content {
  text-align: center;
  padding-top: 80px;
  color: #868e96;
}

.no-content .icon-placeholder {
  width: 48px;
  height: 48px;
  background-color: #f1f3f5;
  border-radius: 8px;
  margin: 0 auto 16px;
}
</style>