<template>
  <article class="card card--section">
    <header class="card__header between">
      <h2>거래내역 (체결)</h2>
      <button class="btn-refresh" @click="fetchTrades" :disabled="loading">
        {{ loading ? '새로고침…' : '새로고침' }}
      </button>
    </header>

    <div v-if="errorMsg" class="alert error">{{ errorMsg }}</div>

    <div class="table-wrap">
      <table class="orders-table">
        <thead>
          <tr>
            <th>체결ID</th>
            <th>주문ID</th>
            <th>종목코드</th>
            <th>수량</th>
            <th>체결가</th>
            <th>체결금액</th>
            <th>체결일시</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="t in trades" :key="t.tradeId">
            <td class="mono ellipsis" :title="t.tradeId">{{ t.tradeId }}</td>
            <td class="mono ellipsis" :title="t.offerId">{{ t.offerId }}</td>
            <td class="mono">{{ t.stockCode }}</td>
            <td>{{ t.quantity }}</td>
            <td>{{ fmtKRW(t.price) }}</td>
            <td>{{ fmtKRW(t.price * t.quantity) }}</td>
            <td>{{ fmtDateTime(t.createdAt) }}</td>
          </tr>

          <tr v-if="!loading && trades.length === 0">
            <td colspan="7" class="empty">체결내역이 없습니다.</td>
          </tr>
        </tbody>
      </table>
    </div>
  </article>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import { getAllTrades } from '@/api/trading/tradingApi';

// TradeResponseDto:
// { tradeId, offerId, stockCode, quantity, price, createdAt }

const trades = ref([]);
const loading = ref(false);
const errorMsg = ref('');

const fetchTrades = async () => {
  try {
    loading.value = true;
    errorMsg.value = '';
    const { data } = await getAllTrades(); // List<TradeResponseDto>
    trades.value = Array.isArray(data) ? data : [];
  } catch (e) {
    console.error('체결내역 조회 실패', e);
    errorMsg.value = '체결내역을 불러오지 못했습니다.';
    trades.value = [];
  } finally {
    loading.value = false;
  }
};

onMounted(fetchTrades);

/* helpers */
const fmtKRW = (v) =>
  new Intl.NumberFormat('ko-KR', {
    style: 'currency',
    currency: 'KRW',
    maximumFractionDigits: 0,
  }).format(v ?? 0);

const fmtDateTime = (v) => {
  const d = new Date(v);
  if (Number.isNaN(d.getTime())) return v ?? '';
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ` +
         `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
};
</script>

<style scoped>
.card { background:#fff; border:1px solid #d9e2ef; border-radius:16px; box-shadow:0 10px 28px rgba(17,24,39,0.07); }
.card--section { padding:18px 18px 20px; }
.card__header { margin-bottom:8px; display:flex; align-items:center; gap:12px; }
.card__header.between { justify-content:space-between; }

.btn-refresh { padding:6px 10px; border:1px solid #d1d5db; border-radius:8px; background:#f3f4f6; font-weight:700; cursor:pointer; }
.btn-refresh:hover { background:#e5e7eb; }

.alert.error { border:1px solid #fecaca; background:#fff1f2; color:#b91c1c; border-radius:10px; padding:10px 12px; margin-bottom:12px; }

.table-wrap { overflow:auto; }
.orders-table { width:100%; border-collapse:collapse; font-size:14px; }
.orders-table th { background:#f9fafb; font-weight:700; padding:10px; border-bottom:1px solid #e5e7eb; text-align:center; white-space:nowrap; }
.orders-table td { padding:8px 10px; border-bottom:1px solid #f1f3f5; text-align:center; white-space:nowrap; }
.empty { text-align:center; color:#9ca3af; padding:16px 0; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace; }
.ellipsis { max-width: 220px; overflow: hidden; text-overflow: ellipsis; }
</style>
