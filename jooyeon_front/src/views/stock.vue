<template>
  <!-- v-cloak로 Vue 마운트 전 FOUC 방지 -->
  <div v-cloak>
    <!-- ✅ 전체 게이트: 준비되기 전 풀스크린 로더 -->
    <div v-if="!ready" class="boot-loader">
      <div class="spinner" />
      <div class="boot-text">화면 구성 중…</div>
    </div>

    <!-- ✅ 준비되면 전체 UI 한꺼번에 렌더 -->
    <div v-else class="main-container">
      <div class="main-content">
        <div class="stock-container">
          <div class="info-section">
            <StockInfo :stock-data="stockData" />

            <div v-if="loading" class="hint">불러오는 중…</div>
            <div v-else-if="error" class="hint error">에러: {{ error }}</div>

            <InfoTabs />
            <StockChart :symbol="stockData.stockCode" />
            <DailyPriceTable :symbol="stockData.stockCode" />
          </div>
        </div>
        <div class="order">
          <OrderBook :symbol="stockData.stockCode" />
          <OrderPanel :symbol="stockData.stockCode" />
        </div>
      </div>
      <SideBar />
    </div>

    <FooterBar />
  </div>
</template>

<script setup>
import { ref, onMounted, watch, computed, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { useStockStore } from '@/stores/stock/stockInfo'

import StockInfo from '@/components/stock/StockInfo.vue'
import InfoTabs from '@/components/stock/InfoTabs.vue'
import StockChart from '@/components/stock/StockChart.vue'
import DailyPriceTable from '@/components/stock/DailyPriceTable.vue'
import OrderPanel from '@/components/stock/OrderPanel.vue'
import OrderBook from '@/components/stock/OrderBook.vue'
import SideBar from '@/components/stock/SideBar.vue'
import FooterBar from '@/components/stock/FooterBar.vue'

// ✅ 아이콘 URL 생성기
function makeIconUrl(code, size = 50) {
  if (!code) return ''
  const inner = `https://static.toss.im/png-icons/securities/icn-sec-fill-${code}.png`
  return `https://thumb.tossinvest.com/image/resized/${size}x0/${encodeURIComponent(inner)}`
}

// ✅ 이미지 프리로드
function preload(src) {
  return new Promise((resolve) => {
    if (!src) return resolve()
    const img = new Image()
    img.onload = () => resolve()
    img.onerror = () => resolve() // 실패해도 게이트는 열어줌(폴백 표시)
    img.src = src
  })
}

// 1) 더미 기본값
const stockData = ref({
  iconUrl: makeIconUrl('005930'),
  iconInitial: 'S',
  name: '삼성전자',
  stockCode: '005930',
  price: 85000,
  changeAmount: -500,
  changePercent: -0.59,
  marketCap: '507조 5,821억',
  dailyLow: 84500,
  dailyHigh: 85500,
  yearlyLow: 69900,
  yearlyHigh: 96800,
})

// 2) 스토어/라우트
const route = useRoute()
const store = useStockStore()
const loading = computed(() => store.loading)
const error   = computed(() => store.error)

// 3) API 결과를 필요한 필드만 반영(없으면 유지)
function applyApiToUi(dto) {
  if (!dto) return
  stockData.value.name       = dto.name || stockData.value.name
  stockData.value.stockCode  = dto.stockCode || stockData.value.stockCode
  stockData.value.iconInitial =
    (dto.name?.[0] || dto.stockCode?.[0] || stockData.value.iconInitial).toString().toUpperCase()

  stockData.value.iconUrl = makeIconUrl(stockData.value.stockCode)

  stockData.value.exchangeCode = dto.exchangeCode
  stockData.value.stockStatus  = dto.stockStatus
  stockData.value.listDate     = dto.listDate
}

// ✅ 준비 게이트
const ready = ref(false)

// 4) 라우트 코드로 조회 (+ 아이콘 프리로드) 후 게이트 열기
async function loadByRoute() {
  const code = (route.params.stockCode || '').toString()
  if (!code) return

  // 게이트 닫기 (화면 숨김)
  ready.value = false

  await store.fetchStock(code)
  applyApiToUi(store.stock)

  // 이미지/폰트까지 대략 준비
  await Promise.all([
    preload(stockData.value.iconUrl),
    document?.fonts?.ready ?? Promise.resolve(), // 폰트 로딩 대기(지원 브라우저면)
  ])

  // DOM 반영 + 렌더 안정화 후 열기
  await nextTick()
  ready.value = true
}

// stockCode 변경 시 아이콘 URL만 따로 갱신(수동 변경 대비)
watch(() => stockData.value.stockCode, (code) => {
  stockData.value.iconUrl = makeIconUrl(code)
})

onMounted(loadByRoute)
watch(() => route.params.stockCode, loadByRoute)
</script>

<style scoped>
/* v-cloak: Vue 마운트 전 깜빡임 방지 */
[v-cloak] { display: none; }

/* 풀스크린 부팅 로더 */
.boot-loader{
  position: fixed; inset: 0;
  display: flex; flex-direction: column;
  align-items: center; justify-content: center;
  gap: 12px;
  background: #ffffff;
  z-index: 9999;
}
.spinner{
  width: 32px; height: 32px;
  border-radius: 50%;
  border: 3px solid #e5e7eb;
  border-top-color: #111827;
  animation: spin 1s linear infinite;
}
.boot-text{ color:#4b5563; font-size:14px; }
@keyframes spin { to { transform: rotate(360deg); } }

.main-container{
  display: flex;
  flex-direction: row;
  gap:10px;
}
.main-content{
  display: flex;
  flex-direction: row;
  flex: 1;
  gap:10px;
}
.stock-container{
  flex: 2;
  display: flex;
  flex-direction: column;
}
.info-section{
  display: flex;
  flex-direction: column;
}
.order{
  display: flex;
  flex-direction: row;
  gap:10px;
  flex: 2;
}
</style>
