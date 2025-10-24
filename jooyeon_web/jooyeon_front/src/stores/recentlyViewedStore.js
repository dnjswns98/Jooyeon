import { defineStore } from 'pinia';

const RECENTLY_VIEWED_KEY = 'recentlyViewedStocks';

export const useRecentlyViewedStore = defineStore('recentlyViewed', {
  state: () => ({
    stocks: [],
  }),
  actions: {
    async loadStocks() {
      const storedStocks = localStorage.getItem(RECENTLY_VIEWED_KEY);
      if (storedStocks) {
        this.stocks = JSON.parse(storedStocks);
      }
      return this.stocks;
    },
    addStock(stock) {
      const existingIndex = this.stocks.findIndex(s => s.stockCode === stock.stockCode);
      if (existingIndex > -1) {
        // Move to the top
        this.stocks.splice(existingIndex, 1);
      }
      this.stocks.unshift(stock);
      // Keep the list to a certain size, e.g., 20
      if (this.stocks.length > 20) {
        this.stocks.pop();
      }
      localStorage.setItem(RECENTLY_VIEWED_KEY, JSON.stringify(this.stocks));
    },
  },
});
