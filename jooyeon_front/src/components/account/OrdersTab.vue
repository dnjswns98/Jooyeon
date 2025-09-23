<template>
  <article class="card card--section">
    <header class="card__header between">
      <h2>주문내역 (전체)</h2>
      <button class="btn-refresh" @click="fetchOrders" :disabled="loading">
        {{ loading ? '새로고침…' : '새로고침' }}
      </button>
    </header>

    <div v-if="errorMsg" class="alert error">{{ errorMsg }}</div>

    <div class="table-wrap">
      <table class="orders-table">
        <thead>
          <tr>
            <th>종목명</th>
            <th>구분</th>
            <th>상태</th>
            <th>수량</th>
            <th>가격</th>
            <th>체결</th>
            <th>미체결</th>
            <th>주문일시</th>
            <th>수정일시</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="o in orders" :key="o.offerId">
            <td>{{ o.name }}</td>
            <td><span :class="['chip-type', o.type]">{{ o.type }}</span></td>
            <td><span :class="['chip-status', o.status]">{{ o.status }}</span></td>
            <td>{{ o.quantity }}</td>
            <td>{{ fmtKRW(o.price) }}</td>
            <td>{{ o.traded }}</td>
            <td>{{ o.notTraded }}</td>
            <td>{{ fmtDateTime(o.createdAt) }}</td>
            <td>{{ fmtDateTime(o.updatedAt) }}</td>
            <td>
              <button
                class="btn-cancel"
                v-if="o.status==='OPEN' || o.status==='PARTIAL'"
                :disabled="cancelingId === o.offerId"
                @click="onCancel(o.offerId)"
              >
                {{ cancelingId === o.offerId ? '취소중…' : '취소' }}
              </button>
            </td>
          </tr>
          <tr v-if="!loading && orders.length === 0">
            <td colspan="12" class="empty">주문내역이 없습니다.</td>
          </tr>
        </tbody>
      </table>
    </div>
  </article>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import { getAllOffers, cancelOrder } from '@/api/trading/tradingApi';

// OfferResponseDto:
// { offerId, stockCode, name, type, status, quantity, price, traded, notTraded, createdAt, updatedAt }

const orders = ref([]);
const loading = ref(false);
const errorMsg = ref('');
const cancelingId = ref(null);

const fetchOrders = async () => {
  try {
    loading.value = true;
    errorMsg.value = '';
    const { data } = await getAllOffers();
    orders.value = Array.isArray(data) ? data : [];
  } catch (e) {
    console.error('주문내역 조회 실패', e);
    errorMsg.value = '주문내역을 불러오지 못했습니다.';
    orders.value = [];
  } finally {
    loading.value = false;
  }
};

const onCancel = async (offerId) => {
  try {
    cancelingId.value = offerId;
    await cancelOrder(offerId);
    await fetchOrders();
  } catch (e) {
    console.error('주문 취소 실패', e);
    alert('주문 취소에 실패했습니다.');
  } finally {
    cancelingId.value = null;
  }
};

onMounted(fetchOrders);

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

.chip-type, .chip-status { padding:4px 8px; border-radius:999px; font-weight:800; font-size:12px; border:1px solid transparent; display:inline-block; }
.chip-type.BUY { color:#166534; background:#ecfdf5; border-color:#bbf7d0; }
.chip-type.SELL { color:#991b1b; background:#fef2f2; border-color:#fecaca; }
.chip-status.OPEN { background:#eff6ff; color:#1d4ed8; border-color:#bfdbfe; }
.chip-status.PARTIAL { background:#fffbeb; color:#92400e; border-color:#fde68a; }
.chip-status.FILLED { background:#ecfdf5; color:#065f46; border-color:#a7f3d0; }
.chip-status.CANCELLED { background:#f3f4f6; color:#4b5563; border-color:#e5e7eb; }

.btn-cancel { padding:4px 10px; border:1px solid #d1d5db; border-radius:6px; background:#f3f4f6; cursor:pointer; font-size:12px; }
.btn-cancel:hover { background:#e5e7eb; }
</style>
