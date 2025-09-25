<template>
  <div class="recently-viewed-panel">
    <div class="panel-content">

      <!-- ✅ 최근 본 목록 기준으로 비어있음 판단 -->
      <div v-if="loading && viewedStocks.length === 0">Loading...</div>
      <div v-else-if="viewedStocks.length === 0" class="no-stocks">
        <p>최근 본 주식이 없습니다.</p>
      </div>

      <!-- ✅ 머지된 데이터로 렌더 -->
      <ul v-else class="stock-list">
        <li v-for="stock in mergedStocks" :key="stock.stockCode" class="stock-item" @click="goToStockDetail(stock)">
          <div class="item-info">
            <span class="stock-name">{{ stock.name }}</span>
            <span class="stock-code">{{ stock.stockCode }}</span>
          </div>
          <div class="item-details">
            <span class="price">
              <template v-if="stock.price != null">
                {{ Number(stock.price).toLocaleString() }}원
              </template>
              <template v-else>-</template>
            </span>
            <span
              v-if="stock.changePercent != null"
              :class="['change', stock.isPositive ? 'positive' : 'negative']"
            >
              {{ stock.changePercent }}%
            </span>
            <span v-else class="change">-</span>
          </div>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, watch, computed } from 'vue';
import { useRecentlyViewedStore } from '@/stores/recentlyViewedStore';
import { useRealtimeStockStore } from '@/stores/stock/realtimeStockStore';
import { storeToRefs } from 'pinia';
import { useRouter } from "vue-router";

const router = useRouter();

function goToStockDetail(stock) {
  router.push(`/stock/${stock.stockCode}/order`)
}

const recentlyViewedStore = useRecentlyViewedStore();
const realtimeStockStore = useRealtimeStockStore();

// ✅ 각각에서 refs 뽑기
const { stocks: viewedStocks } = storeToRefs(recentlyViewedStore);
const { stocks: rtStocks, loading } = storeToRefs(realtimeStockStore);

// ✅ 최근 본 목록을 기준으로, 실시간 데이터를 머지해 렌더용 배열 생성
const mergedStocks = computed(() => {
  const map = new Map(rtStocks.value.map(s => [s.stockCode, s]));
  return viewedStocks.value.map(v => ({
    ...v,
    ...map.get(v.stockCode), // rt 있으면 덮어씀
  }));
});

onMounted(async () => {
  realtimeStockStore.setupListeners();

  // ✅ localStorage 로드 완료 후 코드 추출
  const initial = await recentlyViewedStore.loadStocks();
  const codes = initial.map(s => s.stockCode);

  if (codes.length > 0) {
    await realtimeStockStore.fetchRealtimeStocks(codes);
    realtimeStockStore.subscribeToUpdates(codes);
  }
});

// ✅ 최근 본 목록이 바뀌면 구독 재설정
watch(viewedStocks, (newStocks, oldStocks) => {
  const oldCodes = (oldStocks || []).map(s => s.stockCode);
  const newCodes = (newStocks || []).map(s => s.stockCode);

  if (oldCodes.length) realtimeStockStore.unsubscribeFromUpdates(oldCodes);
  if (newCodes.length) {
    realtimeStockStore.subscribeToUpdates(newCodes);
    realtimeStockStore.fetchRealtimeStocks(newCodes);
  }
}, { deep: true });

onUnmounted(() => {
  const codes = rtStocks.value.map(s => s.stockCode);
  if (codes.length) realtimeStockStore.unsubscribeFromUpdates(codes);
  realtimeStockStore.teardownListeners();
});
</script>

<style scoped>
.recently-viewed-panel {
  padding: 0px 16px;
}

.no-stocks {
  text-align: center;
  color: #868e96;
  padding: 20px;
}

.stock-list {
  list-style: none;
  padding: 0;
  margin: 0;
}

.stock-item {
  display: flex;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px solid #e9ecef;
  cursor: pointer; /* 기본 포인터 */
  transition: background-color 0.2s ease, transform 0.1s ease;
}

.stock-item:hover {
  background-color: #f8f9fa; /* 마우스 올렸을 때 배경 강조 */
  transform: translateX(2px); /* 살짝 밀리는 효과 */
}

.item-info {
  display: flex;
  flex-direction: column;
}

.stock-name {
  font-weight: 500;
}

.stock-code {
  font-size: 12px;
  color: #868e96;
}

.item-details {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
}

.price {
  font-size: 14px;
  font-weight: 500;
}

.change.positive {
  color: #d64545;
}

.change.negative {
  color: #4575d6;
}
</style>
