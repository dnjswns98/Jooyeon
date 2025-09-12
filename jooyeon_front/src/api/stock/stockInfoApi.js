import http from '../axios'

export async function getStock(stockCode) {
  const { data } = await http.get(`/api/v1/stock/${stockCode}`)
  return data
}