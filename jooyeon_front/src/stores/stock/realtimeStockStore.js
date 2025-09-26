import { defineStore } from 'pinia';
import { getStockList, getStock } from '@/api/stock/stockInfoApi';
import { tryDecodeEnvelope } from '@/lib/ws/proto.js';
import { client } from '@/lib/ws/wsClientManager';
import { bus } from '@/lib/ws/ws.js';

const MAX_DISPLAY_STOCKS = 50; // 최대 표시할 주식 수

export const useRealtimeStockStore = defineStore('realtimeStock', {
  state: () => ({
    stocks: [],
    loading: false,
    page: 0,
    pageSize: 20, // Increased page size for better scroll experience
    hasMore: true,
    subscribedSymbols: new Set(),
  }),
  actions: {
    async fetchInitialStocks() {
      this.page = 0;
      this.hasMore = true;
      this.stocks = []; // Clear existing stocks for initial fetch
      await this.fetchStocksInternal();
    },

    async loadMoreStocks() {
      if (this.loading || !this.hasMore) {
        console.log('Already loading or no more stocks to load.');
        return;
      }
      this.page++;
      await this.fetchStocksInternal();
    },

    async fetchStocksInternal() {
      this.loading = true;
      try {
        console.log(`Fetching stocks for page ${this.page} with size ${this.pageSize}...`);
        const response = await getStockList(this.page, this.pageSize);
        const fetchedStocks = response.data.content;
        const totalElements = response.data.totalElements;

        if (fetchedStocks && fetchedStocks.length > 0) {
          const newStocks = fetchedStocks.map(stock => ({
            ...stock,
            price: stock.currentPrice || stock.price || null,
            change: stock.change || 0,
            changePercent: stock.changePercent || '0.00',
            isPositive: (stock.change || 0) >= 0,
            sparklineData: Array.from({ length: 20 }, () => 50),
          }));
          this.stocks.push(...newStocks);

          // Keep only the latest MAX_DISPLAY_STOCKS
          if (this.stocks.length > MAX_DISPLAY_STOCKS) {
            this.stocks.splice(0, this.stocks.length - MAX_DISPLAY_STOCKS);
          }

          this.hasMore = (this.stocks.length < totalElements);
        } else {
          this.hasMore = false;
        }
      } catch (error) {
        console.error('Error fetching stocks:', error);
        this.hasMore = false;
      } finally {
        this.loading = false;
      }
    },

    async fetchSpecificStocks(stockCodes) {
      this.loading = true;
      try {
        const stockPromises = stockCodes.map(code => getStock(code));
        const responses = await Promise.all(stockPromises);
        const fetchedStocks = responses.map(data => data.data);

        if (fetchedStocks && fetchedStocks.length > 0) {
          this.stocks = fetchedStocks.map(stock => ({
            ...stock,
            price: stock.currentPrice || stock.price || null,
            change: stock.change || 0,
            changePercent: stock.changePercent || '0.00',
            isPositive: (stock.change || 0) >= 0,
            sparklineData: Array.from({ length: 20 }, () => 50),
          }));
        } else {
          this.stocks = [];
        }
      } catch (error) {
        console.error('Error fetching specific stocks:', error);
        this.stocks = [];
      } finally {
        this.loading = false;
      }
    },

    subscribeToUpdates() {
      const symbolsToSubscribe = this.stocks.map(stock => stock.stockCode)
                                  .filter(symbol => !this.subscribedSymbols.has(symbol));
      if (symbolsToSubscribe.length > 0) {
        client.subscribeRaw(['ticks'], symbolsToSubscribe);
        symbolsToSubscribe.forEach(symbol => this.subscribedSymbols.add(symbol));
      }
    },

    unsubscribeFromUpdates() {
      const symbolsToUnsubscribe = Array.from(this.subscribedSymbols);
      if (symbolsToUnsubscribe.length > 0) {
        client.unsubscribeRaw(['ticks'], symbolsToUnsubscribe);
        this.subscribedSymbols.clear();
      }
    },
    
    setupListeners() {
      bus.on('raw', this.handleRawMessage);
    },

    teardownListeners() {
      bus.off('raw', this.handleRawMessage);
    },

    handleRawMessage(buf) {
      const envelope = tryDecodeEnvelope(buf);
      if (!envelope || !envelope.trade) return;
      
      const trade = envelope.trade;
      if (!trade.symbol) return;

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
    },
  },
});
