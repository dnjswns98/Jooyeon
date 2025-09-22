import { defineStore } from 'pinia';
import { getStockList, searchStocks } from '@/api/stock/stockInfoApi';
import { tryDecodeEnvelope } from '@/lib/ws/proto.js';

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
      // const wsUrl = 'wss://j13d205a.p.ssafy.io/ws';
      const wsUrl = 'ws://localhost:9001';
      if (this.socket && this.socket.readyState < 2) return;

      this.socket = new WebSocket(wsUrl);
      this.socket.binaryType = 'arraybuffer'; // 바이너리 메시지 수신 설정

      this.socket.onopen = () => {
        console.log('WebSocket connected for stock list.');
        // RAW 채널 구독 (trades 채널만 구독)
        this.socket.send(JSON.stringify({
          op: 'subscribe_raw',
          channels: ['trades']
        }));
      };

      this.socket.onmessage = (event) => {
        try {
          // 메시지 수신
          
          if (event.data instanceof ArrayBuffer) {
            // Raw Protobuf 메시지 처리
            const buf = new Uint8Array(event.data);
            const envelope = tryDecodeEnvelope(buf);
            
            if (!envelope) return;
            
            if (envelope.trade) {
              const trade = envelope.trade;
              if (!trade || !trade.symbol) return;

              // symbol로 해당 종목 찾기
              const stockIndex = this.stocks.findIndex(s => s.stockCode === trade.symbol);
              if (stockIndex === -1) return;

              const price = Number(trade.price);
              if (!Number.isFinite(price)) return;

              // Trade 메시지의 change와 changePercent 직접 사용
              const change = Number(trade.change || 0);
              const changePercent = trade.changePercent || '0.00';

              // ✅ Pinia 반영 - 배열 요소를 새 객체로 교체하여 반응성 보장
              this.stocks[stockIndex] = {
                ...this.stocks[stockIndex],
                price: price,
                change: change,
                changePercent: changePercent,
                isPositive: change >= 0,
                sparklineData: [...this.stocks[stockIndex].sparklineData.slice(1), price / 1000], // 천원 단위로 정규화
              };
              
              // 성공적으로 업데이트됨
            }
          } else if (typeof event.data === 'string') {
            // 기존 JSON 메시지 처리 (호환성 유지)
            const envelope = JSON.parse(event.data);
            
            // Envelope의 Trade만 처리
            if (!envelope || envelope.type !== 'Trade') {
              return;
            }

            const trade = envelope.payload;
            if (!trade || !trade.stockCode) {
              return;
            }

            // stockCode로 해당 종목 찾기
            const stockIndex = this.stocks.findIndex(s => s.stockCode === trade.stockCode);
            if (stockIndex === -1) return;

            const price = Number(trade.price);
            if (!Number.isFinite(price)) return;

            // 이전 가격과 비교하여 변화량 계산
            const prevPrice = this.stocks[stockIndex].price || price;
            const change = price - prevPrice;
            const changePercent = prevPrice !== 0 ? ((change / prevPrice) * 100).toFixed(2) : '0.00';

            // ✅ Pinia 반영 - 배열 요소를 새 객체로 교체하여 반응성 보장
            this.stocks[stockIndex] = {
              ...this.stocks[stockIndex],
              price: price,
              change: change,
              changePercent: changePercent,
              isPositive: change >= 0,
              sparklineData: [...this.stocks[stockIndex].sparklineData.slice(1), price / 1000], // 천원 단위로 정규화
            };
            
            console.log(`[JSON UPDATE] ${trade.stockCode}: ₩${price.toLocaleString()} (${changePercent}%)`)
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
