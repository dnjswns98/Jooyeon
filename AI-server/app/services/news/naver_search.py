import aiohttp
from typing import List, Dict, Any
from email.utils import parsedate_to_datetime
from datetime import datetime, timezone
from app.core.config import settings
import logging

TEST_IMAGE_URL = "[image 1536x1024 PNG]"

class NaverNewsSearchService:
    """네이버 뉴스 검색 서비스"""

    def __init__(self):
        self.client_id = settings.NAVER_CLIENT_ID
        self.client_secret = settings.NAVER_CLIENT_SECRET
        self.search_url = settings.NAVER_SEARCH_URL

    async def search_news(self, company_name: str, max_results: int = 20) -> List[Dict[str, Any]]:
        """
        네이버 뉴스 검색

        Args:
            company_name: 검색할 기업명
            max_results: 최대 결과 수 (1 또는 20 요청을 가정)

        Returns:
            List[Dict]: 정규화된 기사 목록
        """
        headers = {
            'X-Naver-Client-Id': self.client_id,
            'X-Naver-Client-Secret': self.client_secret,
            'User-Agent': 'Mozilla/5.0'
        }

        params = {
            'query': company_name,
            'display': min(max_results, 100),
            'start': 1,
            'sort': 'date'
        }

        try:
            async with aiohttp.ClientSession() as session:
                async with session.get(
                    self.search_url,
                    headers=headers,
                    params=params
                ) as response:
                    if response.status == 200:
                        data = await response.json()
                        return self._parse_news_results(data.get('items', []))
                    error_text = await response.text()
                    logging.error(f"네이버 뉴스 검색 실패: {response.status}, {error_text}")
                    return []
        except Exception as e:
            logging.error(f"네이버 뉴스 검색 중 예외 발생: {e}")
            return []

    def _parse_news_results(self, items: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
        """네이버 뉴스 검색 결과 파싱"""
        parsed_news: List[Dict[str, Any]] = []

        for item in items:
            title = self._remove_html_tags(item.get('title', ''))
            description = self._remove_html_tags(item.get('description', ''))
            normalized_pub_date = self._normalize_pub_date(item.get('pubDate'))

            news_data = {
                'title': title,
                'description': description,
                'pubDate': normalized_pub_date.isoformat(),
                'source_pub_date': item.get('pubDate', ''),
                'link': item.get('originallink', item.get('link', '')),
                'image_url': item.get('thumbnail', TEST_IMAGE_URL),
                'sentiment': 'positive'
            }
            parsed_news.append(news_data)

        return parsed_news

    def _remove_html_tags(self, text: str) -> str:
        import re
        clean = re.compile('<.*?>')
        return re.sub(clean, '', text).strip()

    def _normalize_pub_date(self, value: str) -> datetime:
        if not value:
            return datetime.min.replace(tzinfo=timezone.utc)

        try:
            parsed = parsedate_to_datetime(value)
            if parsed.tzinfo is None:
                parsed = parsed.replace(tzinfo=timezone.utc)
            return parsed.astimezone(timezone.utc)
        except Exception:
            logging.warning(f"pubDate 파싱 실패: {value}")
            return datetime.min.replace(tzinfo=timezone.utc)