// src/api/http.ts
import axios from 'axios'
import { useAuthStore } from '@/stores/auth.js';
import { reissue } from '@/api/auth/authApi.js';

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || import.meta.env.VITE_API_BASE_URL || '', // 프록시 쓰면 '' 그대로
  timeout: 100000,
})

// 요청 인터셉터 추가
http.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('accessToken');
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => {
    return Promise.reject(error);
  }
);

// 응답 인터셉터 추가
http.interceptors.response.use(
  (response) => {
    return response;
  },
  async (error) => {
    const originalRequest = error.config;
    const authStore = useAuthStore();

    // 401 에러이고, 재시도한 요청이 아니며, 재발급 요청이 아닌 경우
    if (error.response && error.response.status === 401 && !originalRequest._retry && originalRequest.url !== '/api/v1/auth/reissue') {
      originalRequest._retry = true; // 재시도 플래그 설정

      try {
        const { data } = await reissue(authStore.refreshToken);
        const newAccessToken = data.accessToken;
        
        authStore.setAccessToken(newAccessToken);
        originalRequest.headers.Authorization = `Bearer ${newAccessToken}`;
        
        // 원래 요청을 다시 실행
        return http(originalRequest);
      } catch (refreshError) {
        // 리프레시 토큰이 만료되었거나 유효하지 않은 경우
        console.error('Unable to refresh token, logging out.', refreshError);
        authStore.logout();
        return Promise.reject(refreshError);
      }
    }

    return Promise.reject(error);
  }
);


export default http
