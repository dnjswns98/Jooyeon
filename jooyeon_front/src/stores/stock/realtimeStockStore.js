import { defineStore } from 'pinia';
import { getStockList } from '@/api/stock/stockInfoApi';
import { tryDecodeEnvelope } from '@/lib/ws/proto.js';
import { client } from '@/lib/ws/wsClientManager';
import { bus } from '@/lib/ws/ws.js';

export const useRealtimeStockStore = defineStore('realtimeStock', {
  state: () => ({
    stocks: [],
    loading: false,
  }),
  actions: {
    async fetchRealtimeStocks(stockCodes = []) {
      console.log('fetchRealtimeStocks started');
      console.log('stockCodes argument:', stockCodes);
      this.loading = true;
      try {
        let fetchedStocks = [];
        if (stockCodes.length > 0) {
          console.log('Fetching individual stocks...');
          const stockPromises = stockCodes.map(code => getStock(code));
          const responses = await Promise.all(stockPromises);
          fetchedStocks = responses.map(data => data.data); // Assuming getStock returns { data: stockObject }
          console.log('Fetched individual stocks responses:', responses);
        } else {
          console.log('Fetching top 10 stocks...');
          const response = await getStockList(0, 10);
          fetchedStocks = response.data.content;
          console.log('Fetched top 10 stocks response:', response);
        }

        console.log('Raw fetchedStocks:', fetchedStocks);

        if (fetchedStocks && fetchedStocks.length > 0) {
          this.stocks = fetchedStocks.map(stock => ({
            ...stock,
            price: stock.currentPrice || stock.price || null,
            change: stock.change || 0,
            changePercent: stock.changePercent || '0.00',
            isPositive: (stock.change || 0) >= 0,
            sparklineData: Array.from({ length: 20 }, () => 50),
          }));
          console.log('Updated this.stocks:', this.stocks);
        } else {
          console.log('No stocks fetched or fetchedStocks is empty.');
        }
      } catch (error) {
        console.error('Error fetching realtime stocks:', error);
      } finally {
        this.loading = false;
        console.log('fetchRealtimeStocks finished. Loading set to:', this.loading);
      }
    },

    subscribeToUpdates() {
      const symbols = this.stocks.map(stock => stock.stockCode);
      if (symbols.length > 0) {
        client.subscribeRaw(['trades'], symbols);
      }
    },

    unsubscribeFromUpdates() {
      const symbols = this.stocks.map(stock => stock.stockCode);
      if (symbols.length > 0) {
        client.unsubscribeRaw(['trades'], symbols);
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
