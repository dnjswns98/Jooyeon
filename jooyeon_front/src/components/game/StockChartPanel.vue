<script setup>
import { ref, onMounted, onUnmounted, nextTick, watch, computed } from 'vue';
import { createChart, CandlestickSeries } from 'lightweight-charts'; // Import CandlestickSeries
import { useGameStore } from '@/stores/game';
import { getChartData } from '@/api/game/gameApi';

const chartContainer = ref(null);
const gameStore = useGameStore();

const selectedStockCode = computed(() => gameStore.selectedStockCode);
const selectedStockName = computed(() => gameStore.selectedStockName);

const chartData = ref([]);
const stockDisplayInfo = ref({ price: 0, change: 0, changePercent: 0 });

let chart;
let candlestickSeries;
let resizeObserver;

const updateChart = (data) => {
  if (!candlestickSeries) return;

  const formattedData = data.map(d => ({
    time: new Date(d.date + 'T00:00:00Z').getTime() / 1000,
    open: d.open,
    high: d.high,
    low: d.low,
    close: d.close,
  }));

  candlestickSeries.setData(formattedData);
  chart.timeScale().fitContent();

  let price = 0, change = 0, changePercent = 0;
  if (data.length > 1) {
    const last = data[data.length - 1];
    const prev = data[data.length - 2];
    price = last.close;
    change = last.close - prev.close;
    changePercent = prev.close === 0 ? 0 : (change / prev.close) * 100;
  } else if (data.length === 1) {
    price = data[0].close;
  }

  stockDisplayInfo.value = { price, change, changePercent };
  gameStore.updateSelectedStockPrice(price);
};

watch(selectedStockCode, async (newCode) => {
  if (!newCode || !candlestickSeries) return;
  try {
    const response = await getChartData(newCode);
    updateChart(response.data);
  } catch (error) {
    console.error('Failed to fetch chart data:', error);
    updateChart([]);
  }
});

watch(() => gameStore.turnCounter, async () => {
    if (!selectedStockCode.value) return;
    try {
        const response = await getChartData(selectedStockCode.value);
        updateChart(response.data);
    } catch (error) {
        console.error('Failed to refetch chart data after turn change:', error);
    }
});

onMounted(async () => {
  await nextTick();
  if (!chartContainer.value) return;

  chart = createChart(chartContainer.value, {
    layout: { background: { color: '#FFFFFF' }, textColor: '#5E6165', fontFamily: '"Noto Sans KR", sans-serif' },
    grid: { vertLines: { color: '#F0F2F5' }, horzLines: { color: '#F0F2F5' } },
    timeScale: {
      borderColor: '#E4E5E7',
      timeVisible: true,
      secondsVisible: false,
      tickMarkFormatter: (time) => {
        const date = new Date(time * 1000);
        const month = date.getUTCMonth() + 1;
        const day = date.getUTCDate();
        return `${month}/${day}`;
      }
    },
    rightPriceScale: { borderColor: '#E4E5E7' },
    crosshair: { mode: 0 },
    branding: { visible: false },
    localization: { locale: 'ko-KR', dateFormat: 'MM월 dd일' },
  });

  // Reverted to the original, working method
  candlestickSeries = chart.addSeries(CandlestickSeries, {
    upColor: '#D64545', downColor: '#4575D6',
    borderVisible: false,
    wickUpColor: '#D64545', wickDownColor: '#4575D6',
  });

  resizeObserver = new ResizeObserver(entries => {
    const { width, height } = entries[0].contentRect;
    chart.applyOptions({ width, height });
  });
  resizeObserver.observe(chartContainer.value);
  
  if (selectedStockCode.value) {
    const response = await getChartData(selectedStockCode.value);
    updateChart(response.data);
  }
});

onUnmounted(() => {
  if (resizeObserver) resizeObserver.disconnect();
  if (chart) chart.remove();
});

const formatPrice = (price) => price.toLocaleString();
</script>

<template>
  <div class="chart-panel-container">
    <div class="stock-header">
      <div class="stock-title">
        <span class="name">{{ selectedStockName }}</span>
        <span class="id">{{ selectedStockCode }}</span>
      </div>
      <div class="stock-price">
        <span class="price">{{ formatPrice(stockDisplayInfo.price) }}원</span>
        <span :class="['change', stockDisplayInfo.change >= 0 ? 'positive' : 'negative']">
          {{ stockDisplayInfo.change >= 0 ? '▲' : '▼' }} {{ formatPrice(Math.abs(stockDisplayInfo.change)) }} ({{ stockDisplayInfo.changePercent.toFixed(2) }}%)
        </span>
      </div>
    </div>
    <div class="chart-area" ref="chartContainer"></div>
  </div>
</template>

<style scoped>
.chart-panel-container {
    width: 100%;
    height: 100%;
    background-color: #FFFFFF;
    border: 1px solid #E4E5E7;
    border-radius: 12px;
    padding: 24px;
    font-family: "Noto Sans KR", sans-serif;
    box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
    box-sizing: border-box;
    display: flex;
    flex-direction: column;
}

.stock-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 24px;
    flex-shrink: 0;
}

.stock-title { display: flex; align-items: baseline; gap: 8px; }
.name { font-size: 24px; font-weight: 700; color: #242930; }
.id { font-size: 14px; color: #8C9199; }
.stock-price { display: flex; align-items: baseline; gap: 8px; }
.price { font-size: 24px; font-weight: 700; color: #242930; }

.change {
    font-size: 14px;
    font-weight: 500;
    padding: 4px 8px;
    border-radius: 6px;
}

.change.positive { color: #D64545; background-color: #FEF6F6; }
.change.negative { color: #4575D6; background-color: #F6F8FE; }

.chart-area {
    flex-grow: 1;
    position: relative;
    width: 100%;
    height: 100%;
}
</style>