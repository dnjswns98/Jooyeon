// ws.js
import mitt from 'mitt'
export const bus = mitt()

const WS_READY = 1
const CONNECT_TIMEOUT_MS = 4000  // ⏱️ 연결 타임아웃

export class WsClient {
  constructor() {
    this.url = process.env.VITE_WS_URL;
    this.ws = null
    this.connected = false
    this.connecting = false
    this.backoff = 500
    this.reconnectTimer = null
    this.shouldReconnect = true
    this.pingTimer = null

    // ✅ 구독 상태
    this.subs = new Map()

    // ✅ RAW 채널 구독 상태
    this.rawChannels = new Set()

    // ✅ 연결 중(pending) 소켓들을 모두 추적 → 타임아웃/재시도 전에 전부 닫아버림
    this.inflight = new Set()
    this.connectPromise = null

    this.buf = ''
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
        // RAW 바이너리 수신 지원
        localWs.binaryType = 'arraybuffer'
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
        this.resubscribeRaw()
        resolve(true)
      }

      localWs.onmessage = (ev) => {
        try {
          // === 바이너리 프레임: RAW ===
          if (typeof ev.data !== 'string') {
            let buf
            if (ev.data instanceof ArrayBuffer) buf = new Uint8Array(ev.data)
            else if (ev.data && typeof ev.data.arrayBuffer === 'function') {
              ev.data.arrayBuffer().then(ab => bus.emit('raw', new Uint8Array(ab))).catch(()=>{})
              return
            }
            if (buf) bus.emit('raw', buf)
            return
          }

          const fixed = String(ev.data).replace(/}\s*{/g, '}\n{')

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
          // 1) 배열/단건 JSON 우선 시도
          try {
            const maybeJson = JSON.parse(fixed)
            if (Array.isArray(maybeJson)) {
              maybeJson.forEach(feed)
              return
            }
            if (maybeJson && typeof maybeJson === 'object') {
              feed(maybeJson)
              return
            }
          } catch {
            // 아래 단계로
          }

          // 2) NDJSON(개행 구분) 시도
          this.buf += String(ev.data)
          for (;;) {
            const i = this.buf.indexOf('\n')
            if (i < 0) break
            const line = this.buf.slice(0, i).trim()
            this.buf = this.buf.slice(i + 1)
            if (!line) continue
            try { feed(JSON.parse(line)) } catch {}
          }

          // 3) 공백만으로 이어붙인 JSON(}{ ...) 스캔
          const chunks = this.scanConcatenatedJson(this.buf)
          if (chunks.length > 0) {
            for (const c of chunks) {
              try { feed(JSON.parse(c)) } catch {}
            }
            // 소비한 부분 제거: 마지막 완결 JSON의 끝 이후 버퍼만 남김
            const last = chunks[chunks.length - 1]
            const endIdx = this.buf.lastIndexOf(last) + last.length
            this.buf = this.buf.slice(endIdx)
          }
          // 버퍼 과대 성장 방지
          if (this.buf.length > 1_000_000) this.buf = this.buf.slice(-1_000_000)
          } catch (e) {
            // 프레임 하나 실패해도 다음 프레임은 살려둠
            // console.warn('ws onmessage error', e)
        }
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

  scanConcatenatedJson(text) {
    const out = [];
    if (!text) return out;
    const s = String(text);

    let depth = 0;
    let inStr = false;
    let esc = false;
    let start = -1;

    for (let i = 0; i < s.length; i++) {
      const ch = s[i];

      if (inStr) {
        if (esc) { esc = false; continue; }
        if (ch === '\\') { esc = true; continue; }
        if (ch === '"') inStr = false;
        continue;
      }

      if (ch === '"') { inStr = true; if (depth === 0 && start < 0) { /* 문자열이 먼저 와도 시작 아님 */ } }

      if (ch === '{') {
        if (depth === 0) start = i;
        depth++;
      } else if (ch === '}') {
        depth--;
        if (depth === 0 && start >= 0) {
          const slice = s.slice(start, i + 1);
          out.push(slice);
          start = -1;
        }
      }
    }
    return out;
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
    // 서버가 streams → timeframes/ticks/orderbook으로 매핑
    this.send({ 
      op: 'subscribe',
      symbol,
      streams: { candles: timeframes, ticks, orderbook }
    })
  }
  sendUnsubscribe(symbol) { this.send({ op:'unsubscribe', symbol }) }

  subscribe(symbol, timeframes, wantTicks = true, wantOrderBook = true) {
    this.subs.set(symbol, { timeframes, ticks: wantTicks, orderbook: wantOrderBook })
    this.sendSubscribe(symbol, timeframes, wantTicks, wantOrderBook)
  }
  subscribeAll(timeframes, wantTicks = true, wantOrderBook = false) {
    this.subs.set('*', { timeframes, ticks: wantTicks, orderbook: wantOrderBook })
    this.sendSubscribe('*', timeframes, wantTicks, wantOrderBook)
  }
  unsubscribe(symbol) {
    this.subs.delete(symbol)
    this.sendUnsubscribe(symbol)
  }
  unsubscribeAllExcept(keep = []) {
  const keepSet = new Set(keep)
  for (const sym of this.subs.keys()) {
    if (!keepSet.has(sym)) {
      this.subs.delete(sym)
      this.sendUnsubscribe(sym)
    }
  }
}
  resubscribeAll() {
    for (const [sym, opt] of this.subs.entries()) {
      this.sendSubscribe(sym, opt.timeframes, opt.ticks, opt.orderbook)
    }
  }

  // === RAW 채널 구독 ===
  subscribeRaw(channels = ['trades','quotes']) {
    channels.forEach(c => this.rawChannels.add(c))
    this.send({ op: 'subscribe_raw', channels: Array.from(this.rawChannels) })
  }
  unsubscribeRaw(channels = []) {
    channels.forEach(c => this.rawChannels.delete(c))
    this.send({ op: 'unsubscribe_raw', channels })
  }
  resubscribeRaw() {
    if (this.rawChannels.size > 0) {
      this.send({ op: 'subscribe_raw', channels: Array.from(this.rawChannels) })
    }
  }

  ping(){ this.send({ op:'ping' }) }
}
