import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { getAccountInfo, getHoldings } from '@/api/account/accountApi';

export const useAccountStore = defineStore('account', () => {
  const account = ref(null);
  const holdings = ref([]);

  const availableCash = computed(() => account.value?.balance || 0);

  function getHoldingByStockCode(stockCode) {
    return holdings.value.find(h => h.stockCode === stockCode);
  }

  async function fetchAccount() {
    try {
      const { data } = await getAccountInfo();
      account.value = data;
    } catch (error) {
      console.error('Failed to fetch account info:', error);
      account.value = null;
    }
  }

  async function fetchHoldings() {
    try {
      const { data } = await getHoldings();
      holdings.value = data.content; // Assuming pageable response
    } catch (error) {
      console.error('Failed to fetch holdings:', error);
      holdings.value = [];
    }
  }

  function clearAccountData() {
    account.value = null;
    holdings.value = [];
  }

  return {
    account,
    holdings,
    availableCash,
    fetchAccount,
    fetchHoldings,
    getHoldingByStockCode,
    clearAccountData
  };
});
