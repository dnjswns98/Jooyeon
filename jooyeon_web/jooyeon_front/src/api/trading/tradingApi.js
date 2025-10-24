import http from '../axios';

// 주식 매수 주문
export const placeBuyOrder = (stockCode, quantity, price,isMarket) => {
  return http.post('/api/v1/trading/buy', {
    stockCode,
    quantity,
    price,
      isMarket,
  });
};

// 주식 매도 주문
export const placeSellOrder = (stockCode, quantity, price,isMarket) => {
  return http.post('/api/v1/trading/sell', {
    stockCode,
    quantity,
    price,
      isMarket,
  });
};

// 특정 종목의 미체결 주문 내역 조회
export const getOpenOffers = (stockCode) => {
  return http.get(`/api/v1/trading/offers/open/${stockCode}`);
};

// 주문 취소
export const cancelOrder = (offerId) => {
  return http.patch(`/api/v1/trading/${offerId}`);
};

// 특정 종목의 완료(FILLED, CANCELLED) 주문 내역 조회
export const getCompletedOffers = (stockCode) => {
  return http.get(`/api/v1/trading/offers/completed/${stockCode}`);
};

// 사용자 전체 주문 내역 조회 (상태 구분 없이 전부)
export const getAllOffers = async (page = 1, size = 20) => {
  return await http.get('/api/v1/trading/offers', {
    params: {
      page,
      size,
      sort: 'updatedAt,DESC',
    },
  });
};

// 사용자 전체 체결 내역 조회
export const getAllTrades = async (page = 1, size = 20) => {
  return await http.get('/api/v1/trading/trades', {
    params: {
      page,
      size,
      sort: 'createdAt,DESC', // 최신순
    },
  });
};
