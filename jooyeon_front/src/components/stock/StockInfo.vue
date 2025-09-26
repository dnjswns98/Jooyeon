<template>
  <div class="stock-card">
    <div class="card-header">
      <div class="stock-icon">
        <img
          v-if="stockData.iconUrl && !imgErr"
          :src="stockData.iconUrl"
          alt="logo"
          sizes="50px"
          class="icon-img"
          @error="imgErr = true"
        />
        <span v-else class="icon-fallback">{{ (stockData.iconInitial || stockData.name?.[0] || 'S') }}</span>
      </div>
      <div class="stock-info">
        <p class="stock-name">{{ stockData.name }} <span class="stock-code">{{ stockData.stockCode }}</span></p>
        <div class="price-info">
          <span class="current-price">{{ formatCurrency(stockData.price) }}</span>
          <span class="price-change">
            <span class="change-label">어제 대비</span>
            <span
              class="change-number"
              :class="getChangeClass(stockData.changeAmount)"
            >
              {{ formatChange(stockData.changeAmount) }}
            </span>
            <span
              class="change-percent"
              :class="getChangeClass(stockData.changeAmount)"
            >
              ({{ stockData.changePercent }}%)
            </span>
          </span>
        </div>
      </div>
    </div>

    <div class="card-details">
      <div v-for="item in detailItems" :key="item.label" class="detail-item">
        <span class="label">{{ item.label }}</span>
        <span class="value">{{ item.value }}</span>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch, onMounted } from 'vue';
import { getLatestTick } from '@/api/stock/tickApi';

const imgErr = ref(false)
// props 정의: 부모 컴포넌트로부터 주식 데이터를 전달받습니다.
const props = defineProps({
  stockData: {
    type: Object,
    required: true,
  },
  symbol: {
    type: String,
    required: false,
  }
});

// 하단 상세 정보를 배열로 정리하여 v-for로 쉽게 렌더링합니다.
const detailItems = computed(() => [
  { label: '시가총액', value: props.stockData.marketCap },
  { label: '1일 최저', value: formatCurrency(props.stockData.dailyLow) },
  { label: '1일 최고', value: formatCurrency(props.stockData.dailyHigh) },
  { label: '1년 최저', value: formatCurrency(props.stockData.yearlyLow) },
  { label: '1년 최고', value: formatCurrency(props.stockData.yearlyHigh) },
]);

// 숫자를 통화 형식(원)으로 변환하는 헬퍼 함수  
const formatCurrency = (value) => {
  if (typeof value !== 'number') return value || '0원';
  return `${value.toLocaleString('ko-KR')}원`;
};

// 등락 가격에 +, - 기호를 붙여주는 헬퍼 함수
const formatChange = (value) => {
  // prdyVrssSign이 있으면 그것을 우선 사용
  if (props.stockData.prdyVrssSign) {
    const sign = props.stockData.prdyVrssSign === '+' ? '+' : '-';
    return `${sign}${Math.abs(value).toLocaleString('ko-KR')}원`;
  }
  
  // prdyVrssSign이 없으면 기존 로직 사용
  if (value > 0) return `+${value.toLocaleString('ko-KR')}원`;
  if (value < 0) return `${value.toLocaleString('ko-KR')}원`; // 음수는 자동으로 -가 붙음
  return `${value}원`;
};

// 등락에 따라 CSS 클래스를 동적으로 반환하는 함수
const getChangeClass = (value) => {
  // prdyVrssSign이 있으면 그것을 우선 사용
  if (props.stockData.prdyVrssSign) {
    return props.stockData.prdyVrssSign === '+' ? 'positive' : 'negative';
  }
  
  // prdyVrssSign이 없으면 기존 로직 사용
  if (value > 0) return 'positive'; // 상승 (빨간색)
  if (value < 0) return 'negative'; // 하락 (파란색)
  return 'neutral'; // 보합 (회색)
};

// Vue의 반응성 시스템이 자동으로 처리하므로 별도 watcher 불필요
// 초기 로드시 Redis 최신 tick이 있으면 현재가/등락을 업데이트 (부모 데이터 보강)
async function loadInitialTick() {
  try {
    if (!props.symbol && !props.stockData?.stockCode) return;
    const sym = props.symbol || props.stockData.stockCode;
    const res = await getLatestTick(sym);
    if (res?.status === 'success' && res.data) {
      const d = res.data;
      if (d.price) props.stockData.price = Number(d.price);
      if (d.change) props.stockData.changeAmount = Number(d.change);
      if (d.changePercent) props.stockData.changePercent = d.changePercent;
    }
  } catch {}
}

onMounted(loadInitialTick);
watch(() => props.symbol, loadInitialTick);
</script>

<style scoped>
.stock-card {
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Oxygen,
    Ubuntu, Cantarell, "Open Sans", "Helvetica Neue", sans-serif;
  background-color: #ffffff;
  border-radius: 16px 16px 0px 0px;
  padding: 12px 24px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
  border: 1px solid #f0f0f0;
}

/* 상단 영역 (아이콘, 주가 정보) */
.card-header {
  display: flex;
  align-items: center;
  padding-bottom: 10px;
  margin-bottom: 10px;
  border-bottom: 1px solid #f0f0f0;
}

/* 주식 아이콘 */
.stock-icon {
  flex-shrink: 0;
  width: 50px;
  height: 50px;
  background-color: #d93025;
  border-radius: 12px;
  display: flex;
  justify-content: center;
  align-items: center;
  color: white;
  font-size: 1.75em; /* 28px / 16px */
  font-weight: bold;
  margin-right: 16px;
  overflow: hidden;
}

/* 종목명, 가격 정보 */
.stock-info {
  display: flex;
  flex-direction: column;
}

.stock-name {
  font-size: 1.0em; /* 18px / 16px */
  font-weight: 600;
  color: #202124;
  margin: 0;
}

.stock-code {
  color: #5f6368 !important;
}

.price-info {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-top: 4px;
  flex-wrap: wrap;
}

.current-price {
  font-size: 1.5em;
  font-weight: bold;
  color: #202124;
}

/* 등락 정보 스타일 */
.price-change {
  font-size: 0.875em; /* 14px */
  font-weight: 500;
  color: #5f6368; /* 기본 중립색 */
}
.change-label {
  color: #5f6368 !important;
  margin-right: 6px;
}
.change-number.positive,
.change-percent.positive { color: #d93025; } /* 상승 (빨강) */

.change-number.negative,
.change-percent.negative { color: #1a73e8; } /* 하락 (파랑) */

.change-number.neutral,
.change-percent.neutral  { color: #5f6368; } /* 보합 (회색) */


/* 하단 상세 정보 영역 */
.card-details {
  display: flex;
  flex-wrap: wrap;
  gap: 16px 24px;
  text-align: left;
}

.detail-item {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.label {
  font-size: 0.8125em; 
  color: #5f6368;
}

.value {
  font-size: 0.9375em;
  font-weight: 500;
  color: #202124;
}


@media (max-width: 768px) {
  .stock-card {
    padding: 16px;
  }

  /* 상단 가격 폰트 크기 조절 */
  .current-price {
    font-size: 1.75em; /* 28px / 16px */
  }
  
  /* 하단 상세 정보 영역을 2열 그리드로 변경 */
  .card-details {
    display: grid;
    grid-template-columns: repeat(2, 1fr);
    gap: 16px;
  }
}
</style>