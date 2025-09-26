import { defineStore } from 'pinia';
import { getStockList, searchStocks, fetchCurrentPrice } from '@/api/stock/stockInfoApi';
import { getAllLatestTicks } from '@/api/stock/tickApi';
import { tryDecodeEnvelope } from '@/lib/ws/proto.js';
import { client } from '@/lib/ws/wsClientManager'; // Import singleton
import { bus } from '@/lib/ws/ws.js';

export const useStockListStore = defineStore('stockList', {
  state: () => ({
    stocks: new Map(), // Array에서 Map으로 변경
    page: 0,
    loading: false,
    hasMore: true,
    tickDataCache: new Map(),
    isWebSocketConnected: true,
    fallbackIntervalId: null,
  }),
  actions: {
    init() {
      this.setupListeners();
      this.subscribeToUpdates();
    },
    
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
          data.content.forEach(stock => {
            const cachedTick = this.tickDataCache.get(stock.stockCode);
            const price = cachedTick?.price || stock.currentPrice || stock.price || null;
            const change = cachedTick?.change || stock.change || 0;
            const changePercent = cachedTick?.changePercent || stock.changePercent || '0.00';
            
            const augmentedStock = {
              ...stock,
              price: price ? Number(price) : null,
              change: Number(change),
              changePercent: changePercent,
              isPositive: Number(change) >= 0,
              sparklineData: Array.from({ length: 20 }, () => price ? Number(price) / 1000 : 50),
            };
            this.stocks.set(stock.stockCode, augmentedStock); // .push 대신 .set 사용
          });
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
      this.stocks.clear(); // stocks = [] 대신 clear() 사용
      this.page = 0;
      this.hasMore = true;
      await this.fetchStocks(keyword);
    },

    async resetAndFetch(keyword = '') {
      this.$reset();
      await this.loadLatestTicksFromRedis();
      await this.fetchStocks(keyword);
    },

    async loadLatestTicksFromRedis() {
      try {
        const response = await getAllLatestTicks();
        if (response.status === 'success' && response.data) {
          this.tickDataCache.clear();
          Object.entries(response.data).forEach(([symbol, tickData]) => {
            this.tickDataCache.set(symbol, tickData);
          });
        }
      } catch (error) {
        console.error('[StockListStore] Failed to load latest ticks from Redis:', error);
      }
    },

    subscribeToUpdates() {
      client.subscribeRaw(['trades']);
    },

    unsubscribeFromUpdates() {
      client.unsubscribeRaw(['trades']);
    },
    
    setupListeners() {
      this.isWebSocketConnected = client.connected;
      if (!this.isWebSocketConnected) this.startFallback();
      bus.on('raw', this.handleRawMessage);
      bus.on('open', this.handleWsOpen);
      bus.on('close', this.handleWsClose);
    },

    teardownListeners() {
      bus.off('raw', this.handleRawMessage);
      bus.off('open', this.handleWsOpen);
      bus.off('close', this.handleWsClose);
      this.stopFallback();
    },

    handleRawMessage(buf) {
      if (!this.isWebSocketConnected) this.handleWsOpen();
      
      const envelope = tryDecodeEnvelope(buf);
      if (!envelope || !envelope.trade) return;
      
      const trade = envelope.trade;
      if (!trade.symbol) return;

      const existingStock = this.stocks.get(trade.symbol); // findIndex 대신 .get 사용 (O(1))
      if (existingStock) {
        const price = Number(trade.price);
        if (!Number.isFinite(price)) return;

        const change = Number(trade.change || 0);
        const changePercent = trade.changePercent || '0.00';

        // Map에서 직접 객체 업데이트 (반응성 유지)
        existingStock.price = price;
        existingStock.change = change;
        existingStock.changePercent = changePercent;
        existingStock.isPositive = change >= 0;
        existingStock.sparklineData.push(price / 1000);
        existingStock.sparklineData.shift();
      }
    },

    handleWsOpen() {
      this.isWebSocketConnected = true;
      this.stopFallback();
    },

    handleWsClose() {
      this.isWebSocketConnected = false;
      this.startFallback();
    },

    startFallback() {
      if (this.fallbackIntervalId) return;

      const stockArray = Array.from(this.stocks.values());
      let currentIndex = 0;

      this.fallbackIntervalId = setInterval(() => {
        if (this.stocks.size === 0 || this.isWebSocketConnected) {
          this.stopFallback();
          return;
        }

        const batchSize = 18;
        const endIndex = Math.min(currentIndex + batchSize, stockArray.length);
        const batch = stockArray.slice(currentIndex, endIndex);

        batch.forEach(async (stock) => {
          try {
            const priceStr = await fetchCurrentPrice(stock.stockCode);
            const price = Number(priceStr);
            if (!Number.isNaN(price)) {
              const stockToUpdate = this.stocks.get(stock.stockCode);
              if (stockToUpdate) {
                stockToUpdate.price = price;
              }
            }
          } catch (e) {}
        });

        currentIndex = (endIndex >= stockArray.length) ? 0 : endIndex;
      }, 1000);
    },

    stopFallback() {
      if (this.fallbackIntervalId) {
        clearInterval(this.fallbackIntervalId);
        this.fallbackIntervalId = null;
      }
    },

    $reset() {
      this.stocks.clear(); // stocks = [] 대신 clear() 사용
      this.page = 0;
      this.loading = false;
      this.hasMore = true;
      this.tickDataCache.clear();
      this.stopFallback();
    },
  },
});
