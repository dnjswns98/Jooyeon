import http from '@/api/axios';

export const fetchIncomeStatement = (stockCode, unit) => {
  return http.get('/api/v1/kis/income-statement', {
    params: { unit , stockCode},
  });
}

export function fetchBalanceSheet(stockCode, unit = '0') {
  return http.get('/api/v1/kis/kis/balance-sheet', {
    params: { unit , stockCode},
  });
}
