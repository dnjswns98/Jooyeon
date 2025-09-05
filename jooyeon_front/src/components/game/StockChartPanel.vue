<script setup>

import { ref, onMounted, onUnmounted, nextTick } from 'vue';

import { createChart, LineStyle, CandlestickSeries } from 'lightweight-charts';



const chartContainer = ref(null);



const lastClosePrice = 73350;

const prevClosePrice = 72200;

const change = lastClosePrice - prevClosePrice;

const changePercent = (change / prevClosePrice) * 100;



const stock = ref({

     name: '삼성전자',

     id: '005930',

     price: lastClosePrice,

     change: change,

     changePercent: changePercent,

});



// --- 차트 데이터 ---

const candlestickData = [

     { time: Date.UTC(2025, 8 - 1, 18) / 1000, open: 69500, high: 70500, low: 69200, close: 70200 },

     { time: Date.UTC(2025, 8 - 1, 19) / 1000, open: 70100, high: 70800, low: 69900, close: 70500 },

     { time: Date.UTC(2025, 8 - 1, 20) / 1000, open: 70400, high: 71000, low: 70200, close: 70800 },

     { time: Date.UTC(2025, 8 - 1, 21) / 1000, open: 70700, high: 71200, low: 70500, close: 70900 },

     { time: Date.UTC(2025, 8 - 1, 22) / 1000, open: 70800, high: 70900, low: 69800, close: 70100 },

     { time: Date.UTC(2025, 8 - 1, 23) / 1000, open: 70200, high: 71000, low: 70000, close: 70800 },

     { time: Date.UTC(2025, 8 - 1, 24) / 1000, open: 70700, high: 71500, low: 70600, close: 71200 },

     { time: Date.UTC(2025, 8 - 1, 25) / 1000, open: 71100, high: 72000, low: 71000, close: 71800 },

     { time: Date.UTC(2025, 8 - 1, 26) / 1000, open: 71800, high: 72500, low: 71500, close: prevClosePrice },

     { time: Date.UTC(2025, 8 - 1, 27) / 1000, open: 72300, high: 73500, low: 72200, close: lastClosePrice },

];



let chart;

let resizeObserver;



onMounted(async () => {

     await nextTick();



     if (!chartContainer.value) return;



     chart = createChart(chartContainer.value, {

          layout: { background: { color: '#FFFFFF' }, textColor: '#5E6165', fontFamily: '"Noto Sans KR", sans-serif' },

          grid: { vertLines: { color: '#F0F2F5' }, horzLines: { color: '#F0F2F5' } },

          timeScale: { borderColor: '#E4E5E7', timeVisible: false, secondsVisible: false },

          rightPriceScale: { borderColor: '#E4E5E7' },

          // 툴팁이 항상 표시되도록 crosshair 옵션을 상세히 설정합니다.

          crosshair: {

               mode: 0, // CrosshairMode.Normal

               vertLine: {

                    visible: true,

                    labelVisible: true,

               },

               horzLine: {

                    visible: true,

                    labelVisible: true,

               },

          },

          branding: { visible: false },

          localization: {

               locale: 'ko-KR',

               dateFormat: 'MM월 dd일',

          },

     });



     const candlestickSeries = chart.addSeries(CandlestickSeries, {

          upColor: '#D64545', downColor: '#4575D6',

          borderVisible: false,

          wickUpColor: '#D64545', wickDownColor: '#4575D6',

     });



     candlestickSeries.setData(candlestickData);



     // 마지막 종가 선을 제거합니다.

     // candlestickSeries.createPriceLine({

     //      price: lastClosePrice, color: '#5E6165',

     //      lineWidth: 1, lineStyle: LineStyle.Dotted,

     //      axisLabelVisible: true, title: lastClosePrice.toLocaleString(),

     // });

    

     resizeObserver = new ResizeObserver(entries => {

          const { width, height } = entries[0].contentRect;

          chart.applyOptions({ width, height });

     });

     resizeObserver.observe(chartContainer.value);

    

     chart.timeScale().fitContent();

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

                    <span class="name">{{ stock.name }}</span>

                    <span class="id">{{ stock.id }}</span>

               </div>

               <div class="stock-price">

                    <span class="price">{{ formatPrice(stock.price) }}원</span>

                    <span :class="['change', stock.change >= 0 ? 'positive' : 'negative']">

                         {{ stock.change >= 0 ? '▲' : '▼' }} {{ formatPrice(Math.abs(stock.change)) }} ({{ stock.changePercent.toFixed(2) }}%)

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