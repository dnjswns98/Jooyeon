<!-- src/components/CandleChart.vue -->
<template>
  <div class="chart-card" ref="wrap" :class="{ fullscreen: isFull }">
    <div class="toolbar">
      <div class="left">
        <div class="tf-group" role="tablist" aria-label="timeframe selector">
          <button
            class="tf-btn"
            :class="{ active: props.timeframe === '1s' }"
            @click="setTf('1s')"
          >1초</button>
          <button
            class="tf-btn"
            :class="{ active: props.timeframe === '1m' }"
            @click="setTf('1m')"
          >1분</button>
          <button
            class="tf-btn"
            :class="{ active: props.timeframe === 'D' }"
            @click="setTf('D')"
          >일</button>
          <button
            class="tf-btn"
            :class="{ active: props.timeframe === 'M' }"
            @click="setTf('M')"
          >월</button>
          <button
            class="tf-btn"
            :class="{ active: props.timeframe === 'Y' }"
            @click="setTf('Y')"
          >년</button>
        </div>
      </div>

      <div class="right">
        <button class="action-btn" @click="toggleFull">
          {{ isFull ? '차트 작게보기' : '차트 크게보기' }}
        </button>
      </div>
    </div>

    <div class="chart-area" ref="el"></div>
    
    <!-- OHLC 툴팁 -->
    <div v-if="tooltip.visible" class="ohlc-tooltip" :style="tooltip.style">
      <div class="tooltip-header">{{ tooltip.date }}</div>
      <div class="tooltip-content">
        <div class="tooltip-row">
          <span class="label">시작</span>
          <span class="value open">{{ formatPrice(tooltip.open) }}원</span>
        </div>
        <div class="tooltip-row">
          <span class="label">고가</span>
          <span class="value high">{{ formatPrice(tooltip.high) }}원</span>
        </div>
        <div class="tooltip-row">
          <span class="label">저가</span>
          <span class="value low">{{ formatPrice(tooltip.low) }}원</span>
        </div>
        <div class="tooltip-row">
          <span class="label">종가</span>
          <span class="value close">{{ formatPrice(tooltip.close) }}원</span>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, watch } from 'vue'
import { createChart, CandlestickSeries, HistogramSeries } from 'lightweight-charts'
import { ndjsonStream } from '@/lib/ndjson/ndjson.js'
import { fetchPageNdjson  } from '@/api/stock/priorCandles.js'

// TF 정규화: 서버/클라 혼용 대비 (1d/1D -> 1D, 1y/Y -> 1Y, 1m -> 1m, 1M -> 1M)
function canonTf(tf) {
  const m = String(tf ?? '').trim().match(/^(\d+)([a-zA-Z])$/)
  if (!m) return String(tf ?? '').trim()
  const n = m[1], u = m[2]
  if (u === 'd' || u === 'D') return 'D'
  if (u === 'y' || u === 'Y') return 'Y'
  if (u === 'M')              return 'M'
  if (u === 'm')              return n + 'm'
  if (u === 's' || u === 'S') return n + 's'
  if (u === 'h' || u === 'H') return n + 'h'
  return n + u
}

// ===== props & emits =====
const props = defineProps({
  symbol:     { type: String, required: true },
  timeframe:  { type: String, default: '1m' }, // '1m' | '1d' | '1M' | '1Y'
})
const emit = defineEmits(['update:timeframe', 'candle-stats-updated'])

function setTf(tf) {
  if (tf !== props.timeframe) emit('update:timeframe', tf)
}

// ===== fullscreen =====
const isFull = ref(false)
function toggleFull() {
  isFull.value = !isFull.value
  // 리사이즈 재계산
  requestAnimationFrame(resize)
}

// ===== 기존 코드 =====
let abortCtrl
const wrap = ref(null)
const el   = ref(null)
let chart, candle, vol

// ===== 툴팁 상태 =====
const tooltip = ref({
  visible: false,
  style: {},
  date: '',
  open: 0,
  high: 0,
  low: 0,
  close: 0
})

let tfMs = 60_000
let synthFromTicks = true          // 실시간 틱 데이터로 캔들 합성 여부
let curTimeSec = null
let curBar = null
let curVol = 0
let prevClose = null
let lastDir = 'buy'

const STORAGE_PREFIX = 'candlestate:'
const stateKey = () => `${STORAGE_PREFIX}${props.symbol}:${canonTf(props.timeframe)}`

// 1초봉인지 확인
function isOneSecondTimeframe() {
  return props.timeframe === '1s'
}

function savePendingNow() {
  // 1초봉이 아니면 저장하지 않음
  if (!isOneSecondTimeframe() || !curBar || curTimeSec == null) return
  
  const payload = {
    time: curTimeSec,       // 초
    bar: curBar,            // {time, open, high, low, close}
    vol: curVol,            // 누적 거래량
    tfMs,
    ts: Date.now(),
  }
  
  try {
    // 기존 캔들 데이터 로드
    const existingData = getStoredCandles()
    
    // 새 캔들 추가
    existingData.push(payload)
    
    // 최대 120개로 제한 (Queue 구조)
    if (existingData.length > 120) {
      existingData.splice(0, existingData.length - 120)
    }
    
    localStorage.setItem(stateKey(), JSON.stringify(existingData))
  } catch {}
}
function savePendingThrottled() {
  // 1초봉이 아니면 저장하지 않음
  if (!isOneSecondTimeframe()) return
  
  if (savePendingThrottled._t) return
  savePendingThrottled._t = setTimeout(() => {
    savePendingThrottled._t = null
    savePendingNow()
  }, 300)
}
function getStoredCandles() {
  // 1초봉이 아니면 빈 배열 반환
  if (!isOneSecondTimeframe()) return []
  
  try {
    const raw = localStorage.getItem(stateKey())
    if (!raw) return []
    const data = JSON.parse(raw)
    return Array.isArray(data) ? data : []
  } catch { return [] }
}

