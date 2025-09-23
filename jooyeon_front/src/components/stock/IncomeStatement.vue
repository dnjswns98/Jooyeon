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
  sales: '매출액',
  operating_profit: '영업이익',
  net_income: '당기순이익',
  // Add more fields as per the actual API response structure
  // Example: eps: 'EPS', per: 'PER', pbr: 'PBR', roe: 'ROE'
};

const fetchData = async () => {
  if (!props.stockId) return;
  loading.value = true;
  error.value = null;
  try {
    const response = await fetchIncomeStatement(props.stockId, selectedUnit.value);
    const data = response.data; // Assuming data is directly the financial statement object

    if (data) {
      statementData.value = data;
      // Extract years/quarters from the first item (e.g., sales) if available
      if (data.sales) {
        years.value = Object.keys(data.sales).sort().reverse(); // Sort to show most recent first
      }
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
  padding: 20px;
  border-radius: 8px;
  background-color: #fff;
  box-shadow: 0 2px 4px rgba(0, 0, 0, 0.05);
  margin-top: 20px; /* Add some space from previous section */
}

.panel-title {
  font-size: 18px;
  font-weight: bold;
  margin-bottom: 15px;
  color: #2b3240;
}

.unit-selector {
  margin-bottom: 15px;
}

.unit-selector label {
  margin-right: 10px;
  font-weight: 500;
}

.unit-selector select {
  padding: 5px 10px;
  border-radius: 4px;
  border: 1px solid #d9e2ef;
}

.loading-indicator,
.error-message,
.no-results {
  text-align: center;
  padding: 15px;
  font-size: 14px;
  color: #555;
}

.error-message {
  color: #d32f2f;
}

.statement-table-container {
  overflow-x: auto;
}

.statement-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

.statement-table th,
.statement-table td {
  border: 1px solid #e9ecef;
  padding: 10px;
  text-align: right;
}

.statement-table th {
  background-color: #f7f8fa;
  font-weight: bold;
  text-align: center;
}

.statement-table tbody tr:nth-child(even) {
  background-color: #fcfcfc;
}

.statement-table td:first-child {
  text-align: left;
  font-weight: 500;
  background-color: #f7f8fa;
}
</style>
