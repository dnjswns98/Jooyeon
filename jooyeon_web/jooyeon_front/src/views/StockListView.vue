<template>
  <div class="stock-list-page">
    <div class="stock-content">
    <div class="container">
      <header class="page-header">
        <h1 class="page-title">주식 목록</h1>
        <p class="page-subtitle">국내 주식 시장의 모든 종목을 확인하세요.</p>
      </header>

      <div class="card">
        <div class="card-header">
          <div class="search-container">
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 20 20" fill="currentColor" class="search-icon">
              <path fill-rule="evenodd" d="M9 3.5a5.5 5.5 0 100 11 5.5 5.5 0 000-11zM2 9a7 7 0 1112.452 4.391l3.328 3.329a.75.75 0 11-1.06 1.06l-3.329-3.328A7 7 0 012 9z" clip-rule="evenodd" />
            </svg>
            <input type="text" :value="pageSearchKeyword" @input="handleDebouncedSearch" placeholder="종목명 또는 코드로 검색..." class="search-input">
          </div>
        </div>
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
              <tr v-for="stock in stockArray" :key="stock.stockCode" class="stock-row" @click="goToStockDetail(stock)">
                <td class="align-left">
                  <div class="company-info">
                     <div class="avatar-container">
                       <img 
                         v-if="!imageErrors[stock.stockCode]"
                         class="avatar-image" 
                         :src="makeIconUrl(stock.stockCode)"
                         @error="imageErrors[stock.stockCode] = true"
                       />
                       <span v-else class="avatar-fallback">{{ stock.name?.[0] || stock.stockCode?.[0] || 'S' }}</span>
                     </div>
                    <div>
                      <div class="font-semibold">{{ stock.name }}</div>
                      <div class="text-secondary">{{ stock.stockCode }}</div>
                    </div>
                  </div>
                </td>
                <td class="align-right">
                  <div class="font-semibold">
                    <span v-if="stock.price !== null">₩{{ Number(stock.price).toLocaleString() }}</span>
                    <span v-else class="text-secondary">로딩 중...</span>
                  </div>
                </td>
                <td class="align-right">
                  <div v-if="stock.price !== null" :class="getChangeClass(stock)">
                    <div>{{ stock.changePercent }}%</div>
                    <div class="text-sm">{{ Number(stock.change).toLocaleString() }}</div>
                  </div>
                  <div v-else class="text-secondary">
                    <div>-</div>
                    <div class="text-sm">-</div>
                  </div>
                </td>
                <td class="align-center">
                  <SparklineChart :data="stock.sparklineData" :is-positive="stock.isPositive" />
                </td>
                <td class="align-right text-secondary">{{ stock.exchangeCode }}</td>
                <td class="align-center">
                  <button class="trade-button">상세보기</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="stockArray.length === 0 && !loading" class="no-data">데이터를 불러오는 중...</div>
        <div ref="observerElement" class="observer" v-if="hasMore"></div>
        <div v-if="loading" class="loading-container">
          <div class="spinner"></div>
        </div>
      </div>
    </div>
      </div>

  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted, watch, computed } from 'vue';
import { useRoute,useRouter } from 'vue-router';
import { useStockListStore } from '@/stores/stockList';
import { storeToRefs } from 'pinia';
import SparklineChart from '@/components/common/SparklineChart.vue';
import SideBar from '@/components/stock/SideBar.vue';

import { useRecentlyViewedStore } from '@/stores/recentlyViewedStore';

const stockListStore = useStockListStore();
const recentlyViewedStore = useRecentlyViewedStore();
const { stocks, loading, hasMore } = storeToRefs(stockListStore);
const stockArray = computed(() => Array.from(stocks.value.values()));

const imageErrors = ref({});

const route = useRoute();
const router = useRouter();
const observerElement = ref(null);
let observer = null;

const pageSearchKeyword = ref('');
let searchDebounce = null;

