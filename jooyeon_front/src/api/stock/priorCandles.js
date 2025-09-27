const API_BASE = import.meta.env.VITE_STOCK_BASE_URL || 'http://localhost:8085';

function canonTf(tf) {
  const m = String(tf ?? '').trim().match(/^(\d+)([a-zA-Z])$/);
  if (!m) return String(tf ?? '').trim();
  const n = m[1], u = m[2];
  if (u === 'd' || u === 'D') return n + 'D';
  if (u === 'y' || u === 'Y') return n + 'Y';
  if (u === 'M')              return n + 'M';
  if (u === 'm')              return n + 'm';
  if (u === 's' || u === 'S') return n + 's';
  if (u === 'h' || u === 'H') return n + 'h';
  return n + u;
}

export async function streamAllCandles(symbol, tf, { from = 0, includePartial = true, signal } = {}) {
  const to = new Date().toISOString().slice(0,10); // YYYY-MM-DD
  const qs = new URLSearchParams({
    symbol,
    tf: canonTf(tf),
    to,
    count: String(2000),
    includePartial: String(includePartial),
  });
  const url = `${API_BASE}/stock/candles/stream?${qs}`;
  return fetch(url, {
    signal,
    headers: { Accept: 'application/x-ndjson' },
  });
}

// 추가 페이지 요청 (왼쪽 스크롤 시 과거 더 불러오기)
export async function fetchPageNdjson(symbol, tf, toYmd, count = 2000, { includePartial = false, signal } = {}) {
  const qs = new URLSearchParams({
    symbol,
    tf: canonTf(tf),
    to: toYmd,
    count: String(count),
    includePartial: String(includePartial),
  });
  const url = `${API_BASE}/stock/candles/page-ndjson?${qs}`;
  return fetch(url, { signal, headers: { Accept: 'application/x-ndjson' } });
}