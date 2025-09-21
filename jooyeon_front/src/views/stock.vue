<template>
  <div class="main-container">
    <div class="main-content">
      <div class="stock-container">
        <div class="info-section">
          <StockInfo :stock-data="stockData" />

          <div v-if="loading" class="hint">불러오는 중…</div>
          <div v-else-if="error" class="hint error">에러: {{ error }}</div>

          <InfoTabs @tab-change="handleTabChange" />
          
          <div v-if="activeTab === '차트·호가'">
            <StockChart 
              ref="chartRef"
              :key="`c:${symbol}:${timeframe}`"
              :symbol="symbol"
              v-model:timeframe="timeframe" />
            <DailyPriceTable :symbol="stockData.stockCode" />
          </div>
          <div v-if="activeTab === '뉴스·공시'">
            <StockNews :stock-code="stockData.stockCode" />
          </div>
          <!-- '종목 정보' 탭에 대한 컨텐츠는 여기에 추가할 수 있습니다. -->

        </div>
      </div>
      <div class="order">
        <OrderBook :data="orderbookData" />
        <OrderPanel :symbol="stockData.stockCode" />
      </div>
    </div>

  </div>

  <FooterBar />
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, watch, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { WsClient, bus } from '@/lib/ws/ws.js'
import { useStockStore } from '@/stores/stock/stockInfo'
import { getStock } from '@/api/stock/stockInfoApi.js'

import StockInfo from '@/components/stock/StockInfo.vue'
import InfoTabs from '@/components/stock/InfoTabs.vue'
import StockChart from '@/components/stock/StockChart.vue'
import DailyPriceTable from '@/components/stock/DailyPriceTable.vue'
import OrderPanel from '@/components/stock/OrderPanel.vue'
import OrderBook from '@/components/stock/OrderBook.vue'
import SideBar from '@/components/stock/SideBar.vue'
import FooterBar from '@/components/stock/FooterBar.vue'
import StockNews from '@/components/stock/StockNews.vue'; // Import new component

const chartRef = ref(null)
const activeTab = ref('차트·호가'); // Active tab state

const handleTabChange = (tabName) => {
  activeTab.value = tabName;
};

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
  changePercent: '-0.59',
  marketCap: '507조 5,821억',
  dailyLow: 84500,
  dailyHigh: 85500,
  yearlyLow: 69900,
  yearlyHigh: 96800,
})

// 2) 스토어/라우트
const route = useRoute()
const router = useRouter()
const store = useStockStore() 
const loading = computed(() => store.loading)
const error   = computed(() => store.error)

const ready = ref(false)

const LS_WS = 'krw.ws'
const LS_TF = 'krw.tf'

// URL 쿼리 사용 안 함(깔끔한 주소 유지)
const wsUrl = ref('ws://localhost:9001')
// const wsUrl = ref('wss://j13d205a.p.ssafy.io/ws')
const timeframe = ref(localStorage.getItem(LS_TF) || '1m')

const symbolFromUrl = String(route.params.symbol ?? '').trim() || '005930'
const symbolDraft = ref(symbolFromUrl)
const symbol = ref(symbolFromUrl)

const client = ref(null)
const status = ref('disconnected')

