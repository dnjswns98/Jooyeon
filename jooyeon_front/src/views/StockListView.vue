<template>
  <div class="stock-list-page">
    <div class="container">
      <header class="page-header">
        <h1 class="page-title">주식 목록</h1>
        <p class="page-subtitle">국내 주식 시장의 모든 종목을 확인하세요.</p>
      </header>
      <div class="card">
        <div class="table-container">
          <table class="stock-table">
            <thead>
              <tr>
                <th class="align-left">종목명</th>
                <th class="align-right">현재가</th>
                <th class="align-right">등락률</th>
                <th class="align-center">최근 동향</th>
                <th class="align-right">시장</th>
                <th class="align-center">거래</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="stock in stocks" :key="stock.stockCode" class="stock-row" @click="goToStockDetail(stock.stockCode)">
                <td class="align-left">
                  <div class="company-info">
                    <div class="avatar">{{ stock.name.charAt(0) }}</div>
                    <div>
                      <div class="font-semibold">{{ stock.name }}</div>
                      <div class="text-secondary">{{ stock.stockCode }}</div>
                    </div>
                  </div>
                </td>
                <td class="align-right">
                  <div class="font-semibold">₩{{ Number(stock.price).toLocaleString() }}</div>
                </td>
                <td class="align-right">
                  <div :class="stock.isPositive ? 'text-positive' : 'text-negative'">
                    <div>{{ stock.changePercent }}%</div>
                    <div class="text-sm">{{ Number(stock.change).toLocaleString() }}</div>
                  </div>
                </td>
                <td class="align-center">
                  <SparklineChart :data="stock.sparklineData" :is-positive="stock.isPositive" />
                </td>
                <td class="align-right text-secondary">{{ stock.exchangeCode }}</td>
                <td class="align-center">
                  <button class="trade-button" @click="goToStockDetail(stock.stockCode)">거래하기</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="stocks.length === 0 && !loading" class="no-data">데이터를 불러오는 중...</div>
        <div ref="observerElement" class="observer"></div>
        <div v-if="loading" class="loading-container">
          <div class="spinner"></div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue';
import { useRouter } from 'vue-router';
import { useStockListStore } from '@/stores/stockList';
import { storeToRefs } from 'pinia';
import SparklineChart from '@/components/common/SparklineChart.vue';

const stockListStore = useStockListStore();
const { stocks, loading, hasMore } = storeToRefs(stockListStore);
const router = useRouter();

const observerElement = ref(null);
let observer = null;

const goToStockDetail = (stockCode) => {
  router.push(`/stock/${stockCode}/order`);
};

onMounted(() => {
  stockListStore.$reset();
  stockListStore.fetchStocks().then(() => {
    stockListStore.connectWebSocket();
  });

  observer = new IntersectionObserver(
    (entries) => {
      if (entries[0].isIntersecting && hasMore.value && !loading.value) {
        stockListStore.fetchStocks();
      }
    },
    { rootMargin: '400px' }
  );

  if (observerElement.value) {
    observer.observe(observerElement.value);
  }
});

onUnmounted(() => {
  stockListStore.closeWebSocket();
  if (observer) {
    observer.disconnect();
  }
});
</script>

<style scoped>
.stock-list-page {
  --primary-color: #4f46e5;
  --positive-color: #10b981;
  --negative-color: #f43f5e;
  --background-color: #f7f8fa;
  --card-background-color: #ffffff;
  --text-primary: #1e293b;
  --text-secondary: #64748b;
  --border-color: #e2e8f0;

  font-family: 'Inter', sans-serif;
  background-color: var(--background-color);
  min-height: 100vh;
  padding: 48px 0;
}

.container {
  max-width: 1280px;
  margin: 0 auto;
  padding: 0 12px;
}

.page-header {
  margin-bottom: 32px;
}

.page-title {
  font-size: 32px;
  font-weight: 700;
  color: var(--text-primary);
}

.page-subtitle {
  font-size: 16px;
  color: var(--text-secondary);
  margin-top: 8px;
}

.card {
  background-color: var(--card-background-color);
  border-radius: 12px;
  box-shadow: 0 10px 15px -3px rgba(0, 0, 0, 0.07), 0 4px 6px -2px rgba(0, 0, 0, 0.05);
  overflow: hidden;
}

.table-container {
  overflow-x: auto;
}

.stock-table {
  width: 100%;
  border-collapse: collapse;
  color: var(--text-primary);
}

.stock-table th,
.stock-table td {
  padding: 16px 24px;
  border-bottom: 1px solid var(--border-color);
  vertical-align: middle;
  white-space: nowrap;
}

.stock-table thead th {
  position: sticky;
  top: 0;
  z-index: 10;
  background-color: #f1f5f9;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
  text-transform: uppercase;
  letter-spacing: 0.05em;
}

.stock-table tbody tr:last-child td {
  border-bottom: none;
}

.stock-row {
  transition: background-color 0.2s ease-in-out;
}

.stock-row:hover {
  background-color: #f9fafb;
  cursor: pointer;
}

.align-left { text-align: left; }
.align-right { text-align: right; }
.align-center { text-align: center; }

.font-semibold { font-weight: 600; }
.text-sm { font-size: 12px; }
.text-secondary { color: var(--text-secondary); }

.text-positive {
  color: var(--positive-color);
  font-weight: 600;
}

.text-negative {
  color: var(--negative-color);
  font-weight: 600;
}

.company-info {
  display: flex;
  align-items: center;
  gap: 16px;
}

.avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background-color: #e0e7ff;
  color: #4338ca;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  font-size: 16px;
}

.trade-button {
  background-color: var(--primary-color);
  color: white;
  border: none;
  border-radius: 6px;
  padding: 8px 16px;
  font-weight: 600;
  font-size: 14px;
  cursor: pointer;
  transition: background-color 0.2s;
}

.trade-button:hover {
  background-color: #4338ca;
}

.no-data, .observer, .loading-container {
  text-align: center;
  padding: 32px;
  color: var(--text-secondary);
  font-size: 16px;
  height: 80px;
}

.spinner {
  margin: 0 auto;
  width: 40px;
  height: 40px;
  border: 4px solid var(--border-color);
  border-top-color: var(--primary-color);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 768px) {
  .page-title { font-size: 24px; }
  .page-subtitle { font-size: 14px; }
  .stock-table th:nth-child(4),
  .stock-table td:nth-child(4) {
    display: none;
  }
  .stock-table th,
  .stock-table td {
    padding: 12px 16px;
  }
}
</style>