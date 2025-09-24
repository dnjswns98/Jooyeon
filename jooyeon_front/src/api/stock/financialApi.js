import http from '@/api/axios';

export const fetchIncomeStatement = (stockCode, unit) => {
  return http.get('/kis/income-statement', {
    params: { stockCode, unit },
  });
}

export function fetchBalanceSheet(stockCode, unit = '0') {
  return http.get('/kis/balance-sheet', {
    params: { stockCode, unit },
  });
}
