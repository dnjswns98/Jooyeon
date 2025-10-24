import { WsClient } from './ws.js';

// 싱글톤 WsClient 인스턴스
export const client = new WsClient();

let connectionPromise = null;

/**
 * 공유된 WebSocket 연결을 시작합니다.
 * 이미 연결 중이거나 연결된 경우, 기존 연결 프로미스를 반환합니다.
 * @returns {Promise<boolean>} 연결 성공 여부를 나타내는 프로미스
 */
export function connect() {
  if (client.connected || client.connecting) {
    return connectionPromise;
  }
  connectionPromise = client.connect();
  return connectionPromise;
}
