import { defineStore } from 'pinia'
import { ref } from 'vue'
import { getStock } from '@/api/stock/stockInfoApi'

export const useStockStore = defineStore('stock', () => {
  const stock = ref(null)   // API 원본(StockDto)
  const loading = ref(false)
  const error = ref(null)

  async function fetchStock(code) {
    if (!code) return
    loading.value = true
    error.value = null
    try {
      stock.value = await getStock(code)
    } catch (e) {
      error.value = e?.response?.data?.message || e?.message || '요청 실패'
      stock.value = null
    } finally {
      loading.value = false
    }
  }

  function setPrice(price) {
    if (stock.value) {
      stock.value.closePrice = price;
    }
  }

  return { stock, loading, error, fetchStock, setPrice }
})