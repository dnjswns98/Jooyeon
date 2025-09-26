import { defineStore } from 'pinia';
import { getStockList, searchStocks } from '@/api/stock/stockInfoApi';
import { getAllLatestTicks } from '@/api/stock/tickApi';
import { tryDecodeEnvelope } from '@/lib/ws/proto.js';
import { client } from '@/lib/ws/wsClientManager'; // Import singleton
import { bus } from '@/lib/ws/ws.js';

export const useStockListStore = defineStore('stockList', {
  state: () => ({
    stocks: [],
    page: 0,
    loading: false,
    hasMore: true,
    tickDataCache: new Map(), // Redis에서 가져온 최신 tick 데이터 캐시
    // client is no longer needed here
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
            // Redis 캐시에서 최신 tick 데이터 확인
            const cachedTick = this.tickDataCache.get(stock.stockCode);
            
            // Redis 데이터가 있으면 우선 사용, 없으면 API 데이터 사용
            const price = cachedTick?.price || stock.currentPrice || stock.price || null;
            const change = cachedTick?.change || stock.change || 0;
            const changePercent = cachedTick?.changePercent || stock.changePercent || '0.00';
            
            return {
              ...stock,
              price: price ? Number(price) : null,
              change: Number(change),
              changePercent: changePercent,
              isPositive: Number(change) >= 0,
              sparklineData: Array.from({ length: 20 }, () => price ? Number(price) / 1000 : 50),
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
      await this.loadLatestTicksFromRedis();
      await this.fetchStocks(keyword);
    },

    // Redis에서 최신 tick 데이터 로드
    async loadLatestTicksFromRedis() {
      try {
        console.log('[StockListStore] Loading latest ticks from Redis...');
        const response = await getAllLatestTicks();
        
        if (response.status === 'success' && response.data) {
          // tick 데이터를 캐시에 저장
          this.tickDataCache.clear();
          Object.entries(response.data).forEach(([symbol, tickData]) => {
            this.tickDataCache.set(symbol, tickData);
          });
          console.log(`[StockListStore] Loaded ${this.tickDataCache.size} tick records from Redis`);
        } else {
          console.warn('[StockListStore] No tick data available from Redis');
        }
      } catch (error) {
        console.error('[StockListStore] Failed to load latest ticks from Redis:', error);
        // Redis 로드 실패해도 계속 진행 (API 데이터 사용)
      }
    },

    // New methods to manage subscriptions and listeners
    subscribeToUpdates() {
      // Subscribe to the raw trades channel using the singleton client
      client.subscribeRaw(['trades']);
    },

    unsubscribeFromUpdates() {
      // Unsubscribe from the raw trades channel
      client.unsubscribeRaw(['trades']);
    },
    
    setupListeners() {
      // The listener is now managed by this store, but the connection is global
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

      const price = Number(trade.price);
      if (!Number.isFinite(price)) return;

      const change = Number(trade.change || 0);
      const changePercent = trade.changePercent || '0.00';

      // 캐시 업데이트
      this.tickDataCache.set(trade.symbol, {
        price: price.toString(),
        change: change.toString(),
        changePercent: changePercent,
        volume: trade.volume?.toString() || '0',
        side: trade.side || 'U',
        ts: trade.ts?.toString() || Date.now().toString(),
      });

      // 현재 표시된 종목 목록에서 해당 종목 찾아서 업데이트
      const stockIndex = this.stocks.findIndex(s => s.stockCode === trade.symbol);
      if (stockIndex !== -1) {
        this.stocks[stockIndex] = {
          ...this.stocks[stockIndex],
          price: price,
          change: change,
          changePercent: changePercent,
          isPositive: change >= 0,
          sparklineData: [...this.stocks[stockIndex].sparklineData.slice(1), price / 1000],
        };
      }
    },

    $reset() {
      // No need to close websocket connection here
      this.stocks = [];
      this.page = 0;
      this.loading = false;
      this.hasMore = true;
      this.tickDataCache.clear();
    },
  },
});
