"""
Glossary Service - ChromaDB glossary 컬렉션 조회 서비스
"""

import chromadb
from typing import List, Dict, Any, Optional
from loguru import logger
from app.core.config import settings

class GlossaryService:
    """ChromaDB glossary 컬렉션 조회 서비스"""

    def __init__(self):
        self.client = None
        self.glossary_collection = None
        self._connect_with_retry()

    def _connect_with_retry(self, max_retries: int = 5, retry_delay: float = 2.0):
        """ChromaDB 연결 초기화 (재시도 포함)"""
        import time

        for attempt in range(max_retries):
            try:
                # 기존 패턴과 동일한 인증 설정
                headers = {}
                auth_token = settings.CHROMA_SERVER_AUTHN_CREDENTIALS
                if auth_token:
                    header_name = settings.CHROMA_AUTH_TOKEN_TRANSPORT_HEADER.replace('_', '-')
                    headers[header_name] = auth_token

                self.client = chromadb.HttpClient(
                    host=settings.CHROMA_HOST,
                    port=settings.CHROMA_PORT,
                    headers=headers or None,
                    settings=chromadb.config.Settings(
                        chroma_api_impl="chromadb.api.fastapi.FastAPI",
                        chroma_server_http_port=settings.CHROMA_PORT
                    )
                )

                # glossary 컬렉션 조회
                try:
                    self.glossary_collection = self.client.get_collection(name="glossary")
                    logger.info("ChromaDB glossary 컬렉션 연결 성공")
                    return
                except Exception as collection_error:
                    logger.error(f"glossary 컬렉션을 찾을 수 없습니다: {collection_error}")
                    raise

            except Exception as e:
                logger.warning(f"ChromaDB 연결 시도 {attempt + 1}/{max_retries} 실패: {e}")
                if attempt < max_retries - 1:
                    time.sleep(retry_delay)
                else:
                    raise RuntimeError(f"ChromaDB glossary 컬렉션 연결 실패: {e}")

    def search_term(self, query: str, limit: int = 5) -> List[Dict[str, Any]]:
        """
        용어 검색 (벡터 유사도 기반)

        Args:
            query: 검색할 용어
            limit: 반환할 최대 결과 수

        Returns:
            List[Dict]: 검색 결과
        """
        try:
            results = self.glossary_collection.query(
                query_texts=[query],
                n_results=limit,
                include=["documents", "metadatas", "distances"]
            )

            terms = []
            documents = results.get("documents", [[]])[0]
            metadatas = results.get("metadatas", [[]])[0]
            distances = results.get("distances", [[]])[0]

            for doc, meta, distance in zip(documents, metadatas, distances):
                terms.append({
                    "term": doc,
                    "description": meta.get("description", ""),
                    "similarity": 1.0 - distance  # 거리를 유사도로 변환
                })

            return terms

        except Exception as e:
            logger.error(f"용어 검색 실패 (query: {query}): {e}")
            return []

    def get_term_by_exact_match(self, term: str) -> Optional[Dict[str, Any]]:
        """
        정확한 용어명으로 검색

        Args:
            term: 정확한 용어명

        Returns:
            Dict: 용어 정보 또는 None
        """
        try:
            # 벡터 검색으로 정확한 매칭 찾기
            results = self.glossary_collection.query(
                query_texts=[term],
                n_results=10,
                include=["documents", "metadatas", "distances"]
            )

            documents = results.get("documents", [[]])[0]
            metadatas = results.get("metadatas", [[]])[0]
            distances = results.get("distances", [[]])[0]

            # 정확히 일치하는 용어 찾기
            for doc, meta, distance in zip(documents, metadatas, distances):
                if doc.strip().lower() == term.strip().lower():
                    return {
                        "term": doc,
                        "description": meta.get("description", ""),
                        "similarity": 1.0 - distance
                    }

            return None

        except Exception as e:
            logger.error(f"정확 매칭 검색 실패 (term: {term}): {e}")
            return None

    def get_random_terms(self, limit: int = 10) -> List[Dict[str, Any]]:
        """
        랜덤 용어 조회

        Args:
            limit: 반환할 용어 수

        Returns:
            List[Dict]: 랜덤 용어 목록
        """
        try:
            results = self.glossary_collection.get(
                limit=limit,
                include=["documents", "metadatas"]
            )

            terms = []
            documents = results.get("documents", [])
            metadatas = results.get("metadatas", [])

            for doc, meta in zip(documents, metadatas):
                terms.append({
                    "term": doc,
                    "description": meta.get("description", "")
                })

            return terms

        except Exception as e:
            logger.error(f"랜덤 용어 조회 실패: {e}")
            return []


    def get_collection_stats(self) -> Dict[str, Any]:
        """컬렉션 통계 정보"""
        try:
            total_count = self.glossary_collection.count()

            return {
                "total_terms": total_count,
                "collection_name": "glossary"
            }

        except Exception as e:
            logger.error(f"통계 조회 실패: {e}")
            return {}