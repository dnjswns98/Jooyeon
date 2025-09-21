import { defineStore } from 'pinia';
import { getMyHoldings } from '@/api/stock/stockInfoApi';

export const useHoldingStore = defineStore('holding', {
  state: () => ({
    holdings: [],
    loading: false,
    page: 0,
    hasMore: true,
  }),
  actions: {
    async fetchHoldings() {
      if (this.loading || !this.hasMore) return;
      this.loading = true;
      try {
        const response = await getMyHoldings(this.page, 20);
        const data = response.data;
        if (data.content && data.content.length > 0) {
          this.holdings.push(...data.content);
          this.page++;
        }
        if (data.last) {
          this.hasMore = false;
        }
      } catch (error) {
        console.error('Error fetching holdings:', error);
      } finally {
        this.loading = false;
      }
    },
    reset() {
      this.holdings = [];
      this.loading = false;
      this.page = 0;
      this.hasMore = true;
    },
  },
});
