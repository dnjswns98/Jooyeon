// src/api/http.ts
import axios from 'axios'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '', // 프록시 쓰면 '' 그대로
  timeout: 8000,
})

export default http
