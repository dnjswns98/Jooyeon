import { defineStore } from 'pinia';
import { getStockList, searchStocks } from '@/api/stock/stockInfoApi';

export const useSidebarStockListStore = defineStore('sidebarStockList', {
  state: () => ({
    stocks: [],
    page: 0,
    loading: false,
    hasMore: true,
    socket: null,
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

    async resetAndFetch(keyword = '') {
      this.$reset();
      await this.fetchStocks(keyword);
    },

    async fetchAndSubscribe(stockCodes) {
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
        this.connectWebSocket();
      } catch (error) {
        console.error('Error fetching stocks by codes:', error);
      } finally {
        this.loading = false;
      }
    },

    connectWebSocket() {
      const wsUrl = 'wss://j13d205a.p.ssafy.io/ws';
      if (this.socket && this.socket.readyState < 2) return;

      this.socket = new WebSocket(wsUrl);

      this.socket.onopen = () => {
        console.log('WebSocket connected for sidebar stock list.');
        const symbols = this.stocks.map(s => s.stockCode).filter(Boolean);
          if (symbols.length > 0) {
            this.socket.send(JSON.stringify({
              type: 'subscribe',
              channel: 'tick',
              symbols,
            }));
          }
      };

      this.socket.onmessage = (event) => {
        try {
          const payload = JSON.parse(event.data);
          const msgs = Array.isArray(payload) ? payload : [payload];
          const stockMap = new Map(this.stocks.map(s => [s.stockCode, s]));

          for (const m of msgs) {
            if (!m || typeof m !== 'object') continue;
            if (String(m.type || '').toLowerCase() !== 'tick') continue;

            const code = m.symbol;
            const item = stockMap.get(code);
            if (!item) continue;

            const price = Number(m.price);
            if (!Number.isFinite(price)) continue;

            const chg  = Number(m.change ?? 0);
            let chgPct = m.changePercent;
            if (chgPct == null) {
              chgPct = '0.00';
            } else {
              chgPct = typeof chgPct === 'number' ? chgPct.toFixed(2) : String(chgPct);
            }

            item.price = price;
            item.change = chg;
            item.changePercent = chgPct;
            item.isPositive = chg >= 0;
            item.sparklineData = [...item.sparklineData.slice(1), item.price];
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
        setTimeout(() => this.connectWebSocket(), 5000);
      };
    },

    closeWebSocket() {
      if (this.socket) {
        this.socket.onclose = null;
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
    },
  },
});
