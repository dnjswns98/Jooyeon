<template>
  <div class="stock-info-details-panel card">
    <div class="sub-tabs">
      <button
        :class="{ active: selectedSubTab === 'income' }"
        @click="selectedSubTab = 'income'"
      >
        손익계산서
      </button>
      <button
        :class="{ active: selectedSubTab === 'balance' }"
        @click="selectedSubTab = 'balance'"
      >
        대차대조표
      </button>
    </div>

    <div class="sub-tab-content">
      <IncomeStatement v-if="selectedSubTab === 'income'" :stockId="stockId" />
      <BalanceSheet v-else-if="selectedSubTab === 'balance'" :stockId="stockId" />
    </div>
  </div>
</template>

<script setup>
import { ref, watch } from 'vue';
import StockInfo from './StockInfo.vue'; // Existing StockInfo component
import IncomeStatement from './IncomeStatement.vue';
import BalanceSheet from './BalanceSheet.vue';

const props = defineProps({
  stockId: {
    type: String,
    required: true,
  },
  stockData: {
    type: Object,
    required: true,
  },
});

const selectedSubTab = ref('income'); // Default to income statement

// Reset sub-tab when stockId changes
watch(() => props.stockId, () => {
  selectedSubTab.value = 'income';
});
</script>

<style scoped>
.stock-info-details-panel {
  padding: 0;
  border-radius: 0;
  background-color: transparent;
  box-shadow: none;
  margin-top: 0;
  min-height: 641px;
}

.sub-tabs {
  display: flex;
  margin-bottom: 20px;
  border-bottom: 1px solid #e9ecef;
  padding: 0 20px;
}

.sub-tabs button {
  background: none;
  border: none;
  padding: 10px 15px;
  cursor: pointer;
  font-size: 15px;
  font-weight: 500;
  color: #868e96;
  transition: color 0.2s, border-bottom 0.2s;
}

.sub-tabs button.active {
  color: #2b3240;
  font-weight: bold;
  border-bottom: 2px solid #2b3240;
}

.sub-tabs button:hover:not(.active) {
  color: #555;
}

.sub-tab-content {
  padding: 0 20px 20px 20px;
}
</style>
