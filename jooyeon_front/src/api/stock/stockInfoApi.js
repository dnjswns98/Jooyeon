import http from '../axios'

export async function fetchCurrentPrice(stockCode) {
  const { data } = await http.get('/api/v1/kis/current-price', {
    params: {
      stock_code: stockCode,
    },
  });
  return data;
}

export async function getStock(stockCode) {
  const { data } = await http.get(`/api/v1/stock/${stockCode}`)
  return data
}

export const getStockList = async (page = 0, size = 20) => {
    return await http.get(`/api/v1/stock/`,
        {
            params: {
                page,
                size,
                sort: 'marketCap,desc',
            },
        });
};

export const searchStocks = async (keyword, page = 0, size = 20) => {
  return await http.get('/api/v1/stock/search', {
    params: {
      q: keyword,
      page,
      size,
      sort: 'name,asc',
    },
  });
};

export const getMyHoldings = async (page = 0, size = 20) => {
  return await http.get('/api/v1/stock/holdings', {
    params: {
      page,
      size,
      sort: 'stockCode,asc',
    },
  });
};

export async function getHoldingByStockCode(stockCode) {
  try {
    const { data } = await http.get(`/api/v1/stock/holdings/${stockCode}`)
    return data;
  } catch (e) {
    if (e.response?.status === 404) return null; // 404 -> null
    throw e;
  }
}