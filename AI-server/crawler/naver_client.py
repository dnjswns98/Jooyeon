import httpx
import asyncio
from typing import List, Dict, AsyncGenerator
import structlog
from datetime import datetime, timedelta

logger = structlog.get_logger()

class ModernNaverClient:
    """HTTP/2 지원 고속 네이버 뉴스 클라이언트"""

    def __init__(self, client_id: str, client_secret: str):
        self.client_id = client_id
        self.client_secret = client_secret

        # HTTP/2 지원 클라이언트 설정
        self.client = httpx.AsyncClient(
            http2=True,                    # HTTP/2 활성화
            limits=httpx.Limits(
                max_keepalive_connections=20,
                max_connections=100,
                keepalive_expiry=30.0
            ),
            timeout=httpx.Timeout(10.0)
        )

    async def stream_search_results(
        self,
        keywords: List[str]
    ) -> AsyncGenerator[Dict, None]:
        """스트리밍 방식으로 뉴스 수집"""

        # 세마포어로 동시 요청 제한
        semaphore = asyncio.Semaphore(8)

        async def fetch_keyword_news(keyword: str):
            async with semaphore:
                try:
                    headers = {
                        "X-Naver-Client-Id": self.client_id,
                        "X-Naver-Client-Secret": self.client_secret,
                        "Accept-Encoding": "gzip, deflate, br",
                        "Connection": "keep-alive"
                    }

                    params = {
                        "query": keyword,
                        "display": 100,  # 최대 개수
                        "sort": "date",
                        "start": 1
                    }

                    response = await self.client.get(
                        "https://openapi.naver.com/v1/search/news.json",
                        headers=headers,
                        params=params
                    )

                    if response.status_code == 200:
                        data = response.json()
                        return keyword, data.get('items', [])
                    else:
                        logger.warning("API 호출 실패", keyword=keyword, status=response.status_code)
                        return keyword, []

                except Exception as e:
                    logger.error("뉴스 수집 오류", keyword=keyword, error=str(e))
                    return keyword, []

        # 모든 키워드 동시 처리
        tasks = [fetch_keyword_news(kw) for kw in keywords]
        results = await asyncio.gather(*tasks, return_exceptions=True)

        for keyword, items in results:
            if isinstance(items, Exception):
                continue

            for item in items:
                # 실시간 필터링 (2시간 이내)
                pub_date = datetime.strptime(
                    item['pubDate'],
                    "%a, %d %b %Y %H:%M:%S %z"
                )

                if datetime.now(pub_date.tzinfo) - pub_date < timedelta(hours=2):
                    yield {
                        'keyword': keyword,
                        'title': item['title'],
                        'content': item['description'],
                        'url': item.get('originallink', item['link']),
                        'published_at': pub_date.isoformat(),
                        'source': 'naver_news'
                    }

    async def close(self):
        """리소스 정리"""
        await self.client.aclose()