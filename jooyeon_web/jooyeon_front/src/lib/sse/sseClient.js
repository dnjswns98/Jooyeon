// src/lib/sseClient.js
const listeners = new Map();
let es = null;
let connected = false;
let lastToken = null;
let base = null;
let retryCount = 0;
const maxRetryDelay = 20000;

function parse(evt) {
  let data = evt?.data;
  if (typeof data === 'string') {
    try { data = JSON.parse(data); } catch {}
  }
  return data;
}

function emit(eventName, data, rawEvent) {
  const set = listeners.get(eventName);
  if (!set) return;
  for (const fn of set) {
    try { fn(data, rawEvent); } catch (e) { console.error("[SSE] listener error:", e); }
  }
}

export function on(eventName, handler) {
  if (!listeners.has(eventName)) listeners.set(eventName, new Set());
  listeners.get(eventName).add(handler);
  return () => listeners.get(eventName)?.delete(handler);
}

export function connect({ baseUrl, token }) {
  disconnect();

  if (!token) {
    console.warn("[SSE] no token, skip connect");
    return;
  }
  if (!baseUrl) {
    console.error("[SSE] baseUrl is missing!");
    return;
  }

  let url;
  try {
    url = new URL('/api/v1/notify/stream', baseUrl);
  } catch (e) {
    console.error("[SSE] invalid baseUrl:", baseUrl, e);
    return;
  }

  lastToken = token;
  base = baseUrl;
  url.searchParams.set('token', token);

  console.log("[SSE] connecting to", url.toString());

  es = new EventSource(url.toString(), { withCredentials: false });

  es.onopen = () => {
    connected = true;
    retryCount = 0;
    console.log("[SSE] connected");
  };

  es.onmessage = (evt) => {
    console.log("[SSE][message]", evt.data);
    emit('message', parse(evt), evt);
  };

  es.addEventListener('ORDER_STATUS', (evt) => {
    console.log("[SSE][ORDER_STATUS]", evt.data);
    emit('ORDER_STATUS', parse(evt), evt);
  });

  es.onerror = (err) => {
    connected = false;
    console.warn("[SSE] error, will retry", err);
    es?.close();
    const delay = Math.min(1000 * 2 ** retryCount, maxRetryDelay);
    retryCount += 1;
    console.log(`[SSE] retrying in ${delay}ms`);
    setTimeout(() => {
      connect({ baseUrl: base, token: lastToken });
    }, delay);
  };
}

export function disconnect() {
  if (es) {
    console.log("[SSE] disconnect");
    es.close();
    es = null;
  }
  connected = false;
}

export function isConnected() {
  return connected;
}
