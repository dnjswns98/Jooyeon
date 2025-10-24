<template>
  <div class="account-container">
    <div class="account-grid">
      <!-- 좌측 네비: URL 변경 없이 v-model로 제어 -->
      <AccountNav v-model="selected" />

      <!-- 우측 본문: 선택된 탭 렌더링 -->
      <section class="acc-body">
        <AssetTab   v-if="selected==='asset'" />
        <MyInvestmentTab v-else-if="selected==='invest'"/>
        <TradesTab  v-else-if="selected==='trades'" />
        <OrdersTab  v-else-if="selected==='orders'" />
        <SettingsTab v-else-if="selected==='settings'" />
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue';
import AccountNav from '@/components/account/AccountNav.vue';

// 탭 컴포넌트 분리
import AssetTab   from '@/components/account/AssetTab.vue';
import TradesTab  from '@/components/account/TradesTab.vue';
import OrdersTab  from '@/components/account/OrdersTab.vue';
import SettingsTab from '@/components/account/SettingsTab.vue';
import MyInvestmentTab from '@/components/account/MyInvestmentTab.vue';

const selected = ref('asset');
</script>

<style scoped>
.account-container { max-width:1280px; margin:0 auto; padding:0 24px 32px; }
.account-grid { display:grid; grid-template-columns:260px 1fr; gap:40px; align-items:start; }
.acc-body { display:grid; gap:20px; min-width:0; }
@media (max-width:1100px){ .account-grid{ grid-template-columns:220px 1fr; } }
@media (max-width:960px){ .account-grid{ grid-template-columns:1fr; } }
</style>
