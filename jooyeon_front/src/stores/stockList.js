import { defineStore } from 'pinia';
import { getStockList, searchStocks } from '@/api/stock/stockInfoApi';

export const useStockListStore = defineStore('stockList', {
  state: () => ({
    stocks: [],
    page: 0,
    loading: false,
    hasMore: true,
    socket: null,
    // keyword: '', // keyword를 state에서 제거
  }),
  actions: {
    async fetchStocks(keyword = '') { // keyword를 인자로 받음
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
      this.stocks = []; // 기존 목록을 비움
      this.page = 0;
      this.hasMore = true;
      await this.fetchStocks(keyword);
    },

    async resetAndFetch(keyword = '') {
      this.$reset();
      await this.fetchStocks(keyword);
    },

    connectWebSocket() {
      // const wsUrl = 'wss://j13d205a.p.ssafy.io/ws';
      const wsUrl = 'ws://localhost:9001';
      if (this.socket && this.socket.readyState < 2) return;

      this.socket = new WebSocket(wsUrl);

      this.socket.onopen = () => {
        console.log('WebSocket connected for stock list.');
        const symbols = this.stocks.map(s => s.stockCode).filter(Boolean);
          if (symbols.length > 0) {
            // 서버 프로토콜에 맞춰 수정하세요.
            // 예: {type:'subscribe', channel:'tick', symbols:[...]}
            this.socket.send(JSON.stringify({
              type: 'subscribe',
              channel: 'tick',
              symbols,
              // 필요시 배치 옵션 등
            }));
          }
      };

      this.socket.onmessage = (event) => {
        try {
          const payload = JSON.parse(event.data);
          const msgs = Array.isArray(payload) ? payload : [payload]; // ✅ 배치/단일 모두 지원
          const stockMap = new Map(this.stocks.map(s => [s.stockCode, s]));

          for (const m of msgs) {
            if (!m || typeof m !== 'object') continue;
            if (String(m.type || '').toLowerCase() !== 'tick') continue; // 리스트는 tick만 사용

            const code = m.symbol;
            const item = stockMap.get(code);
            if (!item) continue;

            const price = Number(m.price);
            if (!Number.isFinite(price)) continue;

            // 변화/변화% 우선: 서버가 주면 그대로, 없으면 0 처리(또는 필요시 계산)
            const chg  = Number(m.change ?? 0);
            let chgPct = m.changePercent;
            if (chgPct == null) {
              // 백엔드가 changePercent 미포함이면, 대체로 0.00으로
              // (참고: 기준가가 있으면 여기서 계산 가능)
              chgPct = '0.00';
            } else {
              chgPct = typeof chgPct === 'number' ? chgPct.toFixed(2) : String(chgPct);
            }

            // ✅ Pinia 반영
            item.price = price;
            item.change = chg;
            item.changePercent = chgPct;
            item.isPositive = chg >= 0;
            // 스파크라인은 가격 넣기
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
