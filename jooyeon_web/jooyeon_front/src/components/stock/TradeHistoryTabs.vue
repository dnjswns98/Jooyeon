<template>
  <div class="card">
    <div class="card-header">
      <h4>주문내역</h4>
    </div>

    <div class="card-body">
      <div class="tabs-row">
        <div class="tabs">
          <button :class="{ active: activeTab === 'open' }" @click="switchTab('open')">대기</button>
          <button :class="{ active: activeTab === 'completed' }" @click="switchTab('completed')">완료</button>
        </div>
      </div>

      <div v-if="currentLoading" class="hint">불러오는 중…</div>
      <div v-else-if="currentError" class="hint error">에러: {{ currentError }}</div>

      <template v-else-if="activeTab === 'open'">
        <div v-if="openRows.length === 0" class="empty">대기 중인 주문이 없습니다.</div>
        <table v-else class="table">
          <thead>
            <tr>
              <th class="left">일시</th>
              <th class="center">구분</th>
              <th class="right">대기수량</th>
              <th class="right">체결가</th>
              <th class="center">상태</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="r in openRows" :key="r.id">
              <td class="left">{{ r.time }}</td>
              <td class="center" :class="r.side === 'BUY' ? 'buy' : 'sell'">{{ r.sideText }}</td>
              <td class="right">{{ formatQty(r.notQty) }}주</td>
              <td class="right">
                <template v-if="r.qty > 0">{{ r.isMarket? "시장가":formatKRW(r.price) }}</template>
                <template v-else>-</template>
              </td>
              <td class="center">
                <span :class="['status', r.status]">{{ r.statusText }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </template>

      <template v-else>
        <div v-if="completedRows.length === 0" class="empty">완료된 주문이 없습니다.</div>
        <table v-else class="table">
          <thead>
            <tr>
              <th class="left">일시</th>
              <th class="center">구분</th>
              <th class="right">체결수량</th>
              <th class="right">체결가</th>
              <th class="center">상태</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="r in completedRows" :key="r.id">
              <td class="left">{{ r.time }}</td>
              <td class="center" :class="r.side === 'BUY' ? 'buy' : 'sell'">{{ r.sideText }}</td>
              <td class="right">{{ formatQty(r.qty) }}주</td>
              <td class="right">
                <template v-if="r.qty > 0">{{ r.isMarket? "시장가":formatKRW(r.price) }}</template>
                <template v-else>-</template>
              </td>
              <td class="center">
                <span :class="['status', r.status]">{{ r.statusText }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, watch, computed, onMounted, onBeforeUnmount } from 'vue';
import { useToastStore } from '@/stores/toast';
import { getOpenOffers, getCompletedOffers } from '@/api/trading/tradingApi';

const props = defineProps({
  stockCode: { type: String, required: true },
});

const toast = useToastStore();

const activeTab = ref('open');

const openRows = ref([]);
const completedRows = ref([]);

const openLoading = ref(false);
const openError = ref('');

const completedLoading = ref(false);
const completedError = ref('');

const currentLoading = computed(() =>
  activeTab.value === 'open' ? openLoading.value : completedLoading.value
);
const currentError = computed(() =>
  activeTab.value === 'open' ? openError.value : completedError.value
);

function switchTab(tab) {
  activeTab.value = tab;
  if (tab === 'open' && openRows.value.length === 0) fetchOpen();
  if (tab === 'completed' && completedRows.value.length === 0) fetchCompleted();
}

async function fetchOpen() {
  if (!props.stockCode) return;
  openLoading.value = true;
  openError.value = '';
  try {
    const { data } = await getOpenOffers(props.stockCode);
    const OPEN_SET = new Set(['OPEN','PARTIAL']);
    openRows.value = (data || [])
      .filter(d => OPEN_SET.has(String(d.status).toUpperCase()) && (d.notTraded ?? 1) > 0)
      .map(d => toRow(d, false));
  } catch (e) {
    console.error(e);
    openError.value = e?.response?.data?.message || '미체결 주문을 불러오지 못했습니다.';
    openRows.value = [];
  } finally {
    openLoading.value = false;
  }
}

async function fetchCompleted() {
  if (!props.stockCode) return;
  completedLoading.value = true;
  completedError.value = '';
  try {
    const { data } = await getCompletedOffers(props.stockCode);
    const DONE_SET = new Set(['FILLED','CANCELED']);
    completedRows.value = (data || [])
      .filter(d => DONE_SET.has(String(d.status).toUpperCase()))
      .map(d => toRow(d, true));
    console.log(completedRows.value)
  } catch (e) {
    console.error(e);
    completedError.value = e?.response?.data?.message || '완료 주문을 불러오지 못했습니다.';
    completedRows.value = [];
  } finally {
    completedLoading.value = false;
  }
}

function toRow(o, isCompleted) {
  const st = String(o.status || '').toUpperCase();
  const side = String(o.type || '').toUpperCase();
  const t = isCompleted ? (o.updatedAt || o.createdAt) : (o.createdAt || o.updatedAt);

  return {
    id: o.offerId || cryptoRandomId(),
    time: fmtTime(t),
    side,
    sideText: side === 'BUY' ? '매수' : '매도',
    qty: n(o.traded ?? 0),  // 체결수량
    notQty: n(o.notTraded ?? 0),
    price: n(o.price ?? 0), // 체결가(정보 없으면 주문가)
    status: st,
    isMarket: o.isMarket,
    statusText: statusTextFrom(st),
  };
}

function statusTextFrom(st) {
  switch (st) {
    case 'OPEN': return '대기';
    case 'PARTIAL': return '부분체결';
    case 'FILLED': return '체결완료';
    case 'CANCELED': return '취소';
    default: return '기타';
  }
}

const n = (v) => (Number.isFinite(Number(v)) ? Number(v) : 0);
const formatKRW = (v) => `₩${n(v).toLocaleString('ko-KR')}`;
const formatQty = (v) => n(v).toLocaleString('ko-KR');

function fmtTime(v) {
  if (!v) return '-';
  try {
    const d = typeof v === 'string' || typeof v === 'number' ? new Date(v) : v;
    if (Number.isNaN(d.getTime())) return '-';
    const yy = d.getFullYear();
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const dd = String(d.getDate()).padStart(2, '0');
    const hh = String(d.getHours()).padStart(2, '0');
    const mi = String(d.getMinutes()).padStart(2, '0');
    const ss = String(d.getSeconds()).padStart(2, '0');
    return `${yy}-${mm}-${dd} ${hh}:${mi}:${ss}`;
  } catch { return '-'; }
}
function cryptoRandomId() {
  try { return crypto.randomUUID(); } catch { return String(Date.now()) + Math.random(); }
}

onMounted(() => {
  fetchOpen(); // 기본 '대기'
});

watch(
  () => props.stockCode,
  () => {
    openRows.value = [];
    completedRows.value = [];
    openError.value = '';
    completedError.value = '';
    if (activeTab.value === 'open') fetchOpen();
    else fetchCompleted();
  }
);

let refreshTimer = null;
const refreshBoth = () => {
  clearTimeout(refreshTimer);
  refreshTimer = setTimeout(() => {
    // 현재 탭과 무관하게 둘 다 최신화
    fetchOpen();
    fetchCompleted();
  }, 150);
};

watch(
  [() => toast.isVisible, () => toast.type],
  ([visible, type]) => {
    const t = String(type).toLowerCase();
    if (visible) {
      refreshBoth();
    }
  }
);

onBeforeUnmount(() => {
  clearTimeout(refreshTimer);
});
</script>

<style scoped>
.card { border: 1px solid #e9ecef; border-radius: 12px; background: #fff; }

/* 제목 더 작게 */
.card-header { padding: 10px 16px; border-bottom: 1px solid #f1f3f5; }
.title { margin: 0; font-size: 14px; font-weight: 700; color: #374151; }

/* 제목 아래 탭 영역 */
.card-body {
  padding: 12px 16px;
  max-height: 150px; /* Adjust as needed */
  overflow-y: auto;
}
.tabs-row { display: flex; align-items: center; gap: 12px; margin: 4px 0 12px; }
.tabs { display: inline-flex; gap: 8px; }
.tabs button {
  padding: 4px 7px; border: 1px solid #e5e7eb; background: #f8fafc; border-radius: 8px;
  font-weight: 600; color: #6b7280; cursor: pointer;
}
.tabs button.active { background: #fff; color: #111827; border-color: #111827; }

.hint { color: #6b7280; }
.hint.error { color: #e03131; }
.empty { text-align: center; color: #868e96; padding: 20px 0; }

.table { width: 100%; border-collapse: collapse; }
th, td { padding: 10px 8px; border-bottom: 1px solid #f1f3f5; font-size: 14px; }
.left { text-align: left; } .center { text-align: center; } .right { text-align: right; }

.buy { color: #d64545; font-weight: 700; }
.sell { color: #4575d6; font-weight: 700; }

.status { padding: 3px 8px; border-radius: 999px; font-size: 12px; font-weight: 700; }
.status.FILLED { background: #fff5f5; color: #c92a2a; }
.status.CANCELLED { background: #f1f3f5; color: #495057; }
.status.OPEN,
.status.PARTIAL { background: #eef2ff; color: #3b5bdb; }
</style>
