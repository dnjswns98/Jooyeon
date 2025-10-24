<!-- src/components/account/MyInvestmentPanelCard.vue -->
<template>
  <article class="card card--section">
    <header class="card__header">
      <h2>내 투자</h2>
    </header>

    <!-- 로딩/빈 상태 -->
    <div class="card__content" v-if="loading && holdings.length === 0">
      <p class="hint">불러오는 중…</p>
    </div>
    <div class="card__content" v-else-if="holdings.length === 0">
      <p class="empty">보유 주식이 없습니다.</p>
    </div>

    <!-- 리스트 -->
    <div class="table-wrap" v-else>
      <table class="table">
        <thead>
          <tr>
            <th class="left">종목(코드)</th>
            <th class="right">보유수량</th>
            <th class="right">평단가</th>
            <th class="right">현재가</th>
            <th class="right">평가금액</th>
            <th class="right">손익</th>
            <th class="center">수익률</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="h in rows"
            :key="h.stockCode"
            class="row"
            @click="goToStockDetail(h)"
            role="button"
            tabindex="0"
            @keydown.enter="goToStockDetail(h)"
          >
            <td class="left">
              <div class="name-col">
                <span class="name">{{ h.stockName }}</span>
                <span class="code">{{ h.stockCode }}</span>
              </div>
            </td>
            <td class="right mono">{{ formatQty(h.quantity) }}주</td>
            <td class="right mono">{{ fmtKRW(h.avgPrice) }}</td>
            <td class="right mono">{{ h.currentPrice ? fmtKRW(h.currentPrice) : '-' }}</td>
            <td class="right mono">{{ fmtKRW(h.evalValue) }}</td>
            <td class="right mono" :class="pnlClass(h.pnl)">
              {{ signKRW(h.pnl) }}
            </td>
            <td class="center">
              <span class="rate-pill" :class="rorClass(h.ror)">
                {{ signPct(h.ror) }}
              </span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </article>
</template>

<script setup>
import { computed, onMounted, onUnmounted } from 'vue';
import { useRouter } from 'vue-router';
import { useHoldingStore } from '@/stores/holdingStore';
import { storeToRefs } from 'pinia';

const router = useRouter();
const holdingStore = useHoldingStore();
const { holdings, loading } = storeToRefs(holdingStore);

/**
 * 뷰 모델로 변환
 * - 평가금액 = (현재가 || 0) * 수량
 * - 손익 = (현재가 - 평단) * 수량
 * - 수익률(%) = 손익 / (평단 * 수량) * 100
 *   (store에서 rateOfReturn 제공 시 우선 사용)
 */
const rows = computed(() =>
  holdings.value.map(h => {
    const qty = toN(h.quantity);
    const avg = toN(h.avgPrice);
    const cur = toN(h.currentPrice);
    const evalValue = qty * cur;

    const pnl = (cur - avg) * qty;
    const base = avg * qty;
    const calcRor = base > 0 ? (pnl / base) * 100 : 0;
    const ror = isFinite(toN(h.rateOfReturn)) && h.rateOfReturn !== null
      ? toN(h.rateOfReturn)
      : calcRor;

    return {
      ...h,
      evalValue,
      pnl,
      ror,
    };
  })
);

function goToStockDetail(h) {
  router.push(`/stock/${h.stockCode}/order`);
}

/* 라이프사이클: 보유/실시간 세팅 */
onMounted(() => {
  holdingStore.reset();
  holdingStore.setupListeners();
  holdingStore.fetchHoldings();
});
onUnmounted(() => {
  holdingStore.teardownListeners();
  holdingStore.unsubscribeFromTicks();
});

/* helpers */
const toN = v => (Number.isFinite(Number(v)) ? Number(v) : 0);

const fmtKRW = (v) =>
  new Intl.NumberFormat('ko-KR', {
    style: 'currency',
    currency: 'KRW',
    maximumFractionDigits: 0,
  }).format(toN(v));

const signKRW = (v) => {
  const n = toN(v);
  const s = fmtPlainKRW(Math.abs(n));
  if (n > 0) return `+${s}`;
  if (n < 0) return `-${s}`;
  return s;
};
const fmtPlainKRW = (v) =>
  new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 0 }).format(toN(v));

const signPct = (v) => {
  const n = toN(v);
  const s = Math.abs(n).toFixed(2) + '%';
  if (n > 0) return `+${s}`;
  if (n < 0) return `-${s}`;
  return s;
};

const pnlClass = (v) => (toN(v) > 0 ? 'pos' : toN(v) < 0 ? 'neg' : 'neu');
const rorClass = (v) => (toN(v) > 0 ? 'pill--pos' : toN(v) < 0 ? 'pill--neg' : 'pill--neu');

const formatQty = (v) => new Intl.NumberFormat('ko-KR').format(toN(v));
</script>

<style scoped>
.card { background:#fff; border:1px solid #d9e2ef; border-radius:16px; box-shadow:0 10px 28px rgba(17,24,39,0.07); }
.card--section { padding:18px 18px 20px; }
.card__header { margin-bottom:8px; }
.card__header h2 { font-size:16px; font-weight:800; color:#2b3240; letter-spacing:0.2px; }

.card__content { margin: 6px 0 10px; }
.hint { color:#6b7280; }
.empty { color:#8b95a1; }

.table-wrap { overflow:auto; }
.table { width:100%; border-collapse:collapse; font-size:14px; }
.table th { background:#f9fafb; font-weight:800; padding:10px; border-bottom:1px solid #e5e7eb; text-align:center; white-space:nowrap; }
.table td { padding:10px 8px; border-bottom:1px solid #f1f3f5; text-align:center; white-space:nowrap; }

.left { text-align:left; }
.center { text-align:center; }
.right { text-align:right; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace; }

.row { cursor:pointer; transition: background .15s ease, transform .06s ease; }
.row:hover { background:#f8fafc; }
.row:active { transform: translateY(1px); }

.name-col { display:flex; flex-direction:column; gap:2px; }
.name { font-weight:800; color:#222; }
.code { font-size:12px; color:#8b95a1; }

.pos { color:#c84a31; font-weight:800; }
.neg { color:#1261c4; font-weight:800; }
.neu { color:#374151; font-weight:800; }

.rate-pill {
  display:inline-flex; align-items:center; justify-content:center;
  min-width:72px; padding:4px 10px; border-radius:999px; font-size:12px; font-weight:900;
  border:1px solid #e5e7eb; background:#fff; color:#374151;
}
.pill--pos { border-color:#ffd5d5; background:#fff1f1; color:#ef4444; }
.pill--neg { border-color:#d6e7ff; background:#eef6ff; color:#2563eb; }
.pill--neu { border-color:#e5e7eb; background:#ffffff; color:#374151; }
</style>
