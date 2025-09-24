<template>
  <div class="financial-statement-panel card">
    <h3 class="panel-title">손익계산서</h3>

    <div class="unit-selector">
      <label for="income-unit">단위:</label>
      <select id="income-unit" v-model="selectedUnit" @change="fetchData">
        <option value="0">년</option>
        <option value="1">분기</option>
      </select>
    </div>

    <div v-if="loading" class="loading-indicator">손익계산서를 불러오는 중...</div>
    <div v-else-if="error" class="error-message">오류: {{ error.message }}</div>
    <div v-else-if="!statementData || Object.keys(statementData).length === 0" class="no-results">
      <p>손익계산서 정보가 없습니다.</p>
    </div>
    <div v-else class="statement-table-container">
      <table class="statement-table">
        <thead>
          <tr>
            <th>항목</th>
            <th v-for="(year, index) in years" :key="index">{{ year }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(label, key) in labels" :key="key">
            <td>{{ label }}</td>
            <td v-for="(year, index) in years" :key="index">
              {{ formatValue(statementData[key] ? statementData[key][year] : null) }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { ref, watch, onMounted } from 'vue';
import { fetchIncomeStatement } from '@/api/stock/financialApi';

const props = defineProps({
  stockId: {
    type: String,
    required: true,
  },
});

const statementData = ref(null);
const loading = ref(false);
const error = ref(null);
const selectedUnit = ref('0'); // Default to yearly
const years = ref([]); // To store available years/quarters

// Define labels for the rows based on typical income statement items
const labels = {
  sale_account: '매출액',
  sale_cost: '매출원가',
  sale_totl_prfi: '매출총이익',
  bsop_prti: '영업이익',
  thtr_ntin: '당기순이익',
  // Add more fields if needed, handling '99.99' values as null
  // depr_cost: '감가상각비',
  // sell_mang: '판매비와관리비',
  // bsop_non_ernn: '영업외수익',
  // bsop_non_expn: '영업외비용',
  // op_prfi: '법인세비용차감전순이익',
  // spec_prfi: '특별이익',
  // spec_loss: '특별손실',
};

const fetchData = async () => {
  if (!props.stockId) return;
  loading.value = true;
  error.value = null;
  try {
    const response = await fetchIncomeStatement(props.stockId, selectedUnit.value);
    const apiData = response.data.output; // Access the 'output' array
    console.log()
    if (apiData && apiData.length > 0) {
      const processedData = {};
      const extractedYears = new Set();

      // Initialize processedData with empty objects for each label key
      for (const key in labels) {
        processedData[key] = {};
      }

      apiData.forEach(item => {
        const yearMonth = item.stac_yymm;
        extractedYears.add(yearMonth);

        for (const key in labels) {
          const apiValue = item[key];
          // Convert '99.99' to null, otherwise parse as float
          const value = apiValue === '99.99' ? null : parseFloat(apiValue);
          processedData[key][yearMonth] = value;
        }
      });

      statementData.value = processedData;
      years.value = Array.from(extractedYears).sort().reverse(); // Sort to show most recent first
    } else {
      statementData.value = null;
      years.value = [];
    }
  } catch (err) {
    console.error('Error fetching income statement:', err);
    error.value = err;
    statementData.value = null;
    years.value = [];
  } finally {
    loading.value = false;
  }
};

const formatValue = (value) => {
  if (value === null || value === undefined) return '-';
  // Assuming values are in KRW and need formatting
  return new Intl.NumberFormat('ko-KR', {
    style: 'currency',
    currency: 'KRW',
    maximumFractionDigits: 0,
  }).format(value);
};

watch(() => props.stockId, () => {
  selectedUnit.value = '0'; // Reset unit when stockId changes
  fetchData();
}, { immediate: true });

watch(selectedUnit, () => {
  fetchData();
});

onMounted(() => {
  fetchData();
});
</script>

<style scoped>
.financial-statement-panel {
  padding: 24px; /* Increased padding */
  border-radius: 12px; /* Softer corners */
  background-color: #ffffff;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.06); /* More subtle shadow */
  margin-top: 20px;
  font-family: 'Noto Sans KR', sans-serif; /* Assuming Noto Sans KR is available or a system font */
  color: #333; /* Darker, but not black, for better readability */
}

.panel-title {
  font-size: 22px; /* Slightly larger title */
  font-weight: 700; /* Bolder */
  margin-bottom: 20px; /* More space below title */
  color: #2c3e50; /* Darker color for emphasis */
  text-align: center; /* Center align title */
}

.unit-selector {
  margin-bottom: 20px; /* More space below selector */
  display: flex;
  align-items: center;
  justify-content: flex-end; /* Align to right */
  gap: 10px; /* Space between label and select */
}

.unit-selector label {
  font-size: 15px;
  font-weight: 500;
  color: #555;
}

.unit-selector select {
  padding: 8px 12px; /* Increased padding */
  border-radius: 6px; /* Softer corners */
  border: 1px solid #dcdcdc; /* Lighter border */
  background-color: #f9f9f9; /* Slightly off-white background */
  font-size: 15px;
  color: #333;
  cursor: pointer;
  transition: border-color 0.2s ease-in-out;
}

.unit-selector select:hover {
  border-color: #a0a0a0;
}

.loading-indicator,
.error-message,
.no-results {
  text-align: center;
  padding: 20px;
  font-size: 16px;
  color: #666;
  background-color: #f0f0f0;
  border-radius: 8px;
  margin-top: 15px;
}

.error-message {
  color: #e74c3c; /* More prominent error color */
  background-color: #ffebee;
}

.statement-table-container {
  overflow-x: auto;
  border: 1px solid #e0e0e0; /* Subtle border around the container */
  border-radius: 8px; /* Match panel border-radius */
}

.statement-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
  min-width: 600px; /* Ensure table doesn't get too small on narrow screens */
}

.statement-table th,
.statement-table td {
  border: 1px solid #eeeeee; /* Very light borders */
  padding: 12px 15px; /* Increased padding */
}

.statement-table th {
  background-color: #f8f8f8; /* Lighter header background */
  font-weight: 600; /* Slightly bolder */
  text-align: center;
  color: #555;
  white-space: nowrap; /* Prevent header text from wrapping */
}

.statement-table tbody tr:nth-child(even) {
  background-color: #fdfdfd; /* Even lighter alternating row */
}

.statement-table tbody tr:hover {
  background-color: #f0f8ff; /* Subtle hover effect */
  cursor: default;
}

.statement-table td:first-child {
  text-align: left;
  font-weight: 500;
  background-color: #fcfcfc; /* Slightly different background for labels */
  color: #444;
  position: sticky; /* Keep first column visible on horizontal scroll */
  left: 0;
  z-index: 1;
}

/* Ensure sticky header background is consistent */
.statement-table th:first-child {
  position: sticky;
  left: 0;
  z-index: 2;
  background-color: #f8f8f8;
}
</style>
