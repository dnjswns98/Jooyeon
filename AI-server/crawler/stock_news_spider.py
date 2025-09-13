import scrapy
from scrapy_redis.spiders import RedisSpider
from datetime import datetime, timedelta
import asyncio
from concurrent.futures import ThreadPoolExecutor

class StockNewsSpider(RedisSpider):
    """고성능 분산 주식 뉴스 크롤러"""

    name = 'stock_news'
    redis_key = 'stock_news:start_urls'

    # 성능 최적화 설정
    custom_settings = {
        'CONCURRENT_REQUESTS': 32,           # 동시 요청 수
        'CONCURRENT_REQUESTS_PER_DOMAIN': 8, # 도메인당 동시 요청
        'DOWNLOAD_DELAY': 0.1,               # 요청 간격 (100ms)
        'RANDOMIZE_DOWNLOAD_DELAY': 0.5,     # 지연 시간 랜덤화
        'AUTOTHROTTLE_ENABLED': True,        # 자동 스로틀링
        'AUTOTHROTTLE_START_DELAY': 0.1,
        'AUTOTHROTTLE_MAX_DELAY': 3.0,
        'AUTOTHROTTLE_TARGET_CONCURRENCY': 8.0,
        'COMPRESSION_ENABLED': True,         # gzip 압축
        'DNSCACHE_ENABLED': True,           # DNS 캐싱
        'HTTPCACHE_ENABLED': True,          # HTTP 캐싱
    }

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.executor = ThreadPoolExecutor(max_workers=4)

    async def parse(self, response):
        """뉴스 페이지 파싱 (selectolax 사용)"""
        from selectolax.parser import HTMLParser

        tree = HTMLParser(response.text)

        # 빠른 CSS 선택자로 뉴스 추출
        news_items = tree.css('div.news_item')

        for item in news_items:
            title = item.css_first('.title').text()
            content = item.css_first('.content').text()
            url = item.css_first('a').attributes.get('href')

            yield {
                'title': title,
                'content': content,
                'url': response.urljoin(url),
                'source': response.url,
                'crawled_at': datetime.now().isoformat(),
                'priority': self.calculate_priority(title, content)
            }

    def calculate_priority(self, title: str, content: str) -> int:
        """뉴스 우선순위 계산 (실시간 처리용)"""
        # 주요 키워드 가중치
        high_priority_keywords = ['실적', '공시', '인수', '분할']
        medium_priority_keywords = ['전망', '분석', '예상']

        priority = 0
        text = f"{title} {content}".lower()

        for keyword in high_priority_keywords:
            if keyword in text:
                priority += 10

        for keyword in medium_priority_keywords:
            if keyword in text:
                priority += 5

        return min(priority, 100) 