import http from '@/api/axios';

export const fetchIncomeStatement = (stockCode, unit) => {
  return http.get('/api/v1/admin/kis/income-statement', {
    params: { stockCode, unit },
  });
}

export function fetchBalanceSheet(stockCode, unit = '0') {
  return http.get('/api/v1/admin/kis/kis/balance-sheet', {
    params: { stockCode, unit },
  });
}