// === Orderbook state ===
const orderbookData = ref(null)
let obFrame = null
function normalizeOrderbook(msg) {
  const sym = msg.symbol || msg.code || msg.s
  const asksRaw = msg.asks || msg.A || msg.ask || msg.a || []
  const bidsRaw = msg.bids || msg.B || msg.bid || msg.b || []
  const askSzs = msg.askSzs || msg.askSizes || msg.AS || []
  const bidSzs = msg.bidSzs || msg.bidSizes || msg.BS || []
  const cp   = msg.currentPrice || msg.cp || msg.p || msg.price || {}

  const isNumberArray = (arr) => Array.isArray(arr) && (arr.length === 0 || typeof arr[0] === 'number')

  function toLvFromPair(price, vol) {
    const p = Number(price ?? 0)
    const v = Number(vol ?? 0)
    return { price: p, volume: v, changePercent: 0 }
  }
  function toLv(x) {
    const price = Number(x.price ?? x.p ?? x[0] ?? 0)
    const volume = Number(x.volume ?? x.v ?? x[1] ?? 0)
    const changePercent = Number(x.changePercent ?? x.chgPct ?? x.cpr ?? 0)
    return { price, volume, changePercent }
  }

  let asks, bids
  if (isNumberArray(asksRaw) && (Array.isArray(askSzs) && askSzs.length)) {
    const n = Math.min(asksRaw.length, askSzs.length)
    asks = Array.from({ length: n }, (_, i) => toLvFromPair(asksRaw[i], askSzs[i]))
  } else {
    asks = (asksRaw || []).map(toLv)
  }
  if (isNumberArray(bidsRaw) && (Array.isArray(bidSzs) && bidSzs.length)) {
    const n = Math.min(bidsRaw.length, bidSzs.length)
    bids = Array.from({ length: n }, (_, i) => toLvFromPair(bidsRaw[i], bidSzs[i]))
  } else {
    bids = (bidsRaw || []).map(toLv)
  }

  const topN = 10
  const bestAsk = asks.length ? asks[0].price : null
  const bestBid = bids.length ? bids[0].price : null
  const mid = (Number.isFinite(bestAsk) && Number.isFinite(bestBid)) ? Math.round((bestAsk + bestBid) / 2) : (bestBid ?? bestAsk ?? 0)

  // cp 존재 여부 판별 (숫자나 객체에 유효 필드가 있으면 실제 현재가로 간주)
  const cpPriceRaw = (cp && (typeof cp === 'object')) ? (cp.price ?? cp.p) : (typeof cp === 'number' ? cp : undefined)
  const hasRealCp = Number.isFinite(Number(cpPriceRaw ?? (msg.last ?? msg.close ?? msg.c)))
  const resolvedPrice = hasRealCp ? Number(cpPriceRaw ?? msg.last ?? msg.close ?? msg.c) : Number(mid ?? 0)

  return {
    symbol: sym,
    currentPrice: {
      price: resolvedPrice,
      changePercent: Number(cp.changePercent ?? cp.chgPct ?? msg.changePercent ?? 0),
      isSyntheticMid: !hasRealCp
    },
    asks: asks.slice(0, topN),
    bids: bids.slice(0, topN),
    totalAskVolume: asks.reduce((s, v) => s + Number(v.volume ?? 0), 0),
    totalBidVolume: bids.reduce((s, v) => s + Number(v.volume ?? 0), 0),
    tradingIntensity: Number(msg.tradingIntensity ?? msg.ti ?? 0),
    recentTrades: (msg.recentTrades || msg.trades || []).slice(-10).map(t => ({
      price: Number(t.price ?? t.p ?? 0),
      volume: Number(t.volume ?? t.v ?? 0),
      type: String(t.side ?? t.type ?? '').toLowerCase().includes('sell') ? 'ask' : 'bid',
    })),
    dailyStats: {
      start: Number(msg.dailyStart ?? msg.open ?? msg.o ?? 0),
      high: Number(msg.high ?? msg.h ?? 0),
      low: Number(msg.low ?? msg.l ?? 0),
      volume: Number(msg.volume ?? msg.v ?? 0),
      changeFromPrev: Number(msg.changeFromPrev ?? msg.changePercent ?? 0),
    },
  }
}

function handleOrderbook(m) {
  if (!m) return
  // rAF로 1프레임에 1회 렌더
  if (obFrame) return
  obFrame = requestAnimationFrame(() => {
    obFrame = null
    orderbookData.value = normalizeOrderbook(m)
  })
}

// 3) API 결과를 필요한 필드만 반영(없으면 유지)
function applyApiToUi(dto) {
  if (!dto) return
  stockData.value.name       = dto.name ?? stockData.value.name
  stockData.value.stockCode  = dto.stockCode ?? stockData.value.stockCode
  stockData.value.iconInitial =
    (dto.name?.[0] || dto.stockCode?.[0] || stockData.value.iconInitial).toString().toUpperCase()

  stockData.value.iconUrl = makeIconUrl(stockData.value.stockCode)

  stockData.value.exchangeCode = dto.exchangeCode
  stockData.value.stockStatus  = dto.stockStatus
  stockData.value.listDate     = dto.listDate
}

// 종목 정보 로더
async function loadStock(symbolCode) {
  try {
    const dto = await getStock(symbolCode)
    applyApiToUi(dto)
    // 아이콘 사전 로드(UX 미세개선)
    await preload(stockData.value.iconUrl)
  } catch (e) {
    console.error('getStock failed', e)
  }
}

// 주소창엔 심볼만
function pushUrl() {
  router.replace({ name: 'order', params: { symbol: symbol.value } })
}

function applySymbol() {
  symbol.value = (symbolDraft.value || '').trim()
  pushUrl()
  resubscribe() // 심볼 바뀌면 즉시 재구독
  loadStock(symbol.value)
}

