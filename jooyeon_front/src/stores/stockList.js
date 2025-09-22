import { defineStore } from 'pinia';
import { getStockList, searchStocks } from '@/api/stock/stockInfoApi';
import { tryDecodeEnvelope } from '@/lib/ws/proto.js';
import { WsClient, bus } from '@/lib/ws/ws.js';

export const useStockListStore = defineStore('stockList', {
  state: () => ({
    stocks: [],
    page: 0,
    loading: false,
    hasMore: true,
    client: null, // socket 대신 client 사용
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
            // API에서 실제 가격 데이터가 있으면 사용, 없으면 임시값 (웹소켓으로 업데이트 예정)
            const price = stock.currentPrice || stock.price || null;
            
            return {
              ...stock,
              price: price, // null이면 "데이터 로딩 중" 상태로 표시
              change: stock.change || 0,
              changePercent: stock.changePercent || '0.00',
              isPositive: (stock.change || 0) >= 0,
              sparklineData: Array.from({ length: 20 }, () => 50), // 기본 스파크라인 (웹소켓으로 업데이트됨)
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
      if (this.client && this.client.connected) return;

      this.client = new WsClient();
      this.client.connect().then(() => {
        console.log('WsClient connected for stock list.');
        this.client.subscribeRaw(['trades']);
      });

      bus.on('raw', (buf) => {
        const envelope = tryDecodeEnvelope(buf);
        if (!envelope) return;
        
        if (envelope.trade) {
          const trade = envelope.trade;
          if (!trade || !trade.symbol) return;

          const stockIndex = this.stocks.findIndex(s => s.stockCode === trade.symbol);
          if (stockIndex === -1) return;

          const price = Number(trade.price);
          if (!Number.isFinite(price)) return;

          const change = Number(trade.change || 0);
          const changePercent = trade.changePercent || '0.00';

          this.stocks[stockIndex] = {
            ...this.stocks[stockIndex],
            price: price,
            change: change,
            changePercent: changePercent,
            isPositive: change >= 0,
            sparklineData: [...this.stocks[stockIndex].sparklineData.slice(1), price / 1000],
          };
        }
      });

      bus.on('error', (error) => {
        console.error('WsClient Error:', error);
      });

      bus.on('close', () => {
        console.log('WsClient disconnected. Attempting to reconnect...');
        setTimeout(() => this.connectWebSocket(), 5000);
      });
    },

    closeWebSocket() {
      if (this.client) {
        this.client.destroy();
        this.client = null;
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
