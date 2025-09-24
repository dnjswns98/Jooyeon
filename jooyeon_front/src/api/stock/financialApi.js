import http from '@/api/axios';

export const fetchIncomeStatement = (stock_code, unit) => {
  return http.get('/api/v1/kis/income-statement', {
    params: { unit , stock_code},
  });
}

export function fetchBalanceSheet(stock_code, unit = '0') {
  return http.get('/api/v1/kis/kis/balance-sheet', {
    params: { unit , stock_code},
  });
}
