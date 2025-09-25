<template>
  <div class="card">
    <div class="card-header">
      <h3>내 주식</h3>
    </div>

    <div class="card-body" v-if="loading">
      <div class="skeleton-row" />
      <div class="skeleton-row" />
      <div class="skeleton-row" />
    </div>

    <div class="card-body" v-else-if="error">
      <p class="error">{{ error }}</p>
    </div>

    <div class="card-body" v-else>
      <div v-if="!holding || Number(holding.quantity) <= 0" class="empty">
        <p>해당 종목 보유 내역이 없습니다.</p>
      </div>
      <div v-else class="grid">
        <div class="row">
          <span class="label">보유 수량</span>
          <span class="value">{{ formatQty(holding.quantity) }}주</span>
        </div>
        <div class="row">
          <span class="label">평균 단가</span>
          <span class="value">{{ formatKRW(holding.avgPrice) }}</span>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, onBeforeUnmount, watch, ref } from 'vue';
import { useToastStore } from '@/stores/toast';
import { useAuthStore } from '@/stores/auth';
import { getHoldingByStockCode } from '@/api/stock/stockInfoApi';
const props = defineProps({
  stockCode: { type: String, required: true }
});

const authStore = useAuthStore();
const toast = useToastStore();

const loading = ref(false);
const error = ref('');
const holding = ref(null);

const fetchHolding = async () => {
  if (!authStore.isLoggedIn) {
    error.value = '로그인이 필요합니다.';
    holding.value = null;
    return;
  }
  if (!props.stockCode) return;

  loading.value = true;
  error.value = '';
  try {
    const data = await getHoldingByStockCode(props.stockCode);
    holding.value = data ?? null;
  } catch (e) {
    console.error(e);
    error.value = '보유 주식이 없습니다.';
    holding.value = null;
  } finally {
    loading.value = false;
  }
};

onMounted(fetchHolding);
watch(() => props.stockCode, fetchHolding);

// 토스트가 표시될 때마다 새로고침 (연속 토스트 대비 디바운스)
let refreshTimer = null;
const triggerRefresh = () => {
  clearTimeout(refreshTimer);
  refreshTimer = setTimeout(() => {
    fetchHolding();
  }, 150);
};

watch(
  [() => toast.isVisible, () => toast.type],
  ([visible, type]) => {
    const t = String(type).toLowerCase();
    if (visible && (t === 'success' || t === 'partial')) {
      triggerRefresh();
    }
  }
);

onBeforeUnmount(() => {
  clearTimeout(refreshTimer);
});

// utils
const formatKRW = (v) => `₩${Number(v ?? 0).toLocaleString('ko-KR')}`;
const formatSignedKRW = (v) => {
  const n = Number(v ?? 0);
  const sign = n > 0 ? '+' : '';
  return `${sign}${formatKRW(n)}`;
};
const formatQty = (v) => Number(v ?? 0).toLocaleString('ko-KR');
</script>

<style scoped>
.card { border: 1px solid #e9ecef; border-radius: 12px; background: #fff; }
.card-header { padding: 14px 16px; border-bottom: 1px solid #f1f3f5; }
.card-header h3 { margin: 0; font-size: 16px; font-weight: 600; }
.card-body { padding: 14px 16px; }

.grid { display: grid; gap: 10px; }
.row { display: flex; justify-content: space-between; align-items: center; }
.label { color: #6b7280; font-size: 14px; }
.value { font-weight: 600; }

.positive { color: #d64545; }
.negative { color: #4575d6; }
.sub { margin-left: 6px; color: #6b7280; font-weight: 500; }

.empty { text-align: center; color: #868e96; }

.skeleton-row {
  height: 16px; background: #f1f3f5; border-radius: 8px; margin-bottom: 10px;
  animation: pulse 1.2s ease-in-out infinite;
}
@keyframes pulse {
  0% { opacity: .6; } 50% { opacity: 1; } 100% { opacity: .6; }
}

</style>
