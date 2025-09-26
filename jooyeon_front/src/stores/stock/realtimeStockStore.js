import { defineStore } from 'pinia';
import { getStockList, fetchCurrentPrice } from '@/api/stock/stockInfoApi';
import { tryDecodeEnvelope } from '@/lib/ws/proto.js';
import { client } from '@/lib/ws/wsClientManager';
import { bus } from '@/lib/ws/ws.js';

export const useRealtimeStockStore = defineStore('realtimeStock', {
  state: () => ({
    stocks: new Map(),
    loading: false,
    page: 0,
    pageSize: 20,
    hasMore: true,
    isWebSocketConnected: true,
    fallbackIntervalId: null,
  }),
  actions: {
    init() {
      this.setupListeners();
      this.subscribeToUpdates();
    },
    
    async resetAndFetch() {
      this.$reset();
      await this.fetchStocks();
    },

    async loadMoreStocks() {
      if (this.loading || !this.hasMore) {
        return;
      }
      this.page++;
      await this.fetchStocks();
    },

    async fetchStocks() {
      this.loading = true;
      try {
        const response = await getStockList(this.page, this.pageSize);
        const data = response.data;

        if (data.content && data.content.length > 0) {
          data.content.forEach(stock => {
            const augmentedStock = {
              ...stock,
              price: stock.currentPrice || stock.price || null,
              change: stock.change || 0,
              changePercent: stock.changePercent || '0.00',
              isPositive: (stock.change || 0) >= 0,
              sparklineData: Array.from({ length: 20 }, () => 50),
            };
            this.stocks.set(stock.stockCode, augmentedStock);
          });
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

      const existingStock = this.stocks.get(trade.symbol);
      if (existingStock) {
        const price = Number(trade.price);
        if (!Number.isFinite(price)) return;

        const change = Number(trade.change || 0);
        const changePercent = trade.changePercent || '0.00';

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
      this.stocks.clear();
      this.page = 0;
      this.loading = false;
      this.hasMore = true;
      this.stopFallback();
    },
  },
});