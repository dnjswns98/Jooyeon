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
  padding: 24px;
  border-radius: 16px; /* More pronounced rounded corners */
  background-color: #ffffff;
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.08); /* Slightly stronger, but still soft shadow */
  margin-top: 24px;
  font-family: 'Noto Sans KR', 'Apple SD Gothic Neo', 'Malgun Gothic', sans-serif;
  color: #333333;
  line-height: 1.6;
}

.panel-title {
  font-size: 26px; /* Larger, more impactful title */
  font-weight: 700;
  margin-bottom: 28px; /* More vertical space */
  color: #1a1a1a;
  text-align: center;
}

.unit-selector {
  margin-bottom: 24px;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
}

.unit-selector label {
  font-size: 15px;
  font-weight: 500;
  color: #555555;
}

.unit-selector select {
  padding: 9px 14px; /* Increased padding */
  border-radius: 8px; /* Softer corners */
  border: 1px solid #e0e0e0; /* Clean, light border */
  background-color: #f8f8f8; /* Subtle background */
  font-size: 15px;
  color: #333333;
  cursor: pointer;
  appearance: none; /* Remove default select arrow */
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' viewBox='0 0 24 24' fill='none' stroke='%23888' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpolyline points='6 9 12 15 18 9'%3E%3C/polyline%3E%3C/svg%3E");
  background-repeat: no-repeat;
  background-position: right 8px center;
  background-size: 16px;
  transition: border-color 0.2s ease-in-out, box-shadow 0.2s ease-in-out;
}

.unit-selector select:hover {
  border-color: #b0b0b0;
}

.unit-selector select:focus {
  outline: none;
  border-color: #007bff; /* Accent color on focus */
  box-shadow: 0 0 0 3px rgba(0, 123, 255, 0.25);
}

.loading-indicator,
.error-message,
.no-results {
  text-align: center;
  padding: 24px;
  font-size: 16px;
  color: #666666;
  background-color: #f5f5f5;
  border-radius: 12px;
  margin-top: 20px;
}

.error-message {
  color: #e74c3c;
  background-color: #ffebee;
}

.statement-table-container {
  overflow-x: auto;
  border: 1px solid #e0e0e0;
  border-radius: 12px;
  box-shadow: inset 0 0 8px rgba(0, 0, 0, 0.02); /* Inner shadow for depth */
}

.statement-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14.5px;
  min-width: 700px; /* Ensure table doesn't get too small on narrow screens */
}

.statement-table th,
.statement-table td {
  border: none; /* Remove internal borders for cleaner look */
  padding: 14px 16px; /* Increased padding */
  text-align: right;
}

.statement-table th {
  background-color: #f0f2f5; /* Slightly darker header background */
  font-weight: 600;
  text-align: center;
  color: #555555;
  white-space: nowrap;
  border-bottom: 1px solid #d0d0d0; /* Separator for header */
}

.statement-table tbody tr {
  border-bottom: 1px solid #f0f0f0; /* Light separator between rows */
}

.statement-table tbody tr:last-child {
  border-bottom: none; /* No border for the last row */
}

.statement-table tbody tr:nth-child(even) {
  background-color: #fcfcfc;
}

.statement-table tbody tr:hover {
  background-color: #f5faff; /* More noticeable, but still subtle hover */
  cursor: default;
}

.statement-table td:first-child {
  text-align: left;
  font-weight: 500;
  background-color: #fcfcfc; /* Consistent with even rows, or slightly different */
  color: #444444;
  position: sticky;
  left: 0;
  z-index: 1;
  border-right: 1px solid #e0e0e0; /* Separator for sticky column */
}

/* Ensure sticky header background is consistent */
.statement-table th:first-child {
  position: sticky;
  left: 0;
  z-index: 2;
  background-color: #f0f2f5;
  border-right: 1px solid #d0d0d0; /* Separator for sticky header */
}

/* Highlight key metrics (example, adjust keys as needed) */
.statement-table tbody tr:has(td:first-child:contains('매출액')) td,
.statement-table tbody tr:has(td:first-child:contains('영업이익')) td,
.statement-table tbody tr:has(td:first-child:contains('당기순이익')) td,
.statement-table tbody tr:has(td:first-child:contains('자산총계')) td,
.statement-table tbody tr:has(td:first-child:contains('부채총계')) td,
.statement-table tbody tr:has(td:first-child:contains('자본총계')) td {
  font-weight: 600;
  background-color: #f9f9f9; /* Subtle highlight for key rows */
}

.statement-table tbody tr:has(td:first-child:contains('매출액')) td:first-child,
.statement-table tbody tr:has(td:first-child:contains('영업이익')) td:first-child,
.statement-table tbody tr:has(td:first-child:contains('당기순이익')) td:first-child,
.statement-table tbody tr:has(td:first-child:contains('자산총계')) td:first-child,
.statement-table tbody tr:has(td:first-child:contains('부채총계')) td:first-child,
.statement-table tbody tr:has(td:first-child:contains('자본총계')) td:first-child {
  background-color: #eef2f7; /* Stronger highlight for key row labels */
}
</style>
