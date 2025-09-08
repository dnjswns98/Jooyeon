<template>
  <div class="main-container">
    <div class="main-content">
      <div class="stock-container">
        <div class="info-section">
        <StockInfo :stock-data="stockData"/>
        <InfoTabs />
        <StockChart />
        <DailyPriceTable />
        </div>
      </div>
      <div class="order">
      <OrderBook />
      <OrderPanel />
      </div>
    </div>
    <SideBar />
  </div>
  <FooterBar/>
</template>

<script setup>
import {ref} from 'vue';
import StockInfo from '@/components/stock/StockInfo.vue';
import InfoTabs from '@/components/stock/InfoTabs.vue';
import StockChart from '@/components/stock/StockChart.vue';
import DailyPriceTable from '@/components/stock/DailyPriceTable.vue';
import OrderPanel from '@/components/stock/OrderPanel.vue';
import OrderBook from '@/components/stock/OrderBook.vue';
import SideBar from '@/components/stock/SideBar.vue';
import FooterBar from '@/components/stock/FooterBar.vue';
const stockData = ref({
  iconInitial: 'S',        // 주식 아이콘 이니셜
  name: '삼성전자',         // 종목명
  ticker: '005930',        // 종목 코드
  price: 85000,            // 현재가
  changeAmount: -500,      // 등락 가격
  changePercent: -0.59,    // 등락 퍼센트
  marketCap: '507조 5,821억', // 시가총액
  dailyLow: 84500,         // 1일 최저가
  dailyHigh: 85500,        // 1일 최고가
  yearlyLow: 69900,        // 1년 최저가
  yearlyHigh: 96800,       // 1년 최고가
})
</script>   
<style scoped>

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