function handleDebouncedSearch(e){
  pageSearchKeyword.value = e.target.value;
}

watch(pageSearchKeyword, (val) => {
  if (searchDebounce) clearTimeout(searchDebounce);
  searchDebounce = setTimeout(() => {
    stockListStore.searchStocks(val);
  }, 300); // 300ms debounce
});

onMounted(() => {
  stockListStore.setupListeners(); // Set up the event listener
  stockListStore.subscribeToUpdates(); // Subscribe to data

  const searchQuery = route.query.q;
  if (searchQuery) {
    pageSearchKeyword.value = searchQuery;
    stockListStore.resetAndFetch(searchQuery);
  } else {
    if (stockListStore.stocks.size === 0) {
      stockListStore.resetAndFetch();
    }
  }

  observer = new IntersectionObserver(
    (entries) => {
      if (entries[0].isIntersecting && hasMore.value && !loading.value) {
        stockListStore.fetchStocks(pageSearchKeyword.value);
      }
    },
    { rootMargin: '400px' }
  );

  if (observerElement.value) {
    observer.observe(observerElement.value);
  }
});

watch(() => route.query.q, (newQuery) => {
  const searchQuery = newQuery;
  pageSearchKeyword.value = searchQuery || '';
  stockListStore.resetAndFetch(searchQuery);
});

onUnmounted(() => {
  stockListStore.unsubscribeFromUpdates(); // Unsubscribe from data
  stockListStore.teardownListeners(); // Clean up the listener
  if (observer) {
    observer.disconnect();
  }
});

const goToStockDetail = (stock) => {
  recentlyViewedStore.addStock(stock);
  router.push(`/stock/${stock.stockCode}/order`);
};



function makeIconUrl(code, size = 64) {
  if (!code) return "";
  const inner = `https://static.toss.im/png-icons/securities/icn-sec-fill-${code}.png`;
  return `https://thumb.tossinvest.com/image/resized/${size}x0/${encodeURIComponent(inner)}`;
}

// 등락률과 등락금액이 모두 0인 경우 회색으로 표시
function getChangeClass(stock) {
  // 등락률을 숫자로 변환 (문자열 "0.00%" 또는 숫자 0 모두 처리)
  const changePercentNum = typeof stock.changePercent === 'string' 
    ? parseFloat(stock.changePercent.replace('%', '')) 
    : Number(stock.changePercent);
  const changeNum = Number(stock.change);
  
  // 등락률이 0.00%이고 등락금액이 0인 경우 회색
  if (changePercentNum === 0 && changeNum === 0) {
    return 'text-neutral';
  }
  // 등락률이 음수인 경우 파란색
  if (changePercentNum < 0) {
    return 'text-negative';
  }
  // 등락률이 양수인 경우 빨간색
  return 'text-positive';
}

</script>

<style scoped>
:root {
  --primary-color: #4338ca;
  --positive-color: #16a34a;
  --negative-color: #dc2626;
  --background-color: #f1f5f9;
  --card-background-color: #ffffff;
  --text-primary: #1e293b;
  --text-secondary: #475569;
  --text-tertiary: #94a3b8;
  --border-color: #e2e8f0;
}

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
.stock-list-page {
  display: flex;
  justify-content: center;
  background-color: #f7f8fa;
  padding: 48px 10px;

  gap: 2rem;
}

.sidebar-container {
  flex-shrink: 0;
}

.stock-content {
  flex-grow: 1;
  max-width: 1280px;
}

.container {
  width: 100%;
  margin: 0 auto;
  padding: 0;
}

.page-header {
  margin-bottom: 24px;
}

.page-title {
  font-size: 30px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.025em;
}

.page-subtitle {
  font-size: 16px;
  color: var(--text-secondary);
  margin-top: 4px;
}