function restorePending() {
  // 1초봉이 아니면 복원하지 않음
  if (!isOneSecondTimeframe()) return null
  
  try {
    const candles = getStoredCandles()
    if (candles.length === 0) return null
    
    // 가장 최근 캔들 반환
    const latest = candles[candles.length - 1]
    if (!latest || typeof latest.time !== 'number') return null
    if (latest.tfMs !== tfMs) return null
    return latest                // { time, bar, vol, tfMs, ts }
  } catch { return null }
}
function clearPending(){ 
  // 1초봉이 아니면 삭제하지 않음
  if (!isOneSecondTimeframe()) return
  try { localStorage.removeItem(stateKey()) } catch {} 
}

const KST = 'Asia/Seoul'
const sec = (ms) => Math.floor(ms / 1000)

// 캘린더 기반 시간대인지 확인
function isCalendarTimeframe(tf) {
  return tf === 'D' || tf === 'W' || tf === 'M' || tf === 'Y'
}

// 현재 기간인지 확인 (KST 기준)
function isCurrentPeriod(tsMs, tf) {
  const now = new Date()
  const nowKst = toKstDate(now.getTime())
  const tickKst = toKstDate(tsMs)
  
  switch (tf) {
    case 'D':
      // 같은 날인지 확인 (KST 기준)
      return nowKst.getFullYear() === tickKst.getFullYear() &&
             nowKst.getMonth() === tickKst.getMonth() &&
             nowKst.getDate() === tickKst.getDate()
    
    case 'W':
      // 같은 주인지 확인 (월요일 기준, KST)
      const nowWeekStart = getWeekStart(nowKst)
      const tickWeekStart = getWeekStart(tickKst)
      return nowWeekStart.getTime() === tickWeekStart.getTime()
    
    case 'M':
      // 같은 월인지 확인 (KST 기준)
      return nowKst.getFullYear() === tickKst.getFullYear() &&
             nowKst.getMonth() === tickKst.getMonth()
    
    case 'Y':
      // 같은 년인지 확인 (KST 기준)
      return nowKst.getFullYear() === tickKst.getFullYear()
    
    default:
      return true
  }
}

// 주의 시작일(월요일) 구하기
function getWeekStart(date) {
  const d = new Date(date)
  const day = d.getDay()
  const diff = d.getDate() - day + (day === 0 ? -6 : 1) // 월요일로 조정
  return new Date(d.setDate(diff))
}

function parseTf(tf) {
  const t = String(tf).trim()
   // s, m, h, d/D, M, Y
  const m = t.match(/^(\d+)([smhDdMY])$/)
  if (!m) return { ms: 60_000, calendar: false }
  const n = +m[1], u = m[2]
  switch (u) {
    case 's': case 'S': return { ms: n * 1000,       calendar: false }
    case 'm':           return { ms: n * 60_000,     calendar: false } // 분(소문자 m)
    case 'h': case 'H': return { ms: n * 3_600_000,  calendar: false }
    case 'd': case 'D': return { ms: n * 86_400_000, calendar: false } // 일(대/소문자 모두)
    case 'M':           return { ms: 30  * 86_400_000, calendar: true } // 월(대문자 M)
    case 'Y': case 'y': return { ms: 365 * 86_400_000, calendar: true } // 년
    default:            return { ms: 60_000, calendar: false }
  }
}

// KST 시간대로 날짜 객체 생성
function toKstDate(tsMs) {
  const utcDate = new Date(tsMs)
  const kstStr = utcDate.toLocaleString('en-US', { timeZone: KST })
  return new Date(kstStr)
}

// 캘린더 기반 버킷 시작 시간 계산 (초 단위)
function calendarBucketStartSec(tsMs, tf) {
  const kstDate = toKstDate(tsMs)
  
  switch (tf) {
    case 'D':
      // 일봉: 해당 일의 00:00:00
      kstDate.setHours(0, 0, 0, 0)
      return Math.floor(kstDate.getTime() / 1000)
    
    case 'M':
      // 월봉: 해당 월의 1일 00:00:00
      kstDate.setDate(1)
      kstDate.setHours(0, 0, 0, 0)
      return Math.floor(kstDate.getTime() / 1000)
    
    case 'Y':
      // 년봉: 해당 년의 1월 1일 00:00:00
      kstDate.setMonth(0, 1)
      kstDate.setHours(0, 0, 0, 0)
      return Math.floor(kstDate.getTime() / 1000)
    
    default:
      // 일반 시간 기반 버킷
      return Math.floor(tsMs / tfMs) * (tfMs / 1000)
  }
}

function bucketStartSec(tsMs) {
  // 캘린더 기반 차트는 별도 함수 사용
  if (isCalendarTimeframe(props.timeframe)) {
    return calendarBucketStartSec(tsMs, props.timeframe)
  }
  // 일반 시간 기반 버킷
  return Math.floor(tsMs / tfMs) * (tfMs / 1000)
}
const pickPrice = (m) => { const v = m.p ?? m.price ?? m.last ?? m.close ?? m.c; return v != null ? Number(v) : null }
const pickTsMs  = (m) => normTsMs(m.t ?? m.ts ?? Date.now())
const pickVol   = (m) => Number(m.v ?? m.volume ?? 0)

const fmtHM  = new Intl.DateTimeFormat('ko-KR', { hour:'2-digit', minute:'2-digit', hour12:false, timeZone: KST })
const fmtHMS = new Intl.DateTimeFormat('ko-KR', { hour:'2-digit', minute:'2-digit', second:'2-digit', hour12:false, timeZone: KST })
const fmtMD  = new Intl.DateTimeFormat('ko-KR', { month:'numeric', day:'numeric', timeZone: KST })
const fmtYMD = new Intl.DateTimeFormat('ko-KR', { year:'numeric', month:'2-digit', day:'2-digit', timeZone: KST })

