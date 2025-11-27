import http from '@/api/axios';

/**
 * 주식 코드로 관련 뉴스를 검색합니다.
 * @param {string} stockCode - 검색할 주식의 코드
 * @param {number} maxResults - 가져올 뉴스의 최대 개수
 * @returns {Promise<object>} - 뉴스 검색 결과
 */
export const searchNews = async (stockCode, maxResults = 20) => {
  const response = await http.post('/api/v1/stock/news/search', {
    stock_code: stockCode,
    max_results: maxResults,
  });
  return response.data;
};
