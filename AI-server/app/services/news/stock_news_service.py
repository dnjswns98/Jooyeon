import chromadb
import time
import hashlib
import asyncio
from typing import List, Dict, Any, Optional
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from app.core.config import settings
import logging


class StockNewsService:
    """ChromaDB stock_news 컬렉션 관리 서비스"""

    def __init__(self):
        self.settings = settings
        self.client = None
        self.stock_news_collection = None
        self._connect_with_retry()

    def _connect_with_retry(self, max_retries: int = 5, retry_delay: float = 2.0):
        """ChromaDB 연결 초기화 (재시도 포함)"""
        for attempt in range(max_retries):
            try:
                headers = {}
                auth_token = self.settings.CHROMA_SERVER_AUTHN_CREDENTIALS
                if auth_token:
                    header_name = self.settings.CHROMA_AUTH_TOKEN_TRANSPORT_HEADER.replace('_', '-')
                    headers[header_name] = auth_token

                self.client = chromadb.HttpClient(
                    host=self.settings.CHROMA_HOST,
                    port=self.settings.CHROMA_PORT,
                    headers=headers or None,
                    settings=chromadb.config.Settings(
                        chroma_api_impl="chromadb.api.fastapi.FastAPI",
                        chroma_server_http_port=self.settings.CHROMA_PORT
                    )
                )

                try:
                    self.stock_news_collection = self.client.get_collection(
                        name=self.settings.CHROMA_STOCK_NEWS_COLLECTION
                    )
                except Exception:
                    logging.warning("stock_news 컬렉션이 없어 새로 생성합니다.")
                    self.stock_news_collection = self.client.create_collection(
                        name=self.settings.CHROMA_STOCK_NEWS_COLLECTION
                    )

                logging.info("ChromaDB stock_news 컬렉션 연결 성공")
                return

            except Exception as e:
                logging.warning(f"ChromaDB 연결 시도 {attempt + 1}/{max_retries} 실패: {e}")
                if attempt < max_retries - 1:
                    time.sleep(retry_delay)
                else:
                    raise RuntimeError(f"ChromaDB stock_news 컬렉션 연결 실패: {e}")

    def news_exists(self, company_name: str, link: str, title: str, pub_date: str) -> bool:
        """해당 회사 기사 존재 여부 확인"""
        news_id = self._build_news_id(company_name, link, title, pub_date)
        return self._news_exists(news_id)

    def get_latest_news(self, company_name: str, limit: int = 20) -> List[Dict[str, Any]]:
        """회사별 최신 뉴스 조회"""
        try:
            # 먼저 모든 뉴스를 가져옵니다 (limit 없이).
            results = self.stock_news_collection.get(
                where={"company_name": company_name},
                include=["documents", "metadatas"]
            )
            news_items = self._parse_get_results(results)
            
            # 모든 뉴스를 날짜순으로 정렬합니다.
            news_items.sort(
                key=lambda x: self._parse_pub_date(x.get("pubDate")),
                reverse=True
            )
            
            # 정렬된 결과에서 상위 limit 개수만큼 반환합니다.
            return news_items[:limit]
        except Exception as e:
            logging.error(f"ChromaDB 최신 뉴스 조회 실패 (기업: {company_name}): {e}")
            return []

    def save_unique_news(self, company_name: str, news_list: List[Dict[str, Any]]) -> int:
        """중복을 제거하며 뉴스 저장 (기존 메소드, 호환성 유지)"""
        return asyncio.run(self.save_unique_news_with_images(company_name, news_list))

    async def save_unique_news_with_images(self, company_name: str, news_list: List[Dict[str, Any]]) -> int:
        """중복 제거 후 이미지 검색하여 저장 (최적화된 버전)"""
        if not news_list:
            return 0

        # 1단계: 중복 검사 및 신규 뉴스 필터링
        new_news_items = []
        for news in news_list:
            normalized_pub_date = self._parse_pub_date(news.get("pubDate"))
            news_id = self._build_news_id(
                company_name=company_name,
                link=news.get("link", ""),
                title=news.get("title", ""),
                pub_date=normalized_pub_date.isoformat()
            )

            if not self._news_exists(news_id):
                news['_internal_id'] = news_id
                news['_normalized_pub_date'] = normalized_pub_date
                new_news_items.append(news)
            else:
                # 기존 뉴스는 메타데이터만 업데이트
                try:
                    document = f"{news['title']} {news['description']}"
                    metadata = {
                        "company_name": company_name,
                        "title": news["title"],
                        "description": news["description"],
                        "pubDate": normalized_pub_date.isoformat(),
                        "sentiment": news.get("sentiment", "positive"),
                        "link": news.get("link", ""),
                        "image_url": news.get("image_url", settings.TEST_IMAGE_URL),
                        "source_pub_date": news.get("source_pub_date", ""),
                        "created_at": time.time()
                    }
                    self.stock_news_collection.update(
                        ids=[news_id],
                        metadatas=[metadata],
                        documents=[document]
                    )
                except Exception as update_error:
                    logging.warning(f"Failed to update existing news metadata: {update_error}")

        if not new_news_items:
            logging.info(f"모든 뉴스가 중복됨. 새로운 뉴스 없음 ({company_name})")
            return 0

        # 2단계: 신규 뉴스에 대해서만 이미지 검색
        logging.info(f"신규 뉴스 {len(new_news_items)}개에 대해 이미지 검색 시작 ({company_name})")

        image_search_tasks = [
            self._search_single_image(news['title'])
            for news in new_news_items
        ]

        image_results = await asyncio.gather(*image_search_tasks, return_exceptions=True)

        # 3단계: 메타데이터 구성 및 저장
        documents: List[str] = []
        metadatas: List[Dict[str, Any]] = []
        ids: List[str] = []

        for i, news in enumerate(new_news_items):
            # 이미지 URL 설정
            image_url = settings.TEST_IMAGE_URL  # 기본값
            if i < len(image_results) and isinstance(image_results[i], str) and image_results[i]:
                image_url = image_results[i]

            document = f"{news['title']} {news['description']}"
            metadata = {
                "company_name": company_name,
                "title": news["title"],
                "description": news["description"],
                "pubDate": news['_normalized_pub_date'].isoformat(),
                "sentiment": news.get("sentiment", "positive"),
                "link": news.get("link", ""),
                "image_url": image_url,  # 검색된 또는 기본 이미지 URL
                "source_pub_date": news.get("source_pub_date", ""),
                "created_at": time.time()
            }

            documents.append(document)
            metadatas.append(metadata)
            ids.append(news['_internal_id'])

        # 4단계: ChromaDB 저장
        self.stock_news_collection.add(
            documents=documents,
            metadatas=metadatas,
            ids=ids
        )

        logging.info(f"신규 뉴스 {len(new_news_items)}개 저장 완료 (이미지 검색 포함)")
        return len(new_news_items)

    async def _search_single_image(self, title: str) -> Optional[str]:
        """단일 뉴스 제목에 대한 이미지 검색"""
        try:
            from app.services.news.naver_image_search import get_image_search_service
            image_service = get_image_search_service()
            return await image_service.search_news_image(title)
        except Exception as e:
            logging.warning(f"이미지 검색 실패: {title[:30]}... - {e}")
            return None

    def total_news_count(self) -> int:
        try:
            return self.stock_news_collection.count()
        except Exception as e:
            logging.error(f"ChromaDB 문서 수 조회 실패: {e}")
            return 0

    def _build_news_id(self, company_name: str, link: str, title: str, pub_date: str) -> str:
        normalized_pub = self._parse_pub_date(pub_date).isoformat()
        dedupe_source = link or f"{title}:{normalized_pub}"
        return hashlib.sha256(f"{company_name}:{dedupe_source}".encode("utf-8")).hexdigest()

    def _news_exists(self, news_id: str) -> bool:
        try:
            existing = self.stock_news_collection.get(ids=[news_id])
            return bool(existing and existing.get("ids"))
        except Exception:
            return False

    def _parse_get_results(self, results: Dict[str, Any]) -> List[Dict[str, Any]]:
        news_items: List[Dict[str, Any]] = []
        documents = results.get("documents", [])
        metadatas = results.get("metadatas", [])

        for doc, metadata in zip(documents, metadatas):
            news_items.append({
                "title": metadata.get("title", ""),
                "description": metadata.get("description", ""),
                "pubDate": metadata.get("pubDate", ""),
                "sentiment": metadata.get("sentiment", "positive"),
                "link": metadata.get("link", ""),
                "image_url": metadata.get("image_url", settings.TEST_IMAGE_URL),
                "source_pub_date": metadata.get("source_pub_date", ""),
                "created_at": metadata.get("created_at", 0)
            })

        return news_items

    def _parse_pub_date(self, value: Any) -> datetime:
        if isinstance(value, datetime):
            logging.debug(f"StockNews: datetime object received: {value}")
            parsed = value
        elif isinstance(value, str) and value:
            cleaned = value.strip()
            logging.debug(f"StockNews parsing: Original='{value}', Cleaned='{cleaned}'")

            # ISO 형식 처리
            iso_candidate = cleaned
            if cleaned.endswith('Z'):
                iso_candidate = cleaned[:-1] + '+00:00'

            try:
                parsed = datetime.fromisoformat(iso_candidate)
                logging.debug(f"StockNews ISO parsing successful: {parsed.isoformat()}")
            except ValueError:
                try:
                    parsed = parsedate_to_datetime(value)  # 원본 값 사용
                    logging.debug(f"StockNews RFC2822 parsing successful: {parsed.isoformat()}")
                except Exception as e:
                    logging.error(f"StockNews CRITICAL: PARSING FAILED")
                    logging.error(f"  Original: '{value}' | ISO candidate: '{iso_candidate}'")
                    logging.error(f"  Error: {e}")
                    parsed = datetime.min.replace(tzinfo=timezone.utc)
        elif value:
            logging.debug(f"StockNews: Non-string value type {type(value)}: {value}")
            try:
                parsed = parsedate_to_datetime(str(value))
                logging.debug(f"StockNews str conversion successful: {parsed.isoformat()}")
            except Exception as e:
                logging.error(f"StockNews: str conversion failed: {e}")
                parsed = datetime.min.replace(tzinfo=timezone.utc)
        else:
            logging.debug(f"StockNews: Empty value, using datetime.min")
            parsed = datetime.min.replace(tzinfo=timezone.utc)

        if parsed.tzinfo is None:
            parsed = parsed.replace(tzinfo=timezone.utc)
        result = parsed.astimezone(timezone.utc)
        logging.debug(f"StockNews final result: {result.isoformat()}")
        return result