function normTsMs(x) { let n = Number(x ?? Date.now()); if (Number.isFinite(n) && n < 1_000_000_000_000) n *= 1000; return n }

function candleDir() { if (!curBar) return lastDir; return curBar.close >= curBar.open ? 'buy' : 'sell' }
function updateVolumeForCurrentBucket() {
  if (!curBar) return
  const color = candleDir() === 'buy' ? '#D64545' : '#4575D6'
  vol.update({ time: curTimeSec, value: curVol, color })
  // 1초봉일 때만 저장
  if (isOneSecondTimeframe()) {
    savePendingThrottled()
  }
}
function applyTick(tsMs, price, volInc) {
  if (!synthFromTicks) return
  
  const bSec = bucketStartSec(tsMs)
  
  // 캘린더 기반 차트(D, M, Y)의 경우
  if (isCalendarTimeframe(props.timeframe)) {
    // 현재 기간이 아니면 무시 (과거 캔들은 업데이트하지 않음)
    if (!isCurrentPeriod(tsMs, props.timeframe)) {
      return
    }
    
    // 차트에서 해당 버킷의 기존 캔들 찾기
    const existingData = candle?.data?.() ?? []
    const existingCandle = existingData.find(c => c.time === bSec)
    
    if (existingCandle) {
      // 기존 캔들만 업데이트 (서버에서 온 캔들만)
      const updatedBar = {
        time: bSec,
        open: existingCandle.open,
        high: Math.max(existingCandle.high, price),
        low: Math.min(existingCandle.low, price),
        close: price
      }
      
      // wick 색상이 제대로 업데이트되도록 캔들을 다시 설정
      // lightweight-charts는 update만으로는 wick 색상이 갱신되지 않을 수 있음
      const allData = candle?.data?.() ?? []
      const updatedData = allData.map(c => c.time === bSec ? updatedBar : c)
      candle.setData(updatedData)
      
      // 거래량 업데이트
      const existingVol = vol?.data?.() ?? []
      const existingVolData = existingVol.find(v => v.time === bSec)
      const newVol = (existingVolData?.value ?? 0) + (Number.isFinite(volInc) ? Math.max(0, Number(volInc)) : 0)
      const color = price >= existingCandle.open ? '#D64545' : '#4575D6'
      vol.update({ time: bSec, value: newVol, color })
      
      // 캔들 통계 업데이트 (쓰로틀링)
      emitCandleStatsThrottled()
    }
    // 기존 캔들이 없으면 새로 생성하지 않음 (서버에서 캔들이 올 때까지 대기)
    return
  }
  
  // 일반 시간 기반 차트 (1분, 1초 등): 실시간 캔들 생성/업데이트
  const allData = candle?.data?.() ?? []
  const existingCandle = allData.find(c => c.time === bSec)
  
  if (existingCandle) {
    // 기존 캔들 업데이트
    const updatedBar = {
      time: bSec,
      open: existingCandle.open,
      high: Math.max(existingCandle.high, price),
      low: Math.min(existingCandle.low, price),
      close: price
    }
    
    // wick 색상이 제대로 업데이트되도록 캔들을 다시 설정
    const updatedData = allData.map(c => c.time === bSec ? updatedBar : c)
    candle.setData(updatedData)
    
    // 거래량 업데이트
    const existingVol = vol?.data?.() ?? []
    const existingVolData = existingVol.find(v => v.time === bSec)
    const newVol = (existingVolData?.value ?? 0) + (Number.isFinite(volInc) ? Math.max(0, Number(volInc)) : 0)
    const color = price >= existingCandle.open ? '#D64545' : '#4575D6'
    vol.update({ time: bSec, value: newVol, color })
    
    // 현재 상태 업데이트
    curTimeSec = bSec
    curBar = updatedBar
    curVol = newVol
    
    // 캔들 통계 업데이트
    emitCandleStats()
  } else {
    // 새 캔들 생성 (일반 시간 기반 차트는 실시간으로 생성)
    if (curTimeSec === null || curTimeSec !== bSec) {
      curTimeSec = bSec
      curVol = 0
      curBar = { time: bSec, open: price, high: price, low: price, close: price }
    }
    curBar.close = price
    curBar.high = Math.max(curBar.high, price)
    curBar.low  = Math.min(curBar.low,  price)
    
    // wick 색상이 제대로 업데이트되도록 캔들을 다시 설정
    // candle.update()로 추가한 캔들도 포함되도록 다시 가져오기
    const currentData = candle?.data?.() ?? []
    const existingInChart = currentData.find(c => c.time === bSec)
    
    if (existingInChart) {
      // 이미 차트에 있으면 업데이트
      const updatedData = currentData.map(c => c.time === bSec ? curBar : c)
      candle.setData(updatedData)
    } else {
      // 차트에 없으면 추가
      const newData = [...currentData, curBar].sort((a, b) => a.time - b.time)
      candle.setData(newData)
    }
    
    const add = Number.isFinite(volInc) ? Math.max(0, Number(volInc)) : 0
    curVol += add
    updateVolumeForCurrentBucket()
    
    // 캔들 통계 업데이트
    emitCandleStats()
  }
}
function pushCandle(m) {
  if (m.type !== 'candle') return
  if (m.symbol !== props.symbol) return
  // TF 비교: canonTf로 정규화해서 비교
  if (m.tf && canonTf(m.tf) !== canonTf(props.timeframe)) {
    return
  }
  
  const startMs  = normTsMs(m.windowStart ?? m.time ?? m.ts)
  const startSec = Math.floor(startMs / 1000)
  
  // 캘린더 기반 차트(D, M, Y)에서 현재 기간인지 확인
  if (isCalendarTimeframe(props.timeframe)) {
    if (!isCurrentPeriod(startMs, props.timeframe)) {
      return // 현재 기간이 아니면 무시
    }
  }
  
  const bar = { time: startSec, open:+m.open, high:+m.high, low:+m.low, close:+m.close }
  const volumeNum = Number(m.volume ?? 0)
  
  // 캘린더 기반 차트에서는 setData로 업데이트하여 applyTick에서 찾을 수 있도록 함
  if (isCalendarTimeframe(props.timeframe)) {
    const allData = candle?.data?.() ?? []
    const existingIndex = allData.findIndex(c => c.time === startSec)
    if (existingIndex >= 0) {
      // 기존 캔들 업데이트
      const updatedData = allData.map((c, i) => i === existingIndex ? bar : c)
      candle.setData(updatedData)
    } else {
      // 새 캔들 추가 (서버에서 온 캔들)
      const newData = [...allData, bar].sort((a, b) => a.time - b.time)
      candle.setData(newData)
    }
  } else {
    candle.update(bar)
  }
  
  curTimeSec = startSec
  curBar = bar
  curVol = volumeNum
  updateVolumeForCurrentBucket()
  // 1초봉일 때만 저장
  if (isOneSecondTimeframe()) {
    savePendingThrottled()
  }
  
  // 캔들 통계 업데이트 이벤트 발생
  emitCandleStats()
  
  const isFinal = m.isFinal === true || m.isFinal === 'true' || m.isFinal === 1 || m.isFinal === '1'
  if (isFinal) {
    curTimeSec = Math.floor(normTsMs(m.windowEnd ?? (startMs + tfMs)) / 1000)
    curBar = { time: curTimeSec, open: bar.close, high: bar.close, low: bar.close, close: bar.close }
    curVol = 0
    
    // 캘린더 기반 차트에서는 setData로 업데이트
    if (isCalendarTimeframe(props.timeframe)) {
      const allData = candle?.data?.() ?? []
      const existingIndex = allData.findIndex(c => c.time === curTimeSec)
      if (existingIndex >= 0) {
        const updatedData = allData.map((c, i) => i === existingIndex ? curBar : c)
        candle.setData(updatedData)
      } else {
        const newData = [...allData, curBar].sort((a, b) => a.time - b.time)
        candle.setData(newData)
      }
    } else {
      candle.update(curBar)
    }
    vol.update({ time: curTimeSec, value: 0 })
  }
}
function pushTick(m) {
  if (m.symbol !== props.symbol) return
  const price = pickPrice(m)
  const tsMs  = pickTsMs(m)
  const vol   = pickVol(m)
  if (!Number.isFinite(price) || !Number.isFinite(tsMs)) return
  applyTick(tsMs, price, vol)
}
function makeTickFormatter() {
  const showSeconds = tfMs < 60_000
  return (time) => {
    const t = typeof time === 'object' && time.year
      ? new Date(Date.UTC(time.year, time.month - 1, time.day))
      : new Date((Number(time) || 0) * 1000)
    const k = new Date(t.toLocaleString('en-US', { timeZone: KST }))
    
    // 년 차트: 항상 년만 표시
    if (props.timeframe === 'Y') {
      return k.getFullYear().toString()
    }
    
    // 월 차트: 년이 넘어가면 년 표시, 월이 넘어가면 월 표시
    if (props.timeframe === 'M') {
      const hh = k.getHours(), mm = k.getMinutes()
      if (hh === 8 && mm === 0) {
        const m = k.getMonth() + 1
        const d = k.getDate()
        if (d === 1) {
          return `${k.getFullYear()}-${m.toString().padStart(2, '0')}`
        }
        return `${m}월`
      }
      return `${k.getFullYear()}-${(k.getMonth() + 1).toString().padStart(2, '0')}`
    }
    
    // 1분 차트: 하루가 넘어가면 일 표시
    if (props.timeframe === '1m') {
      const hh = k.getHours(), mm = k.getMinutes()
      if (hh === 8 && mm === 0) {
        const m = k.getMonth() + 1
        const d = k.getDate()
        return k.getDate() === 1 ? `${m}월 ${d}일` : `${d}일`
      }
      return (showSeconds
        ? new Intl.DateTimeFormat('ko-KR',{hour:'2-digit',minute:'2-digit',second:'2-digit',hour12:false,timeZone:KST})
        : new Intl.DateTimeFormat('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false,timeZone:KST})
      ).format(k)
    }
    
    // 일 차트: 기본적으로 일 표시, 월이 넘어가면 월, 년이 넘어가면 년 표시
    if (props.timeframe === 'D') {
      const hh = k.getHours(), mm = k.getMinutes()
      if (hh === 9 && mm === 0) {
        const m = k.getMonth() + 1
        const d = k.getDate()
        const y = k.getFullYear()
        // 년이 넘어가면 년 표시
        if (m === 1 && d === 1) {
          return `${y}년`
        }
        // 월이 넘어가면 월 표시
        if (d === 1) {
          return `${m}월`
        }
        // 기본적으로 일 표시
        return `${d}일`
      }
      // 평상시에는 표시하지 않음
      return ''
    }
    
    // 기타 시간대 (1초 등)
    return (showSeconds
      ? new Intl.DateTimeFormat('ko-KR',{hour:'2-digit',minute:'2-digit',second:'2-digit',hour12:false,timeZone:KST})
      : new Intl.DateTimeFormat('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false,timeZone:KST})
    ).format(k)
  }
}
function makeTimeFormatter() {
  const showSeconds = tfMs < 60_000
  return (time) => {
    const t = typeof time === 'object' && time.year
      ? new Date(Date.UTC(time.year, time.month - 1, time.day))
      : new Date((Number(time) || 0) * 1000)
    const k = new Date(t.toLocaleString('en-US', { timeZone: KST }))
    
    // 년 차트: YYYY 형식
    if (props.timeframe === 'Y') {
      return k.getFullYear().toString()
    }
    
    // 월 차트: YYYY-MM 형식
    if (props.timeframe === 'M') {
      const year = k.getFullYear()
      const month = (k.getMonth() + 1).toString().padStart(2, '0')
      return `${year}-${month}`
    }
    
    // 일 차트: YYYY-MM-DD 형식
    if (props.timeframe === 'D') {
      const year = k.getFullYear()
      const month = (k.getMonth() + 1).toString().padStart(2, '0')
      const day = k.getDate().toString().padStart(2, '0')
      return `${year}-${month}-${day}`
    }
    
    // 1분 차트: YYYY-MM-DD HH:MM 형식
    if (props.timeframe === '1m') {
      const year = k.getFullYear()
      const month = (k.getMonth() + 1).toString().padStart(2, '0')
      const day = k.getDate().toString().padStart(2, '0')
      const hour = k.getHours().toString().padStart(2, '0')
      const minute = k.getMinutes().toString().padStart(2, '0')
      return `${year}-${month}-${day} ${hour}:${minute}`
    }
    
    // 기타 시간대: YYYY-MM-DD HH:MM:SS 형식
    const year = k.getFullYear()
    const month = (k.getMonth() + 1).toString().padStart(2, '0')
    const day = k.getDate().toString().padStart(2, '0')
    const timeStr = (showSeconds
      ? new Intl.DateTimeFormat('ko-KR',{hour:'2-digit',minute:'2-digit',second:'2-digit',hour12:false,timeZone:KST})
      : new Intl.DateTimeFormat('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false,timeZone:KST})
    ).format(k)
    return `${year}-${month}-${day} ${timeStr}`
  }
}

// 일봉 데이터를 별도로 조회하여 통계 계산
let dailyCandleCache = null
let dailyCandleCacheTime = 0
// 년봉 데이터를 별도로 조회하여 통계 계산
let yearlyCandleCache = null
let yearlyCandleCacheTime = 0
const DAILY_CACHE_DURATION = 60 * 1000 // 일봉: 1분 캐시
const YEARLY_CACHE_DURATION = 60 * 60 * 1000 // 년봉: 1시간 캐시 (년봉은 자주 변하지 않음)

async function loadDailyCandlesForStats() {
  const now = Date.now()
  // 캐시가 있고 1분 이내면 재사용
  if (dailyCandleCache && (now - dailyCandleCacheTime) < DAILY_CACHE_DURATION) {
    return dailyCandleCache
  }
  
  try {
    const nowDate = new Date()
    const toDate = nowDate.toISOString().slice(0, 10)
    
    // 일봉 데이터 조회 (최근 데이터만)
    const resp = await fetchPageNdjson(props.symbol, 'D', toDate, 30, { 
      includePartial: true, 
      signal: abortCtrl?.signal 
    })
    
    const dailyCandles = []
    for await (const c of ndjsonStream(resp)) {
      const tSec = Math.floor(Number(c.windowStart ?? c.ts ?? c.time) / 1000)
      if (!Number.isFinite(tSec)) continue
      dailyCandles.push({ 
        time: tSec, 
        open: +c.open, 
        high: +c.high, 
        low: +c.low, 
        close: +c.close, 
        volume: +(c.volume ?? 0) 
      })
    }
    
    dailyCandleCache = dailyCandles
    dailyCandleCacheTime = now
    return dailyCandles
  } catch (e) {
    if (e?.name !== 'AbortError') console.error('일봉 데이터 조회 실패:', e)
    return dailyCandleCache || []
  }
}

async function loadYearlyCandlesForStats() {
  const now = Date.now()
  // 캐시가 있고 1시간 이내면 재사용 (년봉은 자주 변하지 않음)
  if (yearlyCandleCache && (now - yearlyCandleCacheTime) < YEARLY_CACHE_DURATION) {
    return yearlyCandleCache
  }
  
  try {
    const nowDate = new Date()
    const toDate = nowDate.toISOString().slice(0, 10)
    
    // 년봉 데이터 조회 (최근 50년)
    const resp = await fetchPageNdjson(props.symbol, 'Y', toDate, 50, { 
      includePartial: true, 
      signal: abortCtrl?.signal 
    })
    
    const yearlyCandles = []
    for await (const c of ndjsonStream(resp)) {
      const tSec = Math.floor(Number(c.windowStart ?? c.ts ?? c.time) / 1000)
      if (!Number.isFinite(tSec)) continue
      yearlyCandles.push({ 
        time: tSec, 
        open: +c.open, 
        high: +c.high, 
        low: +c.low, 
        close: +c.close, 
        volume: +(c.volume ?? 0) 
      })
    }
    
    yearlyCandleCache = yearlyCandles
    yearlyCandleCacheTime = now
    return yearlyCandles
  } catch (e) {
    if (e?.name !== 'AbortError') console.error('년봉 데이터 조회 실패:', e)
    return yearlyCandleCache || []
  }
}

// 캔들 통계 계산 및 이벤트 발생 (KST 기준, 쓰로틀링 적용)
let statsUpdateTimer = null
const STATS_UPDATE_INTERVAL = 30 * 1000 // 30초마다 최대 1회 업데이트 (년봉 API 호출 최소화)

function emitCandleStatsThrottled() {
  // 1초봉일 때는 통계 업데이트 하지 않음 (API 호출 방지)
  if (props.timeframe === '1s') return
  
  // 이미 타이머가 있으면 무시
  if (statsUpdateTimer) return
  
  statsUpdateTimer = setTimeout(() => {
    statsUpdateTimer = null
    emitCandleStats()
  }, STATS_UPDATE_INTERVAL)
}

async function emitCandleStats() {
  const now = new Date()
  const nowKst = toKstDate(now.getTime())
  const todayKst = new Date(nowKst.getFullYear(), nowKst.getMonth(), nowKst.getDate())
  const thisYearKst = nowKst.getFullYear()
  
  let dailyLow = null, dailyHigh = null
  let yearlyLow = null, yearlyHigh = null
  
  // 일간 통계: 일봉 데이터 기준
  const dailyCandles = await loadDailyCandlesForStats()
  const todayCandles = dailyCandles.filter(c => {
    const candleKst = toKstDate(c.time * 1000)
    return candleKst >= todayKst
  })
  
  if (todayCandles.length > 0) {
    dailyLow = Math.min(...todayCandles.map(c => c.low))
    dailyHigh = Math.max(...todayCandles.map(c => c.high))
  }
  
  // 연간 통계: 년봉 데이터 기준
  const yearlyCandles = await loadYearlyCandlesForStats()
  const thisYearCandles = yearlyCandles.filter(c => {
    const candleKst = toKstDate(c.time * 1000)
    return candleKst.getFullYear() === thisYearKst
  })
  
  if (thisYearCandles.length > 0) {
    yearlyLow = Math.min(...thisYearCandles.map(c => c.low))
    yearlyHigh = Math.max(...thisYearCandles.map(c => c.high))
  }
  
  // 부모로 이벤트 전달
  emit('candle-stats-updated', {
    dailyLow,
    dailyHigh,
    yearlyLow,
    yearlyHigh
  })
}

// 가격 포맷팅
function formatPrice(price) {
  return new Intl.NumberFormat('ko-KR').format(Math.round(price))
}

// 툴팁 업데이트
function updateTooltip(param) {
  if (!param || !param.time || !param.seriesData) {
    tooltip.value.visible = false
    return
  }
  
  const candleData = param.seriesData.get(candle)
  if (!candleData) {
    tooltip.value.visible = false
    return
  }
  
  // 캔들 데이터에서 OHLC 정보 추출
  const { open, high, low, close } = candleData
  
  // 시간 포맷팅
  const timeStr = makeTimeFormatter()(param.time)
  
  // 툴팁 위치 계산 (왼쪽 위)
  const rect = wrap.value.getBoundingClientRect()
  const x = rect.left + 20
  const y = rect.top + 20
  
  tooltip.value = {
    visible: true,
    style: {
      position: 'fixed',
      left: `${x}px`,
      top: `${y}px`,
      zIndex: 1000
    },
    date: timeStr,
    open,
    high,
    low,
    close
  }
}

// KST 기준 YYYY-MM-DD
function toKstYmd(ms) {
  const k = new Date(new Date(ms).toLocaleString('en-US', { timeZone: KST }))
  const y = k.getFullYear()
  const m = String(k.getMonth() + 1).padStart(2, '0')
  const d = String(k.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

async function loadCandles() {
  try {
    abortCtrl?.abort?.(); abortCtrl = new AbortController()
    candle.setData([]); vol.setData([])
    const seed = restorePending()
    const buf = []
    
    // 모든 차트는 fetchPageNdjson 사용
    const wantPartial = (props.timeframe === 'D' || props.timeframe === 'M' || props.timeframe === 'Y' || props.timeframe === '1s')
    const now = new Date()
    
    // 최신 데이터를 보기 위해 현재 날짜를 toDate로 설정
    // 백엔드의 defaultFromDateFor가 toDate로부터 과거 범위를 자동 계산함
    const toDate = now.toISOString().slice(0, 10)
    
    // 1초봉은 더 많은 데이터를 요청 (최근 1일치)
    const count = props.timeframe === '1s' ? 2000 : 200
    
    const resp = await fetchPageNdjson(props.symbol, canonTf(props.timeframe), 
      toDate, count, { includePartial: wantPartial, signal: abortCtrl.signal })
    
    for await (const c of ndjsonStream(resp)) {
      const tSec = Math.floor(Number(c.windowStart ?? c.ts ?? c.time) / 1000)
      if (!Number.isFinite(tSec)) continue
      buf.push({ time:tSec, open:+c.open, high:+c.high, low:+c.low, close:+c.close, volume:+(c.volume ?? 0) })
    }

    buf.sort((a,b)=>a.time-b.time)

    const merged = []

    for (let i=0;i<buf.length;i++){
      if (i===0 || buf[i].time !== buf[i-1].time) merged.push(buf[i])
      else merged[merged.length-1] = buf[i]
    }

    // 시간 순서대로 정렬하여 차트에 설정
    const sortedCandles = merged.map(({time, open, high, low, close}) => ({ time, open, high, low, close }))
    const sortedVolumes = merged.map(({time, volume, open, close}) => ({
      time, value: volume, color: (close >= open) ? '#D64545' : '#4575D6',
    }))
    
    candle.setData(sortedCandles)
    vol.setData(sortedVolumes)

    // ✅ 1초봉일 때만 로컬에 저장된 "진행 중" 바 복원 (서버 partial이 없어도 보이게)
    if (isOneSecondTimeframe() && seed && Number.isFinite(seed.time) && seed.bar) {
      curTimeSec = seed.time
      curBar = seed.bar
      curVol = seed.vol ?? 0
      // seed를 차트에 반영
      candle.update(curBar)
      const color = (curBar.close >= curBar.open) ? '#D64545' : '#4575D6'
      vol.update({ time: curTimeSec, value: curVol, color })
      savePendingThrottled()
    } else if (merged.length) {
      const last = merged[merged.length - 1]
      curTimeSec = last.time
      curBar = { time:last.time, open:last.open, high:last.high, low:last.low, close:last.close }
      curVol = 0
      // 1초봉일 때만 저장
      if (isOneSecondTimeframe()) {
        savePendingThrottled()
      }
    }
    
    // 초기 로드 후 캔들 통계 업데이트 (일봉 데이터 기준, 1초봉 제외)
    if (props.timeframe !== '1s') {
      emitCandleStats()
    }
  } catch (e) {
    if (e?.name !== 'AbortError') console.error('stream error', e)
  }
}

// ===== 페이징 로드 (왼쪽 스크롤 시 과거 더 불러오기) =====
let isLoadingMore = false
async function loadMorePast() {
  if (isLoadingMore) return
  isLoadingMore = true
  try {
    const data = candle?.data?.() ?? []
    if (!data.length) { isLoadingMore = false; return }
    const oldest = data[0]
    const oldestMs = Number(oldest?.time ?? 0) * 1000
    if (!Number.isFinite(oldestMs) || oldestMs <= 0) { isLoadingMore = false; return }
    const d = new Date(oldestMs)
    const toYmd = d.toISOString().slice(0,10)

    const wantPartial2 = (props.timeframe === 'D' || props.timeframe === 'M' || props.timeframe === 'Y')
    const resp = await fetchPageNdjson(props.symbol, canonTf(props.timeframe), toYmd, 2000, { includePartial: wantPartial2, signal: abortCtrl.signal })
    const more = []
    for await (const c of (await import('@/lib/ndjson/ndjson.js')).ndjsonStream(resp)) {
      const tSec = Math.floor(Number(c.windowStart ?? c.ts ?? c.time) / 1000)
      if (!Number.isFinite(tSec)) continue
      more.push({ time:tSec, open:+c.open, high:+c.high, low:+c.low, close:+c.close, volume:+(c.volume ?? 0) })
    }
    more.sort((a,b)=>a.time-b.time)
    if (!more.length) { isLoadingMore = false; return }
    
    // 기존 데이터와 병합(시간 오름차순, 중복 제거) + 기존 거래량 보존
    const existing = candle?.data?.() ?? []
    const existingVol = vol?.data?.() ?? []

    // time -> volume 맵 (기존 거래량 유지)
    const volByTime = new Map()
    for (const v of existingVol) {
      if (v && Number.isFinite(v.time)) volByTime.set(v.time, Number(v.value ?? 0))
    }
    for (const m of more) {
      if (m && Number.isFinite(m.time)) volByTime.set(m.time, Number(m.volume ?? 0))
    }

    const merged = [...more, ...existing].sort((a,b)=>a.time-b.time)
    const dedup = []
    for (let i=0;i<merged.length;i++) {
      if (i===0 || merged[i].time !== merged[i-1].time) dedup.push(merged[i])
      else dedup[dedup.length-1] = merged[i]
    }
    candle.setData(dedup.map(({time, open, high, low, close}) => ({ time, open, high, low, close })))
    vol.setData(dedup.map(({time, open, close}) => ({
      time,
      value: Number(volByTime.get(time) ?? 0),
      color: (close >= open) ? '#D64545' : '#4575D6',
    })))
    
    // 페이징 로드 후 캔들 통계 업데이트
    emitCandleStats()
  } catch (e) {
    if (e?.name !== 'AbortError') console.error('loadMorePast error', e)
  } finally {
    isLoadingMore = false
  }
}

function attachPagingEvents() {
  const ts = chart?.timeScale?.()
  if (!ts) return
  
  // 뷰포트가 왼쪽 경계에 근접하면 추가 로드
  ts.subscribeVisibleTimeRangeChange(() => {
    const range = ts.getVisibleLogicalRange?.()
    if (!range) return
    
    const leftEdge = range.from
    const dataLength = candle?.data?.()?.length ?? 0
    
    // 왼쪽이 비어있거나 시작 근처에 있으면 더 불러오기
    if (leftEdge != null && (leftEdge < 10 || leftEdge < dataLength * 0.1)) {
      loadMorePast()
    }
  })
}

// 툴팁 이벤트 연결
function attachTooltipEvents() {
  if (!chart) return
  
  chart.subscribeCrosshairMove((param) => {
    updateTooltip(param)
  })
}

// ===== resize =====
function resize() {
  if (!wrap.value || !chart) return
  const w = wrap.value.clientWidth
  const h = wrap.value.clientHeight
  chart.applyOptions({ width: w - 48<0 ? 0 : w - 48, height: h - 48 - 56 < 0 ? 0 : h -48-56 })
}

onMounted(() => {
  const parsed = parseTf(props.timeframe)
  tfMs = parsed.ms
  // 캘린더 기반 차트(D, M, Y)에서도 실시간 업데이트 허용
  synthFromTicks = !parsed.calendar || isCalendarTimeframe(props.timeframe)

  chart = createChart(el.value, {
    layout: { background: { color:'#FFFFFF' }, textColor:'#5E6165', fontFamily: '"Noto Sans KR", sans-serif',
              panes:{ separatorColor:'#e3e5e8', separatorHoverColor:'rgba(0,0,0,.08)', enableResize:true } },
    grid: { vertLines:{ color:'#F0F2F5' }, horzLines:{ color:'#F0F2F5' } },
    timeScale: { borderColor:'#E4E5E7', timeVisible:true, secondsVisible: tfMs < 60_000, tickMarkFormatter: makeTickFormatter() },
    rightPriceScale: { borderColor:'#E4E5E7' }, leftPriceScale: { visible:false },
    alignLabels:false,
    crosshair:{ 
      mode: 1, 
      vertLine:{ visible:true, labelVisible:true, labelBackgroundColor:'rgba(0,0,0,0.8)', labelTextColor:'#fff' }, 
      horzLine:{ visible:true, labelVisible:true, labelBackgroundColor:'rgba(0,0,0,0.8)', labelTextColor:'#fff' } 
    },
    localization:{ locale:'ko-KR', dateFormat:'MM월 dd일', timeFormatter: makeTimeFormatter() },
  })
  candle = chart.addSeries(CandlestickSeries,
    { 
      upColor:'#D64545', 
      downColor:'#4575D6', 
      borderVisible:false, 
      wickUpColor:'#D64545', 
      wickDownColor:'#4575D6',
      priceFormat:{ type:'price', precision:0, minMove:1 },
      lastValueVisible: true,
      priceLineVisible: false
    }, 0)
  vol = chart.addSeries(HistogramSeries, { priceFormat:{ type:'volume' } }, 1)

  const panes = chart.panes(); if (panes[1]) panes[1].setHeight(60)

  const ro = new ResizeObserver(resize)
  ro.observe(wrap.value); chart._ro = ro; resize()

  loadCandles()
  attachPagingEvents()
  attachTooltipEvents()
})

onBeforeUnmount(() => {
  chart?._ro?.disconnect?.()
  chart?.remove?.()
  chart = candle = vol = null
  // 1초봉일 때만 저장
  if (isOneSecondTimeframe()) {
    try { savePendingNow() } catch {}
  }
})

watch(() => props.timeframe, (tf) => {
  const parsed = parseTf(tf)
  tfMs = parsed.ms
  // 캘린더 기반 차트(D, M, Y)에서도 실시간 업데이트 허용
  synthFromTicks = !parsed.calendar || isCalendarTimeframe(tf)
  curTimeSec = null; curBar = null; curVol = 0; prevClose = null; lastDir='buy'
  candle?.setData?.([]); vol?.setData?.([]); 
  // 1초봉이 아닌 다른 차트로 바뀔 때만 localStorage 정리
  if (!isOneSecondTimeframe()) {
    clearPending()
  }
  // 일봉/년봉 캐시 초기화 (차트 단위 변경 시)
  dailyCandleCache = null
  dailyCandleCacheTime = 0
  yearlyCandleCache = null
  yearlyCandleCacheTime = 0
  chart?.applyOptions?.({
    timeScale: { secondsVisible: tfMs < 60_000, tickMarkFormatter: makeTickFormatter() },
    localization: { locale:'ko-KR', dateFormat:'MM월 dd일', timeFormatter: makeTimeFormatter() },
  })
  loadCandles()
})

watch(() => props.symbol, () => {
  curTimeSec = null; curBar = null; curVol = 0; prevClose = null; lastDir='buy'
  candle?.setData?.([]); vol?.setData?.([]); 
  // 1초봉이 아닌 다른 차트로 바뀔 때만 localStorage 정리
  if (!isOneSecondTimeframe()) {
    clearPending()
  }
  // 일봉/년봉 캐시 초기화 (심볼 변경 시)
  dailyCandleCache = null
  dailyCandleCacheTime = 0
  yearlyCandleCache = null
  yearlyCandleCacheTime = 0
  loadCandles()
})

// 부모에서 접근할 수 있게 메서드 노출
defineExpose({
  pushCandle,
  pushTick,
})
</script>

<style scoped>
.chart-card {
  width: 100%;
  flex: 1;
  min-height: 400px;
  background: #FFFFFF;
  border: none;
  border-radius: 0;
  padding: 12px 24px;
  font-family: "Noto Sans KR", sans-serif;
  box-shadow: none;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
}
.chart-card.fullscreen {
  position: fixed;
  inset: 0;
  z-index: 9999;
  border-radius: 0;
  padding: 16px;
}
.toolbar {
  display: flex; align-items: center; justify-content: space-between;
  height: 56px; padding-bottom: 8px; border-bottom: 1px solid #E4E5E7; margin-bottom: 8px;
}
.left { display: flex; gap: 10px; align-items: center; }
.tf-group { display: inline-flex; gap: 6px; background: #F4F6F8; padding: 4px; border-radius: 10px; }
.tf-btn {
  border: 0; background: transparent; padding: 6px 10px; border-radius: 8px;
  font-size: 12px; color: #444; cursor: pointer;
}
.tf-btn.active { background: #e9edf2; font-weight: 700; color: #111; }
.tf-btn:hover { background: #eef2f6; }
.right .action-btn {
  border: 0; background: #f3f5f7; padding: 6px 10px; border-radius: 8px; cursor: pointer; font-size: 12px; color: #333;
}
.right .action-btn:hover { background: #e9edf2; }
.chart-area { flex: 1; width: 100%; height: 100%; }

/* OHLC 툴팁 스타일 */
.ohlc-tooltip {
  background: rgba(0, 0, 0, 0.9);
  color: white;
  border-radius: 8px;
  padding: 12px;
  font-size: 12px;
  font-family: "Noto Sans KR", sans-serif;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.3);
  pointer-events: none;
  min-width: 200px;
}

.tooltip-header {
  font-weight: 600;
  margin-bottom: 8px;
  color: #fff;
  border-bottom: 1px solid rgba(255, 255, 255, 0.2);
  padding-bottom: 4px;
}

.tooltip-content {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.tooltip-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.tooltip-row .label {
  color: #ccc;
  font-size: 11px;
  min-width: 30px;
}

.tooltip-row .value {
  font-weight: 600;
  font-size: 12px;
  flex: 1;
  text-align: right;
}

.tooltip-row .value.open { color: #4A90E2; }
.tooltip-row .value.high { color: #D64545; }
.tooltip-row .value.low { color: #4575D6; }
.tooltip-row .value.close { color: #F5A623; }
</style>

