# app/services/news/naver_image_search.py
import aiohttp
import asyncio
from typing import Optional, List, Dict, Any
from app.core.config import settings
import logging
from dataclasses import dataclass


@dataclass
class ImageSearchResult:
    thumbnail_url: str
    original_url: str
    width: int
    height: int
    title: str


class NaverImageSearchService:
    """네이버 이미지 검색 서비스"""

    def __init__(self):
        self.client_id = settings.NAVER_CLIENT_ID2
        self.client_secret = settings.NAVER_CLIENT_SECRET2
        self.image_search_url = "https://openapi.naver.com/v1/search/image"
        self.semaphore = asyncio.Semaphore(2)  # 동시 요청 수 제한

    async def search_news_image(
        self,
        news_title: str,
        max_results: int = 3,
        filter_size: str = "medium"
    ) -> Optional[str]:
        """
        뉴스 제목으로 관련 이미지 검색

        Args:
            news_title: 검색할 뉴스 제목
            max_results: 검색 결과 수 (기본 3개)
            filter_size: 이미지 크기 필터 (small, medium, large)

        Returns:
            최적 이미지 URL 또는 None
        """
        async with self.semaphore:  # 동시 요청 수 제한
            try:
                # 429 에러 방지를 위한 지연
                await asyncio.sleep(0.15)  # 100ms 지연

                # 뉴스 타이틀을 그대로 사용 (HTML 태그만 제거)
                clean_title = self._clean_html_tags(news_title)

                headers = {
                    'X-Naver-Client-Id': self.client_id,
                    'X-Naver-Client-Secret': self.client_secret,
                    'User-Agent': 'Mozilla/5.0 (compatible; StockNewsBot/1.0)'
                }

                params = {
                    'query': clean_title,
                    'display': max_results,
                    'start': 1,
                    'sort': 'sim',  # 정확도순
                    'filter': filter_size
                }

                async with aiohttp.ClientSession(
                    timeout=aiohttp.ClientTimeout(total=5.0)
                ) as session:
                    async with session.get(
                        self.image_search_url,
                        headers=headers,
                        params=params
                    ) as response:
                        if response.status == 200:
                            data = await response.json()
                            return self._select_best_image(data.get('items', []))

                        logging.warning(
                            f"이미지 검색 실패 (status: {response.status}): {news_title[:50]}"
                        )
                        return None

            except asyncio.TimeoutError:
                logging.warning(f"이미지 검색 타임아웃: {news_title[:50]}")
                return None
            except Exception as e:
                logging.error(f"이미지 검색 예외: {e} - {news_title[:50]}")
                return None

    def _clean_html_tags(self, title: str) -> str:
        """HTML 태그만 제거하고 타이틀 그대로 사용"""
        import re
        import html

        # HTML 태그 제거
        clean_title = re.sub(r'<[^>]+>', '', title)

        # HTML 엔티티 디코딩 (&lt; &gt; &amp; 등)
        clean_title = html.unescape(clean_title)

        # 앞뒤 공백만 제거
        return clean_title.strip()

    def _to_int(self, value: Any, default: int = 0) -> int:
        """안전한 정수 변환 헬퍼 메서드"""
        try:
            return int(value) if value else default
        except (TypeError, ValueError):
            return default

    def _select_best_image(self, items: List[Dict[str, Any]]) -> Optional[str]:
        """최적 이미지 선택 로직"""
        if not items:
            return None

        for item in items:
            thumbnail_url = item.get('thumbnail', '')
            width = self._to_int(item.get('sizewidth'))
            height = self._to_int(item.get('sizeheight'))

            # 이미지 품질 검증
            if (thumbnail_url and
                    width >= 200 and height >= 150 and  # 최소 크기
                    width <= 2000 and height <= 2000):  # 최대 크기 (로딩 속도)
                return thumbnail_url

        # 조건을 만족하는 이미지가 없으면 첫 번째 이미지 반환
        return items[0].get('thumbnail') if items else None


# 싱글톤 인스턴스
_image_search_service = None


def get_image_search_service() -> NaverImageSearchService:
    global _image_search_service
    if _image_search_service is None:
        _image_search_service = NaverImageSearchService()
    return _image_search_service
