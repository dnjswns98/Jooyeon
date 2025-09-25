<template>
  <article class="card card--section">
    <header class="card__header between">
      <h2>거래내역 (체결)</h2>
    </header>

    <div v-if="errorMsg" class="alert error">{{ errorMsg }}</div>

    <div class="table-wrap">
      <table class="orders-table">
        <thead>
          <tr>
            <th>종목명</th>
            <th>구분</th>
            <th>수량</th>
            <th>체결가</th>
            <th>체결금액</th>
            <th>체결일시</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="t in rows" :key="t.tradeId">
            <td class="ellipsis" :title="t.name">{{ t.name }}</td>
            <td>
              <span :class="['chip-type', typeClass(t.type)]">
                {{ mapType(t.type) }}
              </span>
            </td>
            <td class="mono">{{ t.quantity }}</td>
            <td class="mono">{{ fmtKRW(t.price) }}</td>
            <td class="mono">{{ fmtKRW(t.price * t.quantity) }}</td>
            <td class="mono">{{ fmtDateTime(t.createdAt) }}</td>
          </tr>

          <tr v-if="!loading && rows.length === 0">
            <td colspan="6" class="empty">체결내역이 없습니다.</td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 주문내역 페이지와 톤 맞춘 페이징 -->
    <footer class="pager" v-if="totalPages > 1">
      <div class="pager__summary">
        {{ page }} / {{ totalPages }} 페이지 · 총 {{ fmtNumber(totalElements) }}건
      </div>
      <div class="pager__buttons">
        <button @click="goFirst" :disabled="page <= 1 || loading">« 처음</button>
        <button @click="goPrev"  :disabled="page <= 1 || loading">‹ 이전</button>

        <button
          v-for="p in pageWindow"
          :key="p"
          :class="['page-btn', { active: page === p }]"
          @click="goPage(p)"
          :disabled="loading"
        >
          {{ p }}
        </button>

        <button @click="goNext" :disabled="page >= totalPages || loading">다음 ›</button>
        <button @click="goLast" :disabled="page >= totalPages || loading">끝 »</button>
      </div>
    </footer>
  </article>
</template>

<script setup>
import { ref, onMounted, computed } from 'vue';
import { getAllTrades } from '@/api/trading/tradingApi';

// ✅ 1-based UI 페이지 (API 내부에서 0-based로 변환)
const page = ref(1);
const size = ref(20);

// 데이터 상태
const rows = ref([]);
const totalElements = ref(0);
const totalPages = ref(1);
const loading = ref(false);
const errorMsg = ref('');

// 조회
const fetchTrades = async () => {
  try {
    loading.value = true;
    errorMsg.value = '';
    const { data } = await getAllTrades(page.value, size.value);
    rows.value = data?.content ?? [];
    totalElements.value = data?.totalElements ?? rows.value.length;
    totalPages.value = Math.max(1, data?.totalPages ?? 1);
  } catch (e) {
    console.error('체결내역 조회 실패', e);
    errorMsg.value = '체결내역을 불러오지 못했습니다.';
    rows.value = [];
    totalElements.value = 0;
    totalPages.value = 1;
  } finally {
    loading.value = false;
  }
};

onMounted(fetchTrades);

// 페이지 이동 (주문내역과 동일한 UX)
const goPrev = () => {
  if (page.value > 1) {
    page.value -= 1;
    fetchTrades();
  }
};
const goNext = () => {
  if (page.value < totalPages.value) {
    page.value += 1;
    fetchTrades();
  }
};
const goPage = (p) => {
  if (p !== page.value) {
    page.value = p;
    fetchTrades();
  }
};
const goFirst = () => {
  if (page.value !== 1) {
    page.value = 1;
    fetchTrades();
  }
};
const goLast = () => {
  if (page.value !== totalPages.value) {
    page.value = totalPages.value;
    fetchTrades();
  }
};

// 페이지 번호 윈도우 (최대 5개 버튼)
const pageWindow = computed(() => {
  const max = 5;
  const half = Math.floor(max / 2);
  let start = Math.max(1, page.value - half);
  let end = Math.min(totalPages.value, start + max - 1);
  if (end - start < max - 1) start = Math.max(1, end - max + 1);
  return Array.from({ length: end - start + 1 }, (_, i) => start + i);
});

// helpers
const fmtKRW = (v) =>
  new Intl.NumberFormat('ko-KR', {
    style: 'currency',
    currency: 'KRW',
    maximumFractionDigits: 0,
  }).format(v ?? 0);

const fmtNumber = (v) =>
  new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 0 }).format(v ?? 0);

const fmtDateTime = (v) => {
  const d = new Date(v);
  if (Number.isNaN(d.getTime())) return v ?? '';
  const pad = (n) => String(n).padStart(2, '0');
  return (
    `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ` +
    `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
  );
};

const mapType = (t) => {
  if (!t) return '';
  const key = String(t).toUpperCase();
  if (key === 'BUY' || key === 'BID') return '매수';
  if (key === 'SELL' || key === 'ASK') return '매도';
  return t;
};
const typeClass = (t) => {
  if (!t) return '';
  const key = String(t).toUpperCase();
  if (key === 'BUY' || key === 'BID') return 'BUY';
  if (key === 'SELL' || key === 'ASK') return 'SELL';
  return '';
};
</script>

<style scoped>
/* 주문내역과 동일한 톤 */
.card { background:#fff; border:1px solid #d9e2ef; border-radius:16px; box-shadow:0 10px 28px rgba(17,24,39,0.07); }
.card--section { padding:18px 18px 20px; }
.card__header { margin-bottom:8px; display:flex; align-items:center; gap:12px; }
.card__header.between { justify-content:space-between; }

.alert.error { border:1px solid #fecaca; background:#fff1f2; color:#b91c1c; border-radius:10px; padding:10px 12px; margin-bottom:12px; }

.table-wrap { overflow:auto; }
.orders-table { width:100%; border-collapse:collapse; font-size:14px; }
.orders-table th { background:#f9fafb; font-weight:700; padding:10px; border-bottom:1px solid #e5e7eb; text-align:center; white-space:nowrap; }
.orders-table td { padding:8px 10px; border-bottom:1px solid #f1f3f5; text-align:center; white-space:nowrap; }
.empty { text-align:center; color:#9ca3af; padding:16px 0; }

.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace; }
.ellipsis { max-width:220px; overflow:hidden; text-overflow:ellipsis; }

/* 주문내역 chip 디자인과 동일 */
.chip-type, .chip-status { padding:4px 8px; border-radius:999px; font-weight:800; font-size:12px; border:1px solid transparent; display:inline-block; }
.chip-type.BUY  { color:#166534; background:#ecfdf5; border-color:#bbf7d0; }  /* 매수 */
.chip-type.SELL { color:#991b1b; background:#fef2f2; border-color:#fecaca; }  /* 매도 */

/* 페이징 (주문내역 스타일) */
.pager { margin-top:14px; padding-top:10px; border-top:1px dashed #e5e7eb; display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:12px; }
.pager__summary { font-size:13px; color:#6b7280; }
.pager__buttons { display:flex; gap:6px; }
.pager__buttons button { padding:6px 10px; border:1px solid #d1d5db; border-radius:8px; background:#fff; cursor:pointer; }
.pager__buttons button:disabled { opacity:.5; cursor:not-allowed; }
.page-btn.active { background:#111827; color:#fff; border-color:#111827; }
</style>
