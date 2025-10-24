import http from '../axios';

export function fetchDisclosures(stockId, params = {}) {
  if (!stockId) {
    throw new Error('stockId is required to fetch disclosures.');
  }
  return http.get('/api/v1/dart/list', {
    params: { stockId, ...params },
  });
}