function reconnect() {
  status.value = client.value ? 'reconnecting...' : 'connecting...'
  try { client.value?.destroy?.() } catch {}
  client.value = new WsClient(wsUrl.value)
  client.value.connect().then(() => {
    // 연결되면 전부 구독 (캔들/틱/호가)
    resubscribe()
  })
}

function canonTf(tf) {
  const m = String(tf ?? '').trim().match(/^(\d+)([a-zA-Z])$/)
  if (!m) return String(tf ?? '').trim()
  const n = m[1], u = m[2]
  if (u === 'd' || u === 'D') return n + 'D'
  if (u === 'y' || u === 'Y') return n + 'Y'
  if (u === 'M')              return n + 'M'
  if (u === 'm')              return n + 'm'
  if (u === 's' || u === 'S') return n + 's'
  if (u === 'h' || u === 'H') return n + 'h'
  return n + u
}

// === 버스 수신 -> 차트로 전달 (심볼/TF 필터) ===
function handleCandle(m) {
  if (!m) return
  if (m.symbol !== symbol.value) return
  // TF가 함께 오는 경우 현재 선택된 TF만 주입
  if (m.tf && m.tf !== canonTf(timeframe.value)) return
  chartRef.value?.pushCandle?.(m)
}

function handleTick(m) {
  if (!m) return
  if (m.symbol !== symbol.value) return
  chartRef.value?.pushTick?.(m)

  // 현재가 갱신
  const p = m?.price ?? m?.p ?? m?.last ?? m?.close ?? m?.c
  if (p != null && Number.isFinite(Number(p))) {
    stockData.value.price = Number(p)
  }

  // 전일대비(숫자) 갱신: 서버가 내려주면 반영
  if (m.change != null && Number.isFinite(Number(m.change))) {
    stockData.value.changeAmount = Number(m.change)
  }

  // 전일대비율(문자열) 갱신: 부호 포함 문자열로 고정
  if (m.changePercent != null) {
    stockData.value.changePercent = m.changePercent
  }
}


function resubscribe() {
  if (!client.value) return
  client.value.unsubscribeAllExcept([symbol.value])
  // 모든 것을 다 받아와야 하므로 ticks/orderbook = true
  // 타임프레임은 현재 선택값만 서버에 요청(원하면 여기서 ['1s','1m','1D','1M','1Y']로 전체 구독도 가능)
  client.value.subscribe(symbol.value, [canonTf(timeframe.value)], true, true)
}

watch(wsUrl, v => localStorage.setItem(LS_WS, v ?? ''))
watch(timeframe, v => { localStorage.setItem(LS_TF, v ?? ''); resubscribe() })
watch(symbol, pushUrl)

onMounted(() => {
  pushUrl()
  reconnect()
  loadStock(symbol.value)
  const onOpen  = () => status.value = 'connected'
  const onClose = () => status.value = 'closed'
  const onError = () => status.value = 'error'
  // 저장해두고 언마운트 때 해제
  stockVueHandlers.open  = onOpen
  stockVueHandlers.close = onClose
  stockVueHandlers.error = onError
  bus.on('open',  onOpen)
  bus.on('close', onClose)
  bus.on('error', onError)

  // ✅ 실시간 캔들/틱은 부모가 모두 받음 → 차트로 전달
  bus.on('candle', handleCandle)
  bus.on('tick',   handleTick)
  // ✅ 호가 갱신 처리
  bus.on('orderbook', handleOrderbook)
})

onBeforeUnmount(() => {
  // 등록한 것만 정확히 해제 (다른 화면 영향 X)
  if (stockVueHandlers.open)  bus.off('open',  stockVueHandlers.open)
  if (stockVueHandlers.close) bus.off('close', stockVueHandlers.close)
  if (stockVueHandlers.error) bus.off('error', stockVueHandlers.error)
  bus.off('candle', handleCandle)
  bus.off('tick',   handleTick)
  bus.off('orderbook', handleOrderbook)
  try { client.value?.destroy?.() } catch {}
})

// 내부에 저장해둘 핸들러 참조
const stockVueHandlers = { open:null, close:null, error:null }

// 뒤/앞으로가기 시 심볼만 반영
watch(() => route.params.symbol, (v) => {
  const s = String(v ?? '').trim()
  if (s && s !== symbol.value) {
    symbol.value = s
    symbolDraft.value = s
    resubscribe()
    loadStock(symbol.value)
  }
})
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