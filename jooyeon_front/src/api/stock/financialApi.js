import http from '@/api/axios';

export function fetchIncomeStatement(stockCode, unit = '0') {
  return http.get('/api/v1/kis/finance/income-statement', {
    params: { stockCode, unit },
  });
}

export function fetchBalanceSheet(stockCode, unit = '0') {
  return http.get('/api/v1/kis/finance/balance-sheet', {
    params: { stockCode, unit },
  });
}
