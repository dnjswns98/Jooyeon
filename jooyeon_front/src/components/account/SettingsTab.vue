<template>
  <article class="card card--section">
    <header class="card__header"><h2>설정</h2></header>

    <div class="card__content column">
      <div class="desc">
        계좌를 초기화하면 <b>가용 현금/예약 현금/보유 주식</b> 등이 초기 상태로 리셋됩니다.
        진행 전에 꼭 확인하세요.
      </div>

      <div class="actions">
        <button class="btn-danger" :disabled="loading" @click="onReset">
          {{ loading ? '초기화 중…' : '계좌 초기화' }}
        </button>
        <span v-if="message" :class="['msg', ok ? 'ok' : 'err']">{{ message }}</span>
      </div>
    </div>
  </article>
</template>

<script setup>
import { ref } from 'vue';
import { resetAccount } from '@/api/account/accountApi';
import { useAccountStore } from '@/stores/account';

const loading = ref(false);
const message = ref('');
const ok = ref(false);

const accountStore = useAccountStore();

const onReset = async () => {
  if (!confirm('정말 계좌를 초기화하시겠습니까? 이 작업은 되돌릴 수 없습니다.')) return;

  try {
    loading.value = true;
    message.value = '';
    ok.value = false;

    await resetAccount();                 // ✅ /api/v1/account/reset 호출
    await Promise.all([
      accountStore.fetchAccount(),        // 최신 잔액/예약현금 갱신
      accountStore.fetchHoldings()        // 보유 주식 목록 갱신
    ]);

    ok.value = true;
    message.value = '계좌가 초기화되었습니다.';
  } catch (e) {
    console.error('계좌 초기화 실패:', e);
    ok.value = false;
    message.value = '초기화에 실패했습니다.';
  } finally {
    loading.value = false;
  }
};
</script>

<style scoped>
.card{ background:#fff; border:1px solid #d9e2ef; border-radius:16px; box-shadow:0 10px 28px rgba(17,24,39,0.07); }
.card--section{ padding:18px 18px 20px; }
.card__header{ margin-bottom:8px; }
.card__header h2{ font-size:16px; font-weight:800; color:#2b3240; }

.card__content.column{ display:grid; gap:12px; }
.desc{ font-size:14px; color:#4b5563; }
.actions{ display:flex; align-items:center; gap:12px; }

.btn-danger{
  padding:10px 14px; border-radius:10px; border:1px solid #fecaca;
  background:#fee2e2; color:#991b1b; font-weight:800; cursor:pointer;
}
.btn-danger:disabled{ opacity:.6; cursor:not-allowed; }
.msg{ font-size:13px; font-weight:700; }
.msg.ok{ color:#166534; } .msg.err{ color:#b91c1c; }
</style>
