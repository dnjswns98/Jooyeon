import http from '../axios';

// 계좌 정보 조회 (보유 현금)
export const getAccountInfo = () => {
  return http.get('/api/v1/account/');
};

// 보유 주식 목록 조회
export const getHoldings = () => {
  // 페이지네이션 없이 모든 보유 주식을 가져오기 위해 큰 size 값을 사용합니다.
  return http.get('/api/v1/stock/holdings?size=1000');
};

// 계좌 초기화
export const resetAccount = () => {
  return http.post('/api/v1/account/reset');
};