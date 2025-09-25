import { defineStore } from 'pinia';
import { getMyHoldings } from '@/api/stock/stockInfoApi';
import { bus } from '@/lib/ws/ws';
import { client } from '@/lib/ws/wsClientManager';

// Helper function to calculate derived properties
const calculateDerived = (holding) => {
  const purchaseValue = holding.quantity * holding.avgPrice;
  const evalValue = holding.quantity * (holding.currentPrice || holding.avgPrice);
  const evalProfitLoss = evalValue - purchaseValue;
  const rateOfReturn = purchaseValue > 0 ? (evalProfitLoss / purchaseValue) * 100 : 0;
  return { evalValue, evalProfitLoss, rateOfReturn };
};

export const useHoldingStore = defineStore('holding', {
  state: () => ({
    holdings: [],
    loading: false,
    page: 0,
    hasMore: true,
  }),
  getters: {
    totalEvaluationValue: (state) => {
      return state.holdings.reduce((total, holding) => {
        return total + holding.evalValue;
      }, 0);
    },
  },
  actions: {
    getHoldingByStockCode(stockCode) {
      return holdings.value.find(h => h.stockCode === stockCode);
    },
    
    async fetchHoldings() {
      if (this.loading || !this.hasMore) return;
      this.loading = true;
      try {
        const response = await getMyHoldings(this.page, 20);
        const data = response.data;
        if (data.content && data.content.length > 0) {
          const augmentedHoldings = data.content.map(h => {
            const holding = {
              ...h,
              currentPrice: h.avgPrice, // Initialize with avgPrice
              change: 0,
              changePercent: '0.00',
            };
            const derived = calculateDerived(holding);
            return { ...holding, ...derived };
          });
          this.holdings.push(...augmentedHoldings);
          this.subscribeToTicks(); // Subscribe after fetching
          this.page++;
        }
        if (data.last) {
          this.hasMore = false;
        }
      } catch (error) {
        console.error('Error fetching holdings:', error);
      } finally {
        this.loading = false;
      }
    },

    handleTick(tick) {
      const holdingIndex = this.holdings.findIndex(h => h.stockCode === (tick.symbol || tick.stockCode));
      if (holdingIndex === -1) return;

      const price = Number(tick.price || tick.last || tick.close || tick.c);
      if (!Number.isFinite(price)) return;

      const updatedHolding = {
        ...this.holdings[holdingIndex],
        currentPrice: price,
        change: Number(tick.change || 0),
        changePercent: tick.changePercent || '0.00',
      };
      
      const derived = calculateDerived(updatedHolding);

      // Update the holding in place with all new values
      this.holdings[holdingIndex] = { ...updatedHolding, ...derived };
    },

    setupListeners() {
      bus.on('tick', this.handleTick);
    },

    teardownListeners() {
      bus.off('tick', this.handleTick);
    },

    subscribeToTicks() {
      this.holdings.forEach(holding => {
        client.subscribe(holding.stockCode, [], true, false);
      });
    },

    unsubscribeFromTicks() {
      this.holdings.forEach(holding => {
        client.unsubscribe(holding.stockCode);
      });
    },

    reset() {
      this.unsubscribeFromTicks(); // Unsubscribe from old holdings before clearing
      this.holdings = [];
      this.loading = false;
      this.page = 0;
      this.hasMore = true;
    },
  },
});
