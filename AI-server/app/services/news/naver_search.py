import aiohttp
import asyncio
from typing import List, Dict, Any
from email.utils import parsedate_to_datetime
from datetime import datetime, timezone
from app.core.config import settings
import logging
import html
from app.services.sentiment.simple_sentiment_service import get_sentiment_service
from app.services.news.naver_image_search import get_image_search_service


class NaverNewsSearchService:
    """네이버 뉴스 검색 서비스"""

    def __init__(self):
        self.client_id = settings.NAVER_CLIENT_ID
        self.client_secret = settings.NAVER_CLIENT_SECRET
        self.search_url = settings.NAVER_SEARCH_URL
        self.sentiment_service = get_sentiment_service()
        self.image_search_service = get_image_search_service()

    async def search_news(self, company_name: str, max_results: int = 30) -> List[Dict[str, Any]]:
        """
        네이버 뉴스 검색 (다중 키워드 전략)

        Args:
            company_name: 검색할 기업명
            max_results: 최대 결과 수

        Returns:
            List[Dict]: 정규화된 기사 목록 (중복 제거 후 날짜순 정렬)
        """
        keyword_groups = ["주가", "리포트"]
        all_items = []

        headers = {
            'X-Naver-Client-Id': self.client_id,
            'X-Naver-Client-Secret': self.client_secret,
            'User-Agent': 'Mozilla/5.0'
        }

        for keyword in keyword_groups:
            params = {
                'query': f"{company_name} {keyword}",
                'display': min(max_results, 100),
                'start': 1,
                'sort': 'date'
            }

            try:
                items = await self._fetch_news(headers, params)
                all_items.extend(items)
            except Exception as e:
                logging.error(f"키워드 '{keyword}' 검색 실패: {e}")

        unique_items = self._deduplicate_by_url(all_items)
        sorted_items = sorted(unique_items, key=lambda x: x.get('pubDate', ''), reverse=True)
        return await self._parse_news_results(sorted_items[:max_results])

    async def _fetch_news(self, headers: Dict[str, str], params: Dict[str, Any]) -> List[Dict[str, Any]]:
        """
        네이버 뉴스 API 요청

        Args:
            headers: 요청 헤더
            params: 쿼리 파라미터

        Returns:
            List[Dict]: 원본 뉴스 아이템
        """
        async with aiohttp.ClientSession() as session:
            async with session.get(
                self.search_url,
                headers=headers,
                params=params
            ) as response:
                if response.status == 200:
                    data = await response.json()
                    return data.get('items', [])
                error_text = await response.text()
                logging.error(f"네이버 뉴스 검색 실패: {response.status}, {error_text}")
                return []

    def _deduplicate_by_url(self, items: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
        """
        URL 기준 중복 제거

        Args:
            items: 뉴스 아이템 리스트

        Returns:
            List[Dict]: 중복 제거된 뉴스 아이템
        """
        seen_urls = set()
        unique_items = []

        for item in items:
            url = item.get('originallink', item.get('link', ''))
            if url and url not in seen_urls:
                seen_urls.add(url)
                unique_items.append(item)

        return unique_items

    async def _parse_news_results(self, items: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
        """네이버 뉴스 검색 결과 파싱 (이미지 검색 포함)"""
        parsed_news: List[Dict[str, Any]] = []

        # 1단계: 기본 뉴스 데이터 파싱
        news_data_list = []
        for item in items:
            title = self._remove_html_tags(item.get('title', ''))
            description = self._remove_html_tags(item.get('description', ''))
            raw_pub_date = item.get('pubDate')
            normalized_pub_date = self._normalize_pub_date(raw_pub_date)

            news_data = {
                'title': title,
                'description': description,
                'pubDate': normalized_pub_date.isoformat(),
                'source_pub_date': item.get('pubDate', ''),
                'link': item.get('originallink', item.get('link', '')),
                'image_url': settings.TEST_IMAGE_URL,  # 기본값 설정
            }
            news_data_list.append(news_data)

        # 2단계: 감정 분석만 수행 (이미지 검색은 중복 제거 후 수행)
        sentiment_tasks = [
            asyncio.to_thread(
                self.sentiment_service.analyze_news_content,
                news['title'],
                news['description']
            )
            for news in news_data_list
        ]

        # 감정 분석 비동기 실행
        sentiment_results = await asyncio.gather(*sentiment_tasks, return_exceptions=True)

        # 3단계: 감정 분석 결과 병합
        for i, news_data in enumerate(news_data_list):
            # 감정 분석 결과 설정
            sentiment = sentiment_results[i]
            if not isinstance(sentiment, Exception):
                news_data['sentiment'] = sentiment
            else:
                news_data['sentiment'] = 'positive'  # 기본값

            parsed_news.append(news_data)

        return parsed_news

    def _remove_html_tags(self, text: str) -> str:
        import re
        clean = re.compile('<.*?>')
        stripped = re.sub(clean, '', text)
        return html.unescape(stripped).strip()

    def _normalize_pub_date(self, value: str) -> datetime:
        if not value:
            logging.error("Empty pubDate value received - this should not happen")
            return datetime.min.replace(tzinfo=timezone.utc)

        cleaned = value.strip()
        logging.debug(f"Parsing pubDate: Original='{value}', Cleaned='{cleaned}'")

        # ISO 형식 처리 (Z suffix)
        iso_candidate = cleaned
        if cleaned.endswith('Z'):
            iso_candidate = cleaned[:-1] + '+00:00'

        # 1차 시도: ISO 형식
        try:
            parsed = datetime.fromisoformat(iso_candidate)
            logging.debug(f"ISO format parsing successful: {parsed.isoformat()}")
        except ValueError as iso_error:
            # 2차 시도: RFC2822 형식 (네이버 API 표준)
            try:
                parsed = parsedate_to_datetime(value)  # 원본 값 사용
                logging.debug(f"RFC2822 format parsing successful: {parsed.isoformat()}")
            except Exception as rfc_error:
                logging.error("CRITICAL: ALL PARSING FAILED")
                logging.error(f"  Original: '{value}'")
                logging.error(f"  ISO candidate: '{iso_candidate}'")
                logging.error(f"  ISO error: {iso_error}")
                logging.error(f"  RFC error: {rfc_error}")
                logging.error("  RETURNING datetime.min - THIS CAUSES 0001-01-01")
                return datetime.min.replace(tzinfo=timezone.utc)

        # 타임존 정규화
        if parsed.tzinfo is None:
            parsed = parsed.replace(tzinfo=timezone.utc)
        result = parsed.astimezone(timezone.utc)
        logging.debug(f"Final normalized pubDate: {result.isoformat()}")
        return result
