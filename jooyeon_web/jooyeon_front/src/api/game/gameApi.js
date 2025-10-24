import http from '../axios';

// 게임 시작
export const startGame = () => http.post('/api/v1/game/start');

// 다음 턴
export const nextTurn = () => http.post('/api/v1/game/next');

// 주식 목록 조회 (검색 포함)
export const getStocks = (keyword = '') => http.get(`/api/v1/game/stocks/search?keyword=${keyword}`);

// 보유 주식 목록 조회 (검색 포함)
export const getHoldings = (keyword = '') => http.get(`/api/v1/game/holdings/search?keyword=${keyword}`);

// 주식 매수
export const buyStock = (stockCode, quantity) => http.post('/api/v1/game/stocks/buy', { stockCode, quantity });

// 주식 매도
export const sellStock = (stockCode, quantity) => http.post('/api/v1/game/stocks/sell', { stockCode, quantity });

// 종목 차트 조회 (최신 10일)
export const getChartData = (stockCode) => http.get(`/api/v1/game/charts/${stockCode}`);

// 포트폴리오 요약 조회
export const getSummary = () => http.get('/api/v1/game/summary');

// 현재 턴 뉴스 조회
export const getNewsForCurrentTurn = () => http.get('/api/v1/game/news');

// 뉴스 기록 조회 (최신 10턴)
export const getNewsArchive = () => http.get('/api/v1/game/news/archive');

// 유료 뉴스 구매
export const buyNews = (newsId) => http.post('/api/v1/game/news/buy', { newsId });

// 게임 존재 여부 확인
export const checkGameExists = () => http.get('/api/v1/game/exists');

// 뉴스 상세 조회
export const getNewsDetails = (newsId) => http.get(`/api/v1/game/news/${newsId}`);

// 게임 초기화
export const gameReset = () => http.post('/api/v1/game/reset');