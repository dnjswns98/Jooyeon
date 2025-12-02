<template>
  <div class="main-container">
    <div class="main-content">
      <div class="stock-container">
        <div class="info-section">
          <StockInfo :stock-data="stockData" />

          <div v-if="loading" class="hint">불러오는 중…</div>
          <div v-else-if="error" class="hint error">에러: {{ error }}</div>

          <div class="tab-content-wrapper">
            <InfoTabs v-model="selected" />
            <div class="tab-content" :class="{ 'overflow': selected === 'news' }">
              <div v-if="selected == 'chart'" class="chart-tab-content">
                <StockChart
                  ref="chartRef"
                  :key="`c:${symbol}:${timeframe}`"
                  :symbol="symbol"
                  v-model:timeframe="timeframe"
                  @candle-stats-updated="handleCandleStats"
                />
                <DailyPriceTable
                  :symbol="stockData.stockCode"
                  :realtime-trades="realtimeTrades"
                />
              </div>

              <div v-else-if="selected === 'news'" class="news-tab-content">
                <StockNews :stockCode="stockData.stockCode" />
              </div>

              <div v-else-if="selected === 'info'" class="info-tab-content">
                <StockInfoDetails :stockId="stockData.stockCode" :stockData="stockData" />
              </div>
            </div>
          </div>
        </div>
      </div>
      <div class="order">
        <OrderBook
          :symbol="symbol"
          :data="orderbookData"
          :current-trade-price="stockData.price"
          @initial-orderbook="applyInitialOrderBook"
        />

      </div>

      <div class="order-components-section">
         <OrderPanel :stockCode="stockData.stockCode" />
        <MyStockCard v-if="authStore.isLoggedIn" :stockCode="stockData.stockCode" />
                <TradeHistoryTabs v-if="authStore.isLoggedIn" :stockCode="stockData.stockCode" />
      </div>
    </div>
  </div>

</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, watch, computed } from "vue";
import { useRoute, useRouter } from "vue-router";
import { client } from "@/lib/ws/wsClientManager.js";
import { bus } from "@/lib/ws/ws.js";
import { tryDecodeEnvelope, tryDecodeCandle } from "@/lib/ws/proto.js";
import { useStockStore } from "@/stores/stock/stockInfo";
import { getStock } from "@/api/stock/stockInfoApi.js";

import StockInfo from "@/components/stock/StockInfo.vue";
import InfoTabs from "@/components/stock/InfoTabs.vue";
import StockChart from "@/components/stock/StockChart.vue";
import DailyPriceTable from "@/components/stock/DailyPriceTable.vue";
import OrderPanel from "@/components/stock/OrderPanel.vue";
import OrderBook from "@/components/stock/OrderBook.vue";
import SideBar from "@/components/stock/SideBar.vue";
import FooterBar from "@/components/stock/FooterBar.vue";
import StockNews from "@/components/stock/StockNews.vue";
import StockInfoDetails from "@/components/stock/StockInfoDetails.vue";
import MyStockCard from "@/components/stock/MyStockCard.vue";
import TradeHistoryTabs from "@/components/stock/TradeHistoryTabs.vue";
import { useAuthStore } from "@/stores/auth.js";

const chartRef = ref(null);
const selected = ref("chart");
const authStore = useAuthStore();

// ✅ 아이콘 URL 생성기
function makeIconUrl(code, size = 50) {
  if (!code) return "";
  const inner = `https://static.toss.im/png-icons/securities/icn-sec-fill-${code}.png`;
  return `https://thumb.tossinvest.com/image/resized/${size}x0/${encodeURIComponent(
    inner
  )}`;
}

// ✅ 이미지 프리로드
function preload(src) {
  return new Promise((resolve) => {
    if (!src) return resolve();
    const img = new Image();
    img.onload = () => resolve();
    img.onerror = () => resolve(); // 실패해도 게이트는 열어줌(폴백 표시)
    img.src = src;
  });
}

// 1) 더미 기본값
const stockData = ref({
  iconUrl: makeIconUrl("005930"),
  iconInitial: "S",
  name: "삼성전자",
  stockCode: "005930",
  price: 85000,
  changeAmount: -500,
  changePercent: "-0.59",
  prdyVrssSign: "-", // 전일 대비 부호
  marketCap: "507조 5,821억",
  dailyLow: 84500,
  dailyHigh: 85500,
  yearlyLow: 69900,
  yearlyHigh: 96800,
});

// 2) 스토어/라우트
const route = useRoute();
const router = useRouter();
const store = useStockStore();
const loading = computed(() => store.loading);
const error = computed(() => store.error);

const ready = ref(false);

const timeframe = ref("1m");
const activeRawSymbol = ref(null);

const symbolFromUrl = String(route.params.symbol ?? "").trim() || "005930";
const symbolDraft = ref(symbolFromUrl);
const symbol = ref(symbolFromUrl);

const status = ref("disconnected");

// === Orderbook state ===
const orderbookData = ref(null);
let obFrame = null;
// 체결강도 지속 유지를 위한 마지막 값 저장
const lastTradingIntensity = ref(0);

// === Realtime trades state ===
const realtimeTrades = ref([]);
const MAX_TRADES = 100; // 최대 100개 체결 내역 유지
function normalizeOrderbook(msg) {
  const sym = msg.symbol || msg.code || msg.s;
  const asksRaw = msg.asks || msg.A || msg.ask || msg.a || [];
  const bidsRaw = msg.bids || msg.B || msg.bid || msg.b || [];
  const askSzs = msg.askSzs || msg.askSizes || msg.AS || [];
  const bidSzs = msg.bidSzs || msg.bidSizes || msg.BS || [];
  const cp = msg.currentPrice || msg.cp || msg.p || msg.price || {};

  const isNumberArray = (arr) =>
    Array.isArray(arr) && (arr.length === 0 || typeof arr[0] === "number");

  function toLvFromPair(price, vol) {
    const p = Number(price ?? 0);
    const v = Number(vol ?? 0);
    return { price: p, volume: v, changePercent: 0 };
  }
  function toLv(x) {
    const price = Number(x.price ?? x.p ?? x[0] ?? 0);
    const volume = Number(x.volume ?? x.v ?? x[1] ?? 0);
    const changePercent = Number(x.changePercent ?? x.chgPct ?? x.cpr ?? 0);
    return { price, volume, changePercent };
  }

  let asks, bids;
  if (isNumberArray(asksRaw) && Array.isArray(askSzs) && askSzs.length) {
    const n = Math.min(asksRaw.length, askSzs.length);
    asks = Array.from({ length: n }, (_, i) =>
      toLvFromPair(asksRaw[i], askSzs[i])
    );
  } else {
    asks = (asksRaw || []).map(toLv);
  }
  if (isNumberArray(bidsRaw) && Array.isArray(bidSzs) && bidSzs.length) {
    const n = Math.min(bidsRaw.length, bidSzs.length);
    bids = Array.from({ length: n }, (_, i) =>
      toLvFromPair(bidsRaw[i], bidSzs[i])
    );
  } else {
    bids = (bidsRaw || []).map(toLv);
  }

  const topN = 10;
  const bestAsk = asks.length ? asks[0].price : null;
  const bestBid = bids.length ? bids[0].price : null;
  const mid =
    Number.isFinite(bestAsk) && Number.isFinite(bestBid)
      ? Math.round((bestAsk + bestBid) / 2)
      : bestBid ?? bestAsk ?? 0;

  return {
    symbol: sym,
    currentPrice: {
      price: Number(
        cp.price ?? cp.p ?? msg.last ?? msg.close ?? msg.c ?? mid ?? 0
      ),
      changePercent: Number(
        cp.changePercent ?? cp.chgPct ?? msg.changePercent ?? 0
      ),
    },
    asks: asks.slice(0, topN),
    bids: bids.slice(0, topN),
    totalAskVolume: asks.reduce((s, v) => s + Number(v.volume ?? 0), 0),
    totalBidVolume: bids.reduce((s, v) => s + Number(v.volume ?? 0), 0),
    tradingIntensity: Number(
      msg.tradingIntensity ?? msg.ti ?? lastTradingIntensity.value ?? 0
    ),
    recentTrades: (msg.recentTrades || msg.trades || [])
      .slice(-10)
      .map((t) => ({
        price: Number(t.price ?? t.p ?? 0),
        volume: Number(t.volume ?? t.v ?? 0),
        type: String(t.side ?? t.type ?? "")
          .toLowerCase()
          .includes("sell")
          ? "ask"
          : "bid",
      })),
    dailyStats: {
      start: Number(msg.dailyStart ?? msg.open ?? msg.o ?? 0),
      high: Number(msg.high ?? msg.h ?? 0),
      low: Number(msg.low ?? msg.l ?? 0),
      volume: Number(msg.volume ?? msg.v ?? 0),
      changeFromPrev: Number(msg.changeFromPrev ?? msg.changePercent ?? 0),
    },
  };
}

function handleOrderbook(m) {
  if (!m) return;
  // rAF로 1프레임에 1회 렌더
  if (obFrame) return;
  obFrame = requestAnimationFrame(() => {
    obFrame = null;
    orderbookData.value = normalizeOrderbook(m);
  });
}

// Redis 초기 로드 시 받은 원시 맵을 화면용 구조로 변환해 반영
function applyInitialOrderBook(ev) {
  try {
    const raw = ev?.raw; if (!raw) return;
    const sym = ev.symbol || raw.symbol;
    // RedisBus 저장 형식에 맞춰 파싱
    const parseArr = (s) => {
      if (!s) return [];
      try { return JSON.parse(s); } catch { return []; }
    };
    const asks = parseArr(raw.asks).map((p,i)=>({ price:Number(p||0), volume:Number(parseArr(raw.askSzs)[i]||0), changePercent:0 }));
    const bids = parseArr(raw.bids).map((p,i)=>({ price:Number(p||0), volume:Number(parseArr(raw.bidSzs)[i]||0), changePercent:0 }));
    const bestAsk = asks.length?asks[0].price:null;
    const bestBid = bids.length?bids[0].price:null;
    const mid = (Number.isFinite(bestAsk)&&Number.isFinite(bestBid))?Math.round((bestAsk+bestBid)/2):(bestBid??bestAsk??0);
    orderbookData.value = {
      symbol: sym,
      currentPrice: { price: mid, changePercent: 0 },
      asks: asks.slice(0,10),
      bids: bids.slice(0,10),
      totalAskVolume: asks.reduce((s,v)=>s+Number(v.volume||0),0),
      totalBidVolume: bids.reduce((s,v)=>s+Number(v.volume||0),0),
      tradingIntensity: 0,
      recentTrades: [],
      dailyStats: { start:0, high:0, low:0, volume:0, changeFromPrev:0 }
    };
  } catch {}
}

// 3-1) 시가총액 포맷터 (API: 억 단위 숫자 → UI: '조/억' 문자열)
function formatMarketCap(ek) {
  const v = Number(ek);
  if (!Number.isFinite(v) || v <= 0) return stockData.value.marketCap; // 기존 값 유지

  const trillion = Math.floor(v / 10000); // 조
  const hundredMillions = v % 10000;      // 억

  if (trillion > 0) {
    // 예) 98757 → 9조 8,757억
    return `${trillion}조 ${hundredMillions.toLocaleString('ko-KR')}억`;
  }
  // 예) 987 → 987억
  return `${hundredMillions.toLocaleString('ko-KR')}억`;
}

// 3) API 결과를 필요한 필드만 반영(없으면 유지)
function applyApiToUi(dto) {
  if (!dto) return;
  stockData.value.name = dto.name ?? stockData.value.name;
  stockData.value.stockCode = dto.stockCode ?? stockData.value.stockCode;
  stockData.value.iconInitial = (
    dto.name?.[0] ||
    dto.stockCode?.[0] ||
    stockData.value.iconInitial
  )
    .toString()
    .toUpperCase();

  stockData.value.iconUrl = makeIconUrl(stockData.value.stockCode);

  stockData.value.exchangeCode = dto.exchangeCode;
  stockData.value.stockStatus = dto.stockStatus;
  stockData.value.listDate = dto.listDate;
  // 시가총액: API에서 억 단위 숫자(`marketCap`)를 내려주므로, 조/억 단위 문자열로 변환
  if (dto.marketCap != null) {
    stockData.value.marketCap = formatMarketCap(dto.marketCap);
  }
}

// 종목 정보 로더
async function loadStock(symbolCode) {
  try {
    await store.fetchStock(symbolCode);
    if (store.stock) {
      applyApiToUi(store.stock);
      // 아이콘 사전 로드(UX 미세개선)
      await preload(stockData.value.iconUrl);
    }
  } catch (e) {
    console.error("getStock failed", e);
  }
}

// 주소창엔 심볼만
function pushUrl() {
  router.replace({ name: "order", params: { symbol: symbol.value } });
}

function applySymbol() {
  symbol.value = (symbolDraft.value || "").trim();
  pushUrl();
  resubscribe(); // 심볼 바뀌면 즉시 재구독
  loadStock(symbol.value);
}

function canonTf(tf) {
  const m = String(tf ?? "")
    .trim()
    .match(/^(\d+)([a-zA-Z])$/);
  if (!m) return String(tf ?? "").trim();
  const n = m[1],
    u = m[2];
  if (u === "d" || u === "D") return n + "D";
  if (u === "y" || u === "Y") return n + "Y";
  if (u === "M") return n + "M";
  if (u === "m") return n + "m";
  if (u === "s" || u === "S") return n + "s";
  if (u === "h" || u === "H") return n + "h";
  return n + u;
}

// === 버스 수신 -> 차트로 전달 (심볼/TF 필터) ===
function handleCandle(m) {
  if (!m) return;
  if (m.symbol !== symbol.value) return;
  chartRef.value?.pushCandle?.(m);
}

function handleTick(m) {
  if (!m) return;
  if (m.symbol !== symbol.value) return;

  chartRef.value?.pushTick?.(m);

  // 현재가 갱신
  const p = m?.price ?? m?.p ?? m?.last ?? m?.close ?? m?.c;
  if (p != null && Number.isFinite(Number(p))) {
    stockData.value.price = Number(p);
    store.setPrice(Number(p));
  }

  // 전일대비(숫자) 갱신: 서버가 내려주면 반영
  if (m.change != null && Number.isFinite(Number(m.change))) {
    stockData.value.changeAmount = Number(m.change);
  }

  // 전일대비율(문자열) 갱신: 부호 포함 문자열로 고정
  if (m.changePercent != null) {
    stockData.value.changePercent = m.changePercent;
  }

  // 전일대비 부호 갱신
  if (m.prdyVrssSign != null) {
    stockData.value.prdyVrssSign = m.prdyVrssSign;
  }

  // 체결 강도(cttr) → 호가 패널 표시값으로 반영
  if (m.cttr != null) {
    const ti = Number(m.cttr)
    if (Number.isFinite(ti) && orderbookData.value) {
      orderbookData.value.tradingIntensity = ti
    }
    if (Number.isFinite(ti)) lastTradingIntensity.value = ti
  }

  // 실시간 체결 내역 추가 (실제 거래만)
  if (m.side && m.side !== "mid" && m.volume && Number(m.volume) > 0) {
    addRealtimeTrade(m);
  }
}

// 캔들 통계 업데이트 핸들러
function handleCandleStats(stats) {
  if (!stats) return;
  
  // 일간 고/저 업데이트
  if (stats.dailyLow != null) {
    stockData.value.dailyLow = stats.dailyLow;
  }
  if (stats.dailyHigh != null) {
    stockData.value.dailyHigh = stats.dailyHigh;
  }
  
  // 연간 고/저 업데이트
  if (stats.yearlyLow != null) {
    stockData.value.yearlyLow = stats.yearlyLow;
  }
  if (stats.yearlyHigh != null) {
    stockData.value.yearlyHigh = stats.yearlyHigh;
  }
}

// 실시간 체결 내역 추가 함수
let tradeUpdateTimer = null;
const pendingTrades = [];

function addRealtimeTrade(tradeData) {
  pendingTrades.push(tradeData);

  // 디바운스: 100ms마다 배치로 처리
  if (tradeUpdateTimer) return;

  tradeUpdateTimer = setTimeout(() => {
    const now = new Date();
    const timeStr = now.toLocaleTimeString("ko-KR", {
      hour12: false,
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
    });

    // 배치로 추가
    const newTrades = pendingTrades.splice(0).map((trade, index) => ({
      id: Date.now() + index, // 고유 ID
      price: Number(trade.price),
      volume: Number(trade.volume),
      changePercent: trade.changePercent || stockData.value.changePercent,
      totalVolume: trade.acmlVol, // 누적 거래량은 별도 계산 필요
      time: timeStr,
      side:
        trade.side === "B" ? "buy" : trade.side === "S" ? "sell" : trade.side, // B=매수, S=매도
      timestamp: now.getTime(),
    }));

    // 최신 체결을 맨 앞에 추가
    realtimeTrades.value.unshift(...newTrades);

    // 최대 개수 초과시 오래된 것 제거
    if (realtimeTrades.value.length > MAX_TRADES) {
      realtimeTrades.value = realtimeTrades.value.slice(0, MAX_TRADES);
    }

    tradeUpdateTimer = null;
  }, 100);
}

function resubscribe() {
  client.unsubscribeAllExcept([symbol.value]);
  client.subscribe(symbol.value, [canonTf(timeframe.value)], true, true);
}

function makeSymbolRawChannels(sym) {
  const s = String(sym || "").trim();
  if (!s) return [];
  return [
    `trades:${s}`,
    `quotes:${s}`,
    `candles:${s}`,
  ];
}

function switchRawChannels(nextSymbol) {
  const normalized = String(nextSymbol || "").trim();
  if (!normalized) return;

  if (activeRawSymbol.value && activeRawSymbol.value !== normalized) {
    client.unsubscribeRaw(makeSymbolRawChannels(activeRawSymbol.value));
  }

  if (activeRawSymbol.value !== normalized) {
    client.subscribeRaw(makeSymbolRawChannels(normalized));
    activeRawSymbol.value = normalized;
  }
}

function teardownRawChannels() {
  if (!activeRawSymbol.value) return;
  client.unsubscribeRaw(makeSymbolRawChannels(activeRawSymbol.value));
  activeRawSymbol.value = null;
}

// RAW Protobuf 디코딩 (심볼 필터링 적용)
function onRaw(buf) {
  // 1) Envelope 시도 (trades/quotes 채널용)
  const env = tryDecodeEnvelope(buf, { silent: true });
  if (env) {
    const t = String(env.type || "").toUpperCase();

    // type이 없어도 trade 필드가 있으면 TRADE 메시지로 처리
    if ((t === "TRADE" || env.trade) && env.trade) {
      // 현재 종목만 처리
      if (env.trade.symbol !== symbol.value) return;
      handleTick({
        symbol: env.trade.symbol,
        ts: env.trade.ts,
        price: env.trade.price,
        volume: env.trade.volume,
        side: env.trade.side,
        prdyVrssSign: env.trade.prdyVrssSign,
        change: env.trade.change,
        changePercent: env.trade.changePercent,
        acmlVol: env.trade.acmlVol,
        acmlTrPbmn: env.trade.acmlTrPbmn,
        cttr: env.trade.cttr,
      });
      return;
    }
    if (t === "QUOTE" && env.quote) {
      // 현재 종목만 처리
      if (env.quote.symbol !== symbol.value) return;

      handleOrderbook({
        type: "orderbook",
        symbol: env.quote.symbol,
        ts: env.quote.ts,
        asks: [env.quote.ask],
        askSzs: [env.quote.askSz],
        bids: [env.quote.bid],
        bidSzs: [env.quote.bidSz],
        isSnapshot: true,
      });
      return;
    }
    if (t === "ORDERBOOK" && env.order_book_l5) {
      // 현재 종목만 처리
      if (env.order_book_l5.symbol !== symbol.value) return;

      // ORDERBOOK에서 중간가 계산해서 StockInfo 가격 업데이트
      const asks = env.order_book_l5.asks || [];
      const bids = env.order_book_l5.bids || [];
      if (asks.length > 0 && bids.length > 0) {
        const bestAsk = Number(asks[0]);
        const bestBid = Number(bids[0]);
        const midPrice = (bestAsk + bestBid) / 2;
        if (midPrice > 0) {
          handleTick({
            symbol: env.order_book_l5.symbol,
            ts: env.order_book_l5.ts,
            price: midPrice,
            volume: 0,
            side: "mid",
          });
        }
      }

      handleOrderbook({
        type: "orderbook",
        symbol: env.order_book_l5.symbol,
        ts: env.order_book_l5.ts,
        asks: env.order_book_l5.asks || [],
        askSzs: env.order_book_l5.askSzs || [],
        bids: env.order_book_l5.bids || [],
        bidSzs: env.order_book_l5.bidSzs || [],
        isSnapshot: !!env.order_book_l5.isSnapshot,
      });
      return;
    }
    // CANDLE 처리 (Envelope 안에 candle 필드가 있는 경우)
    if (env.candle) {
      // 현재 종목만 처리
      if (env.candle.symbol !== symbol.value) return;
      
      handleCandle({
        type: "candle",
        symbol: env.candle.symbol,
        tf: env.candle.timeframe,
        windowStart: env.candle.windowStart,
        windowEnd: env.candle.windowEnd,
        open: env.candle.open,
        high: env.candle.high,
        low: env.candle.low,
        close: env.candle.close,
        volume: env.candle.volume,
        isFinal: env.candle.isFinal,
        wm: env.candle.wm,
      });
      return;
    }
    return;
  }

  // 2) Envelope가 아니라면 Candle 단독 메시지인지 확인
  const singleCandle = tryDecodeCandle(buf, { silent: true });
  if (singleCandle) {
    if (singleCandle.symbol !== symbol.value) return;
    handleCandle({
      type: "candle",
      symbol: singleCandle.symbol,
      tf: singleCandle.timeframe,
      windowStart: singleCandle.windowStart,
      windowEnd: singleCandle.windowEnd,
      open: singleCandle.open,
      high: singleCandle.high,
      low: singleCandle.low,
      close: singleCandle.close,
      volume: singleCandle.volume,
      isFinal: singleCandle.isFinal,
      wm: singleCandle.wm,
    });
    return;
  }

  // 3) 기타 포맷 (Heartbeat 등)은 무시
}

watch(timeframe, v => { resubscribe() })
watch(symbol, pushUrl);
watch(symbol, (next) => switchRawChannels(next));

onMounted(async () => {
  // 웹소켓 연결 확인 및 연결
  if (!client.connected && !client.connecting) {
    await client.connect();
  }
  
  pushUrl();
  resubscribe();
  switchRawChannels(symbol.value);

  loadStock(symbol.value);

  const onOpen = () => {
    status.value = "connected";
    // 연결되면 재구독
    resubscribe();
    switchRawChannels(symbol.value);
  };
  const onClose = () => (status.value = "closed");
  const onError = () => (status.value = "error");
  // 저장해두고 언마운트 때 해제
  stockVueHandlers.open = onOpen;
  stockVueHandlers.close = onClose;
  stockVueHandlers.error = onError;
  bus.on("open", onOpen);
  bus.on("close", onClose);
  bus.on("error", onError);

  // ✅ RAW(Protobuf) 디코딩 → 기존 핸들러로 전달
  bus.on("raw", onRaw);

  // ✅ 실시간 데이터 이벤트 리스너
  bus.on("tick", handleTick);
  bus.on("candle", handleCandle);
  bus.on("orderbook", handleOrderbook);
});

onBeforeUnmount(() => {
  client.unsubscribe(symbol.value);
  teardownRawChannels();

  // 등록한 것만 정확히 해제 (다른 화면 영향 X)
  if (stockVueHandlers.open) bus.off("open", stockVueHandlers.open);
  if (stockVueHandlers.close) bus.off("close", stockVueHandlers.close);
  if (stockVueHandlers.error) bus.off("error", stockVueHandlers.error);
  bus.off("raw", onRaw);
  bus.off("tick", handleTick);
  bus.off("candle", handleCandle);
  bus.off("orderbook", handleOrderbook);
});

// 내부에 저장해둘 핸들러 참조
const stockVueHandlers = { open: null, close: null, error: null };

// 뒤/앞으로가기 시 심볼만 반영
watch(
  () => route.params.symbol,
  (v) => {
    const s = String(v ?? "").trim();
    if (s && s !== symbol.value) {
      symbol.value = s;
      symbolDraft.value = s;
      resubscribe();
      loadStock(symbol.value);
    }
  }
);
</script>

<style scoped>
.overflow{
  overflow-y: auto !important;
}
/* v-cloak: Vue 마운트 전 깜빡임 방지 */
[v-cloak] {
  display: none;
}

/* 풀스크린 부팅 로더 */
.boot-loader {
  position: fixed;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  background: #ffffff;
  z-index: 9999;
}
.spinner {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  border: 3px solid #e5e7eb;
  border-top-color: #111827;
  animation: spin 1s linear infinite;
}
.boot-text {
  color: #4b5563;
  font-size: 14px;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.main-container {
  display: flex;
  flex-direction: row;
  gap: 10px;
}
.main-content {
  display: flex;
  flex-direction: row;
  flex: 1;
  gap: 10px;
}
.stock-container {
  flex: 3;
  display: flex;
  flex-direction: column;
}
.info-section {
  display: flex;
  flex-direction: column;
}

.tab-content-wrapper {
  display: flex;
  max-height: 700px;
  flex-direction: column;
  gap: 0;
}

.tab-content {
  background-color: #ffffff;
  border: 1px solid #E4E5E7;
  border-top: none;
  border-radius: 0 0 12px 12px;
  box-shadow: 0 4px 12px rgba(0,0,0,0.05);
  overflow: hidden;
  min-height: 640px;
}

.chart-tab-content {
  display: flex;
  flex-direction: column;
  gap: 10px;
  height: 100%;
}

.chart-tab-content > :first-child {
  flex: 1;
  min-height: 0;
}

.news-tab-content,
.info-tab-content {
  min-height: 400px;
}

.order {
  display: flex;
  flex-direction: row;
  gap: 10px;
  flex: 2;
}

</style>
