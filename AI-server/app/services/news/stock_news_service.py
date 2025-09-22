import chromadb
import time
import hashlib
from typing import List, Dict, Any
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
            results = self.stock_news_collection.get(
                where={"company_name": company_name},
                limit=limit,
                include=["documents", "metadatas"]
            )
            news_items = self._parse_get_results(results)
            news_items.sort(
                key=lambda x: self._parse_pub_date(x.get("pubDate")),
                reverse=True
            )
            return news_items[:limit]
        except Exception as e:
            logging.error(f"ChromaDB 최신 뉴스 조회 실패 (기업: {company_name}): {e}")
            return []

    def save_unique_news(self, company_name: str, news_list: List[Dict[str, Any]]) -> int:
        """중복을 제거하며 뉴스 저장"""
        if not news_list:
            return 0

        documents: List[str] = []
        metadatas: List[Dict[str, Any]] = []
        ids: List[str] = []

        for news in news_list:
            normalized_pub_date = self._parse_pub_date(news.get("pubDate"))
            news_id = self._build_news_id(
                company_name=company_name,
                link=news.get("link", ""),
                title=news.get("title", ""),
                pub_date=normalized_pub_date.isoformat()
            )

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

            if self._news_exists(news_id):
                try:
                    self.stock_news_collection.update(
                        ids=[news_id],
                        metadatas=[metadata],
                        documents=[document]
                    )
                except Exception as update_error:
                    logging.warning(f"Failed to update existing news metadata: {update_error}")
                continue

            documents.append(document)
            metadatas.append(metadata)
            ids.append(news_id)

        if not ids:
            return 0

        self.stock_news_collection.add(
            documents=documents,
            metadatas=metadatas,
            ids=ids
        )
        return len(ids)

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