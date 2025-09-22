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
        // push-gw에서 raw 메시지를 구독 (특별한 구독 메시지 없이 바로 수신)
      };

      this.socket.onmessage = (event) => {
        try {
          // push-gw에서 보내는 raw 메시지 파싱
          const envelope = JSON.parse(event.data);
          
          // Envelope의 Trade만 처리
          if (!envelope || envelope.type !== 'Trade') {
            return;
          }

          const trade = envelope.payload;
          if (!trade || !trade.stockCode) {
            return;
          }

          const stockMap = new Map(this.stocks.map(s => [s.stockCode, s]));
          const item = stockMap.get(trade.stockCode);
          if (!item) return;

          const price = Number(trade.price);
          if (!Number.isFinite(price)) return;

          // 이전 가격과 비교하여 변화량 계산
          const prevPrice = item.price || price;
          const change = price - prevPrice;
          const changePercent = prevPrice !== 0 ? ((change / prevPrice) * 100).toFixed(2) : '0.00';

          // ✅ Pinia 반영
          item.price = price;
          item.change = change;
          item.changePercent = changePercent;
          item.isPositive = change >= 0;
          
          // 스파크라인 데이터 업데이트 (최신 20개 유지)
          item.sparklineData = [...item.sparklineData.slice(1), price / 1000]; // 천원 단위로 정규화
          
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
