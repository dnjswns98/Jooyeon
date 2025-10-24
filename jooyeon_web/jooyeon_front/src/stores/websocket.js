import { defineStore } from 'pinia';
import { ref } from 'vue';
import { client } from '@/lib/ws/wsClientManager';
import { bus } from '@/lib/ws/ws';

export const useWebSocketStore = defineStore('websocket', () => {
  const isConnected = ref(false);
  const isConnecting = ref(false);
  const error = ref(null);

  function connect() {
    if (client.connected || client.connecting) {
      return;
    }
    
    console.log('[WebSocketStore] Connecting...');
    isConnecting.value = true;
    error.value = null;

    client.connect();
  }

  function disconnect() {
    console.log('[WebSocketStore] Disconnecting...');
    client.destroy();
  }

  // Listen to connection status events from the bus
  bus.on('open', () => {
    console.log('[WebSocketStore] Connected.');
    isConnected.value = true;
    isConnecting.value = false;
    error.value = null;
  });

  bus.on('close', () => {
    console.log('[WebSocketStore] Disconnected.');
    isConnected.value = false;
    isConnecting.value = false;
  });

  bus.on('error', (err) => {
    console.error('[WebSocketStore] Error:', err);
    error.value = err;
    isConnected.value = false;
    isConnecting.value = false;
  });

  return {
    isConnected,
    isConnecting,
    error,
    connect,
    disconnect,
  };
});
