<template>
  <article class="card card--section">
    <header class="card__header">
      <h2>내 자산</h2>
    </header>

    <!-- 총 자산 -->
    <div class="card__content column">
      <p class="label">총 자산</p>
      <p class="headline">
        {{ fmtKRW(totalAsset) }}
      </p>
    </div>

    <!-- 자금 현황 -->
    <div class="card__content grid-2">
      <!-- 주문 가능 금액 -->
      <div class="mini-card">
        <div class="mini-card__top">
          <span class="mini-chip">₩ 원화</span>
          <span class="mini-label">주문 가능 금액</span>
        </div>
        <div class="mini-value">{{ fmtKRW(accountStore.availableCash) }}</div>
      </div>

      <!-- 예약(묶인) 현금 -->
      <div class="mini-card">
        <div class="mini-card__top">
          <span class="mini-chip">⏳ 예약</span>
          <span class="mini-label">예약(묶인) 현금</span>
        </div>
        <div class="mini-value">
          {{ fmtKRW(accountStore.account?.reservedBalance || 0) }}
        </div>
      </div>

      <!-- 투자 중인 금액 -->
      <div class="mini-card">
        <div class="mini-card__top">
          <span class="mini-chip">🇰🇷 국내주식</span>
          <span class="mini-label">투자 중인 금액</span>
        </div>
        <div class="mini-value">
          {{ fmtKRW(holdingStore.totalEvaluationValue) }}
          <!-- Sub-value for profit/loss can be added later -->
          <!-- <div class="mini-sub">+0 (0.0%)</div> -->
        </div>
      </div>
    </div>
  </article>

  <article class="card card--section">
            <header class="card__header"><h3>{{ monthLabel }} 수익</h3></header>
            <div class="card__content column">
              <div class="pnl-total">{{ fmtKRW(monthPnL) }}</div>
              <div class="pnl-sub">
                <span class="badge badge--sell">판매수익</span>
                <span class="muted">| {{ fmtKRW(monthSellPnL) }}</span>
              </div>
            </div>
          </article>
</template>

<script setup>
import { onMounted, onUnmounted, computed } from 'vue';
import { useAccountStore } from '@/stores/account';
import { useHoldingStore } from '@/stores/holdingStore'; // Import holding store

const accountStore = useAccountStore();
const holdingStore = useHoldingStore(); // Use holding store

// 총 자산 = 가용 현금 + 예약 현금 + 투자 중인 금액
const totalAsset = computed(() => {
  const a = accountStore.account;
  if (!a) return holdingStore.totalEvaluationValue;
  return (a.balance || 0) + (a.reservedBalance || 0) + holdingStore.totalEvaluationValue;
});

onMounted(async () => {
  await accountStore.fetchAccount();
  // Use holdingStore to manage holdings and real-time updates
  holdingStore.reset();
  holdingStore.setupListeners();
  holdingStore.fetchHoldings();
});

onUnmounted(() => {
  // Clean up listeners and subscriptions when the component is unmounted
  holdingStore.teardownListeners();
  holdingStore.unsubscribeFromTicks();
});

/* 월 수익(임시) */
const now = new Date();
const monthLabel = `${now.getMonth() + 1}월`;
const monthPnL = 0;
const monthSellPnL = 0;

/* helpers */
const fmtKRW = (v) =>
  new Intl.NumberFormat('ko-KR', {
    style: 'currency',
    currency: 'KRW',
    maximumFractionDigits: 0,
  }).format(v ?? 0);
</script>

<style scoped>
.card { background:#fff; border:1px solid #d9e2ef; border-radius:16px; box-shadow:0 10px 28px rgba(17,24,39,0.07); }
.card--section { padding:18px 18px 20px; }
.card__header { margin-bottom:8px; }
.card__header h2 { font-size:16px; font-weight:800; color:#2b3240; letter-spacing:0.2px; }

.card__content.column { display:grid; gap:6px; margin-bottom:14px; }
.card__content.grid-2 { display:grid; grid-template-columns:1fr 1fr 1fr; gap:16px; }

.label { font-size:13px; font-weight:800; color:#7b8794; }
.headline { font-size:28px; font-weight:900; letter-spacing:-0.2px; }

.mini-card { border:1px solid #e6ecf5; border-radius:12px; padding:14px; background:#fbfdff; }
.mini-card__top { display:flex; align-items:center; justify-content:space-between; margin-bottom:8px; gap:8px; }
.mini-label { font-size:12px; font-weight:800; color:#8b95a1; }
.mini-chip { display:inline-flex; align-items:center; gap:6px; padding:6px 10px; border-radius:999px; background:#f1f5ff; color:#1f3b8a; font-weight:800; border:1px solid #d9e8ff; }
.mini-value { text-align:right; font-size:20px; font-weight:900; color:#222; }
.mini-sub { margin-top:4px; font-size:12px; font-weight:800; color:#8b95a1; }

/* 월 수익 */
.pnl-total{ font-size: 22px; font-weight: 900; }
.pnl-sub{ display: flex; align-items: center; gap: 10px; font-weight: 800; }
.badge{
  display: inline-flex; align-items: center; gap: 6px;
  padding: 4px 10px; border-radius: 999px;
  font-size: 12px; font-weight: 900;
  border: 1px solid #ffd5d5; background: #fff1f1; color: #ef4444;
}
.badge--sell::before{ content: "⛔"; font-size: 12px; }
.muted{ color: #8b95a1; }
</style>
