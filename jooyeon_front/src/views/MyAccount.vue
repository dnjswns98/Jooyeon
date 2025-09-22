<template>
  <div class="account-container">
    <div class="account-grid">
      <AccountNav v-model="selected" />

      <section class="acc-body">
        <!-- 자산 탭 -->
        <template v-if="selected === 'asset'">
          <!-- ① 총자산 -->
          <article class="card card--section">
            <header class="card__header"><h2>내 자산</h2></header>
            <div class="card__content column">
              <p class="label">총 자산</p>
              <p class="headline">{{ fmtKRW(totalAsset) }}</p>
            </div>
          </article>

          <!-- ② 자금 현황 (주문 가능 / 예약 / 국내주식) -->
          <article class="card card--section">
            <header class="card__header"><h3>자금 현황</h3></header>
            <div class="card__content grid-3">
              <div class="mini-card">
                <div class="mini-card__top">
                  <span class="mini-chip"><b>₩</b> 원화</span>
                  <span class="mini-label">주문 가능 금액</span>
                </div>
                <div class="mini-value">{{ fmtKRW(availableCash) }}</div>
              </div>

              <div class="mini-card">
                <div class="mini-card__top">
                  <span class="mini-chip">⏳ 예약</span>
                  <span class="mini-label">예약(묶인) 현금</span>
                </div>
                <div class="mini-value">
                  {{ fmtKRW(reservedCash) }}
                  <div class="mini-sub">총 현금 대비 {{ reservedPct.toFixed(1) }}%</div>
                </div>
              </div>

              <div class="mini-card">
                <div class="mini-card__top">
                  <span class="mini-chip">🇰🇷 국내주식</span>
                  <span class="mini-label">투자 중인 금액</span>
                </div>
                <div class="mini-value">
                  {{ fmtKRW(investedValue) }}
                  <div class="mini-sub" :data-negative="investedGain < 0">
                    {{ fmtSignedKRW(investedGain) }} ({{ fmtSignedPct(investedPct) }})
                  </div>
                </div>
              </div>
            </div>
          </article>

          <!-- ③ 월 수익 (임시) -->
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

        <!-- 거래내역 탭 -->
        <template v-else-if="selected === 'trades'">
          <article class="card card--section">
            <header class="card__header"><h2>거래내역</h2></header>
            <div class="card__content column"><p class="muted">거래내역을 여기에..</p></div>
          </article>
        </template>

        <!-- 주문내역 탭 -->
        <template v-else-if="selected === 'orders'">
          <article class="card card--section">
            <header class="card__header"><h2>주문내역</h2></header>
            <div class="card__content column"><p class="muted">주문내역을 여기에..</p></div>
          </article>
        </template>

        <!-- 수익분석 탭 -->
        <template v-else>
          <article class="card card--section">
            <header class="card__header"><h2>수익분석</h2></header>
            <div class="card__content column"><p class="muted">그래프/통계를 여기에..</p></div>
          </article>
        </template>
      </section>
    </div>
  </div>
</template>

<script setup>
import AccountNav from '@/components/account/AccountNav.vue';
import { onMounted, ref, computed } from 'vue';
import { useAccountStore } from '@/stores/account';

const selected = ref('asset'); // 네비 클릭으로만 변경됨 (URL X)
const store = useAccountStore();

onMounted(async () => {
  await Promise.all([store.fetchAccount(), store.fetchHoldings()]);
});

/* 계좌 현금 */
const availableCash = computed(() => store.account?.balance ?? 0);
const reservedCash  = computed(() => store.account?.reservedBalance ?? 0);
const totalCash     = computed(() => availableCash.value + reservedCash.value);

/* todo: 투자 금액 추가해야함!!!!!!!!! */
const investedValue = ref(0);
const investedPct  = ref(0);

/* 총 자산 = 현금(가용+예약) + 보유평가 */
const totalAsset = computed(() => totalCash.value + investedValue.value);

/* 보조값 */
const reservedPct = computed(() => totalCash.value ? (reservedCash.value / totalCash.value) * 100 : 0);

/* 월 수익(임시) */
const now = new Date();
const monthLabel = `${now.getMonth() + 1}월`;
const monthPnL = 0;
const monthSellPnL = 0;

/* 포맷터 : 숫자를 한국 원화(₩) 형식으로 변형 */
const fmtKRW = (v) =>
  new Intl.NumberFormat('ko-KR', { style:'currency', currency:'KRW', maximumFractionDigits:0 }).format(v ?? 0);
const fmtSignedKRW = (v) => `${v>0?'+':v<0?'−':''}${fmtKRW(Math.abs(v ?? 0))}`;
const fmtSignedPct = (v) => {
  const n = Number(v ?? 0); return `${n>0?'+':n<0?'−':''}${Math.abs(n).toFixed(1)}%`;
};
</script>

<style scoped>
.account-container { max-width:1280px; margin:0 auto; padding:0 24px 32px; }
.account-grid { display:grid; grid-template-columns:260px 1fr; gap:40px; align-items:start; }
.acc-body { display:grid; gap:20px; min-width:0; position:relative; z-index:1; }

/* 카드 */
.card{ background:#fff; border:1px solid #d9e2ef; border-radius:16px; box-shadow:0 10px 28px rgba(17,24,39,0.07); }
.card--section{ padding:18px 18px 20px; }
.card__header{ margin-bottom:8px; }
.card__header h2,.card__header h3{ font-size:16px; font-weight:800; color:#2b3240; letter-spacing:.2px; }

/* 내용 레이아웃 */
.card__content.column{ display:grid; gap:6px; }
.card__content.grid-3{ display:grid; grid-template-columns: repeat(3,1fr); gap:16px; }

/* 미니 카드 */
.mini-card{ border:1px solid #e6ecf5; border-radius:12px; padding:14px; background:#fbfdff; }
.mini-card__top{ display:flex; align-items:center; justify-content:space-between; margin-bottom:8px; gap:8px; }
.mini-label{ font-size:12px; font-weight:800; color:#8b95a1; }
.mini-chip{ display:inline-flex; align-items:center; gap:6px; padding:6px 10px; border-radius:999px; background:#f1f5ff; color:#1f3b8a; font-weight:800; border:1px solid #d9e8ff; }
.mini-value{ text-align:right; font-size:20px; font-weight:900; color:#222; }
.mini-sub{ margin-top:4px; font-size:12px; font-weight:800; color:#8b95a1; }
.mini-sub[data-negative="false"]{ color:#16a34a; } /* 이익 */
.mini-sub[data-negative="true"] { color:#ef4444; } /* 손실 */

/* 타이포 */
.label{ font-size:13px; font-weight:800; color:#7b8794; }
.headline{ font-size:28px; font-weight:900; letter-spacing:-.2px; }

/* 월 수익 */
.pnl-total{ font-size:22px; font-weight:900; }
.pnl-sub{ display:flex; align-items:center; gap:10px; font-weight:800; }
.badge{ display:inline-flex; align-items:center; gap:6px; padding:4px 10px; border-radius:999px; font-size:12px; font-weight:900; border:1px solid #ffd5d5; background:#fff1f1; color:#ef4444; }
.badge--sell::before{ content:"⛔"; font-size:12px; }
.muted{ color:#8b95a1; }

/* 반응형 */
@media (max-width:1200px){ .card__content.grid-3{ grid-template-columns:1fr 1fr; } }
@media (max-width:1100px){ .account-grid{ grid-template-columns:220px 1fr; } }
@media (max-width:960px){ .account-grid{ grid-template-columns:1fr; } .card__content.grid-3{ grid-template-columns:1fr; } }
</style>
