const API_BASE = import.meta.env.VITE_STOCK_BASE_URL || 'http://localhost:8085';

/**
 * 특정 종목의 최신 tick 데이터 조회
 */
export async function getLatestTick(symbol) {
  const response = await fetch(`${API_BASE}/chart/tick/${symbol}`);
  if (!response.ok) {
    throw new Error(`Failed to fetch latest tick for ${symbol}: ${response.statusText}`);
  }
  return response.json();
}

/**
 * 여러 종목의 최신 tick 데이터 일괄 조회
 */
export async function getLatestTicks(symbols) {
  const response = await fetch(`${API_BASE}/chart/tick/batch`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(symbols),
  });
  
  if (!response.ok) {
    throw new Error(`Failed to fetch latest ticks: ${response.statusText}`);
  }
  return response.json();
}

/**
 * 모든 종목의 최신 tick 데이터 조회
 */
export async function getAllLatestTicks() {
  const response = await fetch(`${API_BASE}/chart/tick/all`);
  if (!response.ok) {
    throw new Error(`Failed to fetch all latest ticks: ${response.statusText}`);
  }
  return response.json();
}

/**
 * 특정 종목의 최신 OrderBook 조회
 */
export async function getLatestOrderBook(symbol) {
  const response = await fetch(`${API_BASE}/chart/orderbook/${symbol}`);
  if (!response.ok) {
    throw new Error(`Failed to fetch latest orderbook for ${symbol}: ${response.statusText}`);
  }
  return response.json();
}

/**
 * Redis 연결 상태 확인
 */
export async function getRedisStatus() {
  const response = await fetch(`${API_BASE}/chart/redis/status`);
  if (!response.ok) {
    throw new Error(`Failed to fetch Redis status: ${response.statusText}`);
  }
  return response.json();
}
