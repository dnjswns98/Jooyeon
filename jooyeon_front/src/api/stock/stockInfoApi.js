import http from '../axios'

export async function getStock(stockCode) {
  const { data } = await http.get(`/api/v1/stock/${stockCode}`)
  return data
}

export const getStockList = async (page = 0, size = 20) => {
    return await http.get(`/api/v1/stock/`, {
        params: {
            page,
            size,
            sort: 'stockCode,asc',
        },
    });
};