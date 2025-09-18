import { defineStore } from 'pinia';
import { getStockList, searchStocks } from '@/api/stock/stockInfoApi';

export const useStockListStore = defineStore('stockList', {
  state: () => ({
    stocks: [],
    page: 0,
    loading: false,
    hasMore: true,
    socket: null,
    keyword: '',
  }),
  actions: {
    async fetchStocks() {
      if (this.loading || !this.hasMore) return;

      this.loading = true;
      try {
        const pageSize = this.page === 0 ? 40 : 20;
        const response = this.keyword
          ? await searchStocks(this.keyword, this.page, pageSize)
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
      this.$reset();
      this.keyword = keyword;
      await this.fetchStocks();
    },

    connectWebSocket() {
      const wsUrl = 'wss://j13d205a.p.ssafy.io/ws';
      if (this.socket && this.socket.readyState < 2) return;

      this.socket = new WebSocket(wsUrl);

      this.socket.onopen = () => {
        console.log('WebSocket connected for stock list.');
      };

      this.socket.onmessage = (event) => {
        try {
          const updates = JSON.parse(event.data);
          // Assuming `updates` is an object like: { '005930': { price: 123, change: ... }, ... }

          const stockMap = new Map(this.stocks.map(s => [s.stockCode, s]));

          for (const code in updates) {
            const stockToUpdate = stockMap.get(code);
            if (stockToUpdate) {
              const update = updates[code];
              stockToUpdate.price = update.price;
              stockToUpdate.change = update.change;
              stockToUpdate.changePercent = update.changePercent;
              stockToUpdate.isPositive = parseFloat(update.change) >= 0;
              stockToUpdate.sparklineData = [...stockToUpdate.sparklineData.slice(1), update.price];
            }
          }
        } catch (e) {
          console.error('Error processing WebSocket message:', e);
        }
      };

      this.socket.onerror = (error) => {
        console.error('WebSocket Error:', error);
      };

      this.socket.onclose = () => {
        console.log('WebSocket disconnected. Attempting to reconnect...');
        // Optional: simple reconnect logic
        setTimeout(() => this.connectWebSocket(), 5000);
      };
    },

    closeWebSocket() {
      if (this.socket) {
        this.socket.onclose = null; // Prevent reconnection attempts
        this.socket.close();
        this.socket = null;
      }
    },

    $reset() {
      this.closeWebSocket();
      this.stocks = [];
      this.page = 0;
      this.loading = false;
      this.hasMore = true;
      this.keyword = '';
    },
  },
});