.card {
  background-color: var(--card-background-color);
  border-radius: 12px;
  box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05), 0 2px 4px -2px rgba(0,0,0,0.05);
  border: 1px solid var(--border-color);
  overflow: hidden;
}

.card-header {
  padding: 16px 24px;
  border-bottom: 1px solid var(--border-color);
  background-color: #fcfdff;
}

.search-container {
  position: relative;
}

.search-icon {
  position: absolute;
  left: 14px;
  top: 50%;
  transform: translateY(-50%);
  width: 20px;
  height: 20px;
  color: var(--text-tertiary);
}

.search-input {
  box-sizing: border-box;
  width: 100%;
  padding: 10px 16px 10px 42px;
  border-radius: 8px;
  border: 1px solid #dde2e7;
  background-color: var(--card-background-color);
  font-size: 15px;
  font-weight: 500;
  color: var(--text-primary);
  transition: border-color 0.2s, box-shadow 0.2s;
}

.search-input::placeholder {
  color: var(--text-tertiary);
  font-weight: 400;
}

.search-input:focus {
  outline: none;
  border-color: var(--primary-color);
  box-shadow: 0 0 0 3px rgba(67, 56, 202, 0.15);
}

.table-container {
  overflow-x: auto;
  overflow-y: hidden;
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
  background-color: #f8fafc;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-secondary);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.stock-table tbody tr {
  animation: fadeInUp 0.5s ease-out forwards;
  opacity: 0;
}

.stock-table tbody tr:nth-child(even) {
  background-color: #fafcff;
}

.stock-table tbody tr:last-child td {
  border-bottom: none;
}

.stock-row:hover {
  background-color: #f4f4f5 !important;
  cursor:pointer;
}

.align-left { text-align: left; }
.align-right { text-align: right; }
.align-center { text-align: center; }

.font-semibold { font-weight: 400; }
.text-sm { font-size: 12px; }
.text-secondary { color: var(--text-secondary); }

.text-positive {
  color: #dc2626;
  font-weight: 600;
}

.text-negative {
  color: #2563eb;
  font-weight: 600;
}

.text-neutral {
  color: #787878;
  font-weight: 600;
}

.company-info {
  display: flex;
  align-items: center;
  gap: 16px;
}
.avatar-container {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background-color: #eef2ff;
  color: var(--primary-color);
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  font-size: 15px;
  border: 1px solid #e0e7ff;
  overflow: hidden;
}

.avatar-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 50%;
}

.avatar-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: #eef2ff;
  color: var(--primary-color);
  font-weight: 600;
  font-size: 15px;
  border-radius: 50%;
}

.trade-button {
  background-color: var(--card-background-color);
  color: var(--text-secondary);
  border: 1px solid var(--border-color);
  border-radius: 6px;
  padding: 6px 14px;
  font-weight: 600;
  font-size: 14px;
  cursor: pointer;
  transition: all 0.2s;
  box-shadow: 0 1px 2px rgba(0,0,0,0.05);
}

.trade-button:hover {
  box-shadow: 2px 4px 6px -1px rgba(0, 0, 0, 0.1), 0 2px 4px -2px rgba(0, 0, 0, 0.1);
  background-color: #F1F5E5;
  border-color: #d1d5db;
  color: var(--text-primary);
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
  width: 36px;
  height: 36px;
  border: 4px solid #e0e7ff;
  border-top-color: var(--primary-color);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

/* @media (max-width: 1500px) {
  .sidebar-container {
    display: none;
  }
} */

@media (max-width: 768px) {
  .container { padding: 0 16px; }
  .page-title { font-size: 24px; }
  .page-subtitle { font-size: 14px; }
  .card-header { padding: 12px; }
  .stock-table th:nth-child(4),
  .stock-table td:nth-child(4),
  .stock-table th:nth-child(5),
  .stock-table td:nth-child(5) {
    display: none;
  }
  .stock-table th,
  .stock-table td {
    padding: 12px 16px;
  }
}
</style>