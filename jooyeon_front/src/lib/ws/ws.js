// ws.js
import mitt from 'mitt'
export const bus = mitt()

const WS_READY = 1
const CONNECT_TIMEOUT_MS = 4000  // ⏱️ 연결 타임아웃

export class WsClient {
  constructor(url) {
    this.url = url
    this.ws = null
    this.connected = false
    this.connecting = false
    this.backoff = 500
    this.reconnectTimer = null
    this.shouldReconnect = true
    this.pingTimer = null

    // ✅ 구독 상태
    this.subs = new Map()

    // ✅ 연결 중(pending) 소켓들을 모두 추적 → 타임아웃/재시도 전에 전부 닫아버림
    this.inflight = new Set()
    this.connectPromise = null
  }

  async connect() {
    if (this.connected || this.connecting) return this.connectPromise
    this.connecting = true

    // 이전 in-flight 전부 강제 종료(혹시 남아있던 CONNECTING들을 모조리 정리)
    for (const s of this.inflight) {
      try { s.onopen = s.onclose = s.onerror = null; s.close(1000, 'abort-old') } catch {}
    }
    this.inflight.clear()

    // 기존 ws도 정리
    try { this.ws?.close(1000, 'reconnect') } catch {}
    this.ws = null

    // 실제 연결 시도(타임아웃 포함)
    this.connectPromise = new Promise((resolve) => {
      let timeoutId = null
      let localWs = null

      try {
        localWs = new WebSocket(this.url)
      } catch (e) {
        this.connecting = false
        bus.emit('error', e?.message || 'ws create failed')
        this.scheduleReconnect()
        resolve(false)
        return
      }

      // in-flight로 등록
      this.inflight.add(localWs)

      // ⏱️ 타임아웃: OPEN 전에 시간 초과되면 강제 종료
      timeoutId = setTimeout(() => {
        if (localWs && localWs.readyState === 0) {
          try { localWs.onopen = localWs.onclose = localWs.onerror = null; localWs.close(1006, 'connect-timeout') } catch {}
        }
      }, CONNECT_TIMEOUT_MS)

      localWs.onopen = () => {
        clearTimeout(timeoutId)
        this.inflight.delete(localWs)

        this.ws = localWs
        this.connected = true
        this.connecting = false
        this.backoff = 500

        bus.emit('open')
        this.startPing()
        this.resubscribeAll()
        resolve(true)
      }

      localWs.onmessage = (ev) => {
        const looksLikeOrderbook = (o) => {
          if (!o || typeof o !== 'object') return false
          const hasAsks = 'asks' in o || 'A' in o || 'ask' in o || 'a' in o
          const hasBids = 'bids' in o || 'B' in o || 'bid' in o || 'b' in o
          return hasAsks && hasBids
        }
        const looksLikeTick = (o) => ('p' in o || 'price' in o || 'last' in o || 'close' in o || 'c' in o)
        const looksLikeCandle = (o) => ('open' in o && 'high' in o && 'low' in o && 'close' in o)

        const feed = (val) => {
          if (!val || typeof val !== 'object') return
          const t = String(val.type || '').toLowerCase()

          if (t === 'candle')   return bus.emit('candle', val)
          if (t === 'tick' || t === 'trade' || t === 'last') return bus.emit('tick', val)
          if (t === 'orderbook' || t === 'ob' || t === 'book') return bus.emit('orderbook', val)

          // 🔁 fallback: type이 없어도 형태로 판별
          if (looksLikeOrderbook(val)) return bus.emit('orderbook', val)
          if (looksLikeCandle(val))    return bus.emit('candle', val)
          if (looksLikeTick(val))      return bus.emit('tick', val)
        }
        try {
          const data = JSON.parse(ev.data)
          if (Array.isArray(data)) data.forEach(feed); else feed(data)
        } catch { /* ignore non-JSON */ }
      }

      const handleDown = () => {
        clearTimeout(timeoutId)
        this.inflight.delete(localWs)
        // localWs가 현재 ws라면 해제
        if (this.ws === localWs) {
          this.connected = false
          this.ws = null
          this.stopPing()
          bus.emit('close')
        }
        this.connecting = false
        this.scheduleReconnect()
        resolve(false)
      }

      localWs.onerror = () => {
        bus.emit('error', 'ws error')
        try { localWs.close() } catch {}
      }
      localWs.onclose = handleDown
    })

    return this.connectPromise
  }

  scheduleReconnect() {
    if (!this.shouldReconnect) return
    if (this.reconnectTimer) return
    const jitter = Math.floor(Math.random() * 300)
    const delay = this.backoff + jitter
    this.reconnectTimer = setTimeout(() => {
      this.reconnectTimer = null
      this.backoff = Math.min(this.backoff * 2, 5000)
      this.connect()
    }, delay)
  }

  destroy() {
    this.shouldReconnect = false
    this.stopPing()
    if (this.reconnectTimer) clearTimeout(this.reconnectTimer)
    this.reconnectTimer = null

    // in-flight 모두 끊기
    for (const s of this.inflight) {
      try { s.onopen = s.onclose = s.onerror = null; s.close(1000, 'destroy') } catch {}
    }
    this.inflight.clear()

    try { this.ws?.close(1000, 'client-destroy') } catch {}
    this.ws = null
    this.connected = false
    this.connecting = false
  }

  startPing() {
    this.stopPing()
    this.pingTimer = setInterval(() => this.ping(), 15000)
  }
  stopPing() {
    if (this.pingTimer) clearInterval(this.pingTimer)
    this.pingTimer = null
  }

  send(obj) {
    if (this.connected && this.ws && this.ws.readyState === WS_READY) {
      try { this.ws.send(JSON.stringify(obj)) } catch {}
    }
  }

  // 구독 API
  sendSubscribe(symbol, timeframes, ticks, orderbook) {
    this.send({ op:'subscribe', symbol, streams:{ candles: timeframes, ticks, orderbook } })
    this.send({ op:'subscribe', symbol, timeframes, ticks, orderbook })
  }
  sendUnsubscribe(symbol) { this.send({ op:'unsubscribe', symbol }) }

  subscribe(symbol, timeframes = ['1s','1m'], wantTicks = true, wantOrderBook = true) {
    this.subs.set(symbol, { timeframes, ticks: wantTicks, orderbook: wantOrderBook })
    this.sendSubscribe(symbol, timeframes, wantTicks, wantOrderBook)
  }
  subscribeAll(timeframes = ['1s','1m'], wantTicks = true, wantOrderBook = true) {
    this.subs.set('*', { timeframes, ticks: wantTicks, orderbook: wantOrderBook })
    this.send({ op:'subscribe', symbol:'*', streams:{ candles: timeframes, ticks: wantTicks, orderbook: wantOrderBook } })
    this.send({ op:'subscribe', symbol:'*', timeframes, ticks: wantTicks, orderbook: wantOrderBook })
  }
  unsubscribe(symbol) {
    this.subs.delete(symbol)
    this.sendUnsubscribe(symbol)
  }
  resubscribeAll() {
    for (const [sym, opt] of this.subs.entries()) {
      this.sendSubscribe(sym, opt.timeframes, opt.ticks, opt.orderbook)
    }
  }

  ping(){ this.send({ op:'ping' }) }
}
