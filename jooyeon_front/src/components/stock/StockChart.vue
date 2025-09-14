<template>
  <div class="chart-card" ref="wrap">
    <div class="toolbar">
      <div class="left">
        <span class="name">{{ symbol }}</span>
        <span class="tf">{{ timeframe }}</span>
      </div>
    </div>
    <div class="chart-area" ref="el"></div>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { createChart, CandlestickSeries, HistogramSeries } from 'lightweight-charts' // ✅ v5

const wrap = ref(null)
const el = ref(null)
let chart, candle, volBuy, volSell

// ===== 샘플 데이터 (참고: 반드시 먼저 정의) =====
const prevClosePrice = 72200
const lastClosePrice = 73350
const candles = [
  { time: Date.UTC(2025,7,18)/1000, open:69500, high:70500, low:69200, close:70200 },
  { time: Date.UTC(2025,7,19)/1000, open:70100, high:70800, low:69900, close:70500 },
  { time: Date.UTC(2025,7,20)/1000, open:70400, high:71000, low:70200, close:70800 },
  { time: Date.UTC(2025,7,21)/1000, open:70700, high:71200, low:70500, close:70900 },
  { time: Date.UTC(2025,7,22)/1000, open:70800, high:70900, low:69800, close:70100 },
  { time: Date.UTC(2025,7,23)/1000, open:70200, high:71000, low:70000, close:70800 },
  { time: Date.UTC(2025,7,24)/1000, open:70700, high:71500, low:70600, close:71200 },
  { time: Date.UTC(2025,7,25)/1000, open:71100, high:72000, low:71000, close:71800 },
  { time: Date.UTC(2025,7,26)/1000, open:71800, high:72500, low:71500, close: prevClosePrice },
  { time: Date.UTC(2025,7,27)/1000, open:72300, high:73500, low:72200, close: lastClosePrice },
]

// 샘플 거래량(매수/매도 분리)
function buildSplitVolumes(data) {
  const buys = [], sells = []
  let refClose = data.length > 1 ? data[data.length - 2].close : data[0].open
  for (const bar of data) {
    const vol = Math.max(50000, Math.round((bar.high - bar.low) * 1200 + 80000))
    const up = bar.close > refClose || (bar.close === refClose) // 동가면 매수 쪽
    buys.push({ time: bar.time, value: up ? vol : 0, color: 'rgba(214,69,69,0.9)' })   // 빨강
    sells.push({ time: bar.time, value: up ? 0 : vol, color: 'rgba(69,117,214,0.9)' })  // 파랑
    refClose = bar.close
  }
  return { buys, sells }
}

onMounted(() => {
  chart = createChart(el.value, {
    layout: {
      background: { color: '#FFFFFF' },
      textColor: '#5E6165',
      fontFamily: '"Noto Sans KR", sans-serif',
      panes: {
        separatorColor: '#e3e5e8',
        separatorHoverColor: 'rgba(0,0,0,.08)',
        enableResize: true,                  // ← 사용자가 드래그로 높이 조절
      },
    },
    grid: {
      vertLines: { color: '#F0F2F5' },
      horzLines: { color: '#F0F2F5' },
    },
    timeScale: {
      borderColor: '#E4E5E7',
      timeVisible: true, secondsVisible: false,
      tickMarkFormatter: (time) => {
        const date = new Date(time * 1000);
        const month = date.getUTCMonth() + 1;
        const day = date.getUTCDate();
        return `${month}/${day}`;
      }
    },
    rightPriceScale: { borderColor: '#E4E5E7' },
    leftPriceScale: { visible: false },
    alignLabels: false,
    crosshair: {
      mode: 0,
      vertLine: { visible: true, labelVisible: true },
      horzLine: { visible: true, labelVisible: true },
    },
    localization: { locale: 'ko-KR', dateFormat: 'MM월 dd일' },
  })

  // Pane 0: 캔들 (v5)
  candle = chart.addSeries(
    CandlestickSeries,
    {
      upColor: '#D64545', downColor: '#4575D6',
      borderVisible: false,
      wickUpColor: '#D64545', wickDownColor: '#4575D6',
      priceScaleId: 'right',
    },
    0, // paneIndex
  )

  // Pane 1: 거래량 (매수/매도 분리, 같은 priceScaleId='vol'로 겹쳐 보이기)
  volBuy = chart.addSeries(
    HistogramSeries,
    { priceFormat: { type: 'volume' } },
    1, // paneIndex
  )
  volSell = chart.addSeries(
    HistogramSeries,
    { priceFormat: { type: 'volume' } },
    1,
  )

  // 각 스케일의 표시 영역 분리(한 차트지만 오른쪽 축이 위=가격/아래=거래량로 나뉘어 보이게)
  chart.priceScale('right').applyOptions({ scaleMargins: { top: 0.05, bottom: 0.00 }, borderVisible: false })
  // v5 panes API로 하단 높이 직접 제어(원하면 드래그도 가능)
  const panes = chart.panes()
  if (panes[1]) panes[1].setHeight(160)

  // 데이터 세팅
  candle.setData(candles)
  const { buys, sells } = buildSplitVolumes(candles)
  volBuy.setData(buys)
  volSell.setData(sells)

  // 리사이즈
  const resize = () => {
    const w = wrap.value.clientWidth
    const h = wrap.value.clientHeight
    chart.applyOptions({ width: w - 48, height: h - 48 - 56 }) // 카드 패딩(24*2) + 툴바(56)
  }
  const ro = new ResizeObserver(resize)
  ro.observe(wrap.value)
  chart._ro = ro
  resize()

  chart.timeScale().fitContent()
})

onBeforeUnmount(() => {
  chart?._ro?.disconnect?.()
  chart?.remove?.()
  chart = candle = volBuy = volSell = null
})
</script>

<style scoped>
.chart-card {
  width: 100%;
  height: 560px;
  background-color: #FFFFFF;
  border: 1px solid #E4E5E7;
  border-radius: 12px;
  padding: 24px;
  font-family: "Noto Sans KR", sans-serif;
  box-shadow: 0 4px 12px rgba(0,0,0,0.05);
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
}
.toolbar {
  display: flex; align-items: center; justify-content: space-between;
  height: 56px; padding-bottom: 8px; border-bottom: 1px solid #E4E5E7; margin-bottom: 8px;
}
.toolbar .left { display:flex; gap:10px; align-items: baseline; }
.toolbar .name { font-size: 18px; font-weight: 700; color: #242930; }
.toolbar .tf   { font-size: 12px; color: #8C9199; }
.chart-area { flex: 1; width: 100%; height: 100%; }
</style>
