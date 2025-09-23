import { defineStore } from 'pinia';
import { getStockList, searchStocks } from '@/api/stock/stockInfoApi';
import { client } from '@/lib/ws/wsClientManager'; // Import singleton
import { bus } from '@/lib/ws/ws.js';

export const useSidebarStockListStore = defineStore('sidebarStockList', {
  state: () => ({
    stocks: [],
    page: 0,
    loading: false,
    hasMore: true,
  }),
  actions: {
    async fetchStocks(keyword = '') {
      if (this.loading || !this.hasMore) return;

      this.loading = true;
      try {
        const pageSize = this.page === 0 ? 40 : 20;
        const response = keyword
          ? await searchStocks(keyword, this.page, pageSize)
          : await getStockList(this.page, pageSize);

        const data = response.data;

        if (data.content && data.content.length > 0) {
          const augmentedStocks = data.content.map(stock => {
            const price = Math.random() * 200000 + 5000;
            return {
              ...stock,
              price: Math.round(price),
              change: 0,
              changePercent: '0.00',
              isPositive: true,
              sparklineData: Array.from({ length: 20 }, () => price / (Math.random() * 0.1 + 0.95) / 2000),
            };
          });
          this.stocks.push(...augmentedStocks);
          this.page++;
        }

        if (data.last) {
          this.hasMore = false;
        }
      } catch (error) {
        console.error('Error fetching stocks:', error);
        this.hasMore = false;
      } finally {
        this.loading = false;
      }
    },

    async searchStocks(keyword) {
      this.stocks = [];
      this.page = 0;
      this.hasMore = true;
      await this.fetchStocks(keyword);
    },

    async resetAndFetch(stockCodes) {
      if (!stockCodes || stockCodes.length === 0) {
        this.stocks = [];
        return;
      }
      this.$reset();
      this.loading = true;
      try {
        const response = await searchStocks(stockCodes.join(','), 0, stockCodes.length);
        const data = response.data;
        if (data.content && data.content.length > 0) {
          const augmentedStocks = data.content.map(stock => {
            const price = Math.random() * 200000 + 5000;
            return {
              ...stock,
              price: Math.round(price),
              change: 0,
              changePercent: '0.00',
              isPositive: true,
            };
          });
          this.stocks = augmentedStocks;
        }
      } catch (error) {
        console.error('Error fetching stocks by codes:', error);
      } finally {
        this.loading = false;
      }
    },

    subscribeToUpdates(symbols) {
      if (symbols && symbols.length > 0) {
        client.send({
          op: 'subscribe',
          symbols,
          streams: { ticks: true }
        });
      }
    },

    unsubscribeFromUpdates(symbols) {
      if (symbols && symbols.length > 0) {
        symbols.forEach(symbol => client.unsubscribe(symbol));
      }
    },

    setupListeners() {
      bus.on('tick', this.handleTickMessage);
    },

    teardownListeners() {
      bus.off('tick', this.handleTickMessage);
    },

    handleTickMessage(m) {
      if (!m || typeof m !== 'object') return;

      const code = m.symbol;
      const stockIndex = this.stocks.findIndex(s => s.stockCode === code);
      if (stockIndex === -1) return;

      const item = this.stocks[stockIndex];
      const price = Number(m.price);
      if (!Number.isFinite(price)) return;

      const chg  = Number(m.change ?? 0);
      let chgPct = m.changePercent ?? '0.00';
      chgPct = typeof chgPct === 'number' ? chgPct.toFixed(2) : String(chgPct);

      this.stocks[stockIndex] = {
        ...item,
        price: price,
        change: chg,
        changePercent: chgPct,
        isPositive: chg >= 0,
        sparklineData: [...item.sparklineData.slice(1), item.price],
      };
    },

    $reset() {
      this.stocks = [];
      this.page = 0;
      this.loading = false;
      this.hasMore = true;
    },
  },
});
