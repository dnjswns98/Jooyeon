import chromadb
import time
from typing import List, Dict, Any
from app.core.config import settings

class NewsService:
    """ChromaDB에서 게임 뉴스 데이터 조회 서비스"""
    
    def __init__(self):
        self.settings = settings
        self.client = None
        self.game_collection = None
        self._connect_with_retry()
    
    def _connect_with_retry(self, max_retries: int = 5, retry_delay: float = 2.0):
        """ChromaDB 연결 초기화 (재시도 로직 포함)"""
        import logging
        
        for attempt in range(max_retries):
            try:
                # 🔒 토큰 인증 헤더 설정
                headers = {}
                auth_token = self.settings.CHROMA_SERVER_AUTHN_CREDENTIALS
                if auth_token:
                    header_name = self.settings.CHROMA_AUTH_TOKEN_TRANSPORT_HEADER
                    # 언더스코어를 하이픈으로 변경
                    header_name = header_name.replace('_', '-')
                    headers[header_name] = auth_token
                
                self.client = chromadb.HttpClient(
                    host=self.settings.CHROMA_HOST,
                    port=self.settings.CHROMA_PORT,
                    headers=headers if headers else None,  # 🔒 토큰 헤더 추가
                    settings=chromadb.config.Settings(
                        chroma_api_impl="chromadb.api.fastapi.FastAPI",
                        chroma_server_http_port=self.settings.CHROMA_PORT
                    )
                )
                
                # 컬렉션 조회 시도 (연결 테스트)
                try:
                    self.game_collection = self.client.get_collection(
                        name=self.settings.CHROMA_GAME_NEWS_COLLECTION
                    )
                except Exception as collection_error:
                    # 컬렉션이 없으면 생성 시도
                    logging.warning(f"컬렉션이 없어 생성 시도: {collection_error}")
                    self.game_collection = self.client.create_collection(
                        name=self.settings.CHROMA_GAME_NEWS_COLLECTION
                    )
                
                logging.info("ChromaDB 게임 뉴스 컬렉션 연결 성공")
                return
                
            except Exception as e:
                logging.warning(f"ChromaDB 연결 시도 {attempt + 1}/{max_retries} 실패: {e}")
                
                if attempt < max_retries - 1:
                    time.sleep(retry_delay)
                else:
                    raise RuntimeError(f"ChromaDB 게임 뉴스 컬렉션 연결 실패 (최대 {max_retries}회 재시도): {e}")
    
    async def get_news_by_id(self, news_id: int) -> Dict[str, Any]:
        """
        Group ID로 4개의 뉴스를 조회
        
        Args:
            news_id: 뉴스 그룹 식별자 (group_id)
            
        Returns:
            Dict: 4개 뉴스 데이터
        """
        try:
            # ChromaDB에서 group_id로 4개 뉴스 조회
            results = self.game_collection.query(
                query_texts=["*"],  # Query for all documents
                where={"group_id": news_id},
                n_results=4,
                include=["documents", "metadatas"]
            )
            
            if not results["documents"] or len(results["documents"][0]) == 0:
                raise ValueError(f"뉴스 그룹 ID {news_id}를 찾을 수 없습니다")
            
            # 뉴스 데이터 파싱
            news_items = self._parse_news_results(results)
            
            return {
                "group_id": news_id,
                "news": news_items,
                "total_news": len(news_items),
                "collection_type": "game_news"
            }
            
        except Exception as e:
            raise RuntimeError(f"뉴스 조회 실패 (Group ID: {news_id}): {e}")
    
    def _parse_news_results(self, results: Dict) -> List[Dict[str, Any]]:
        """
        ChromaDB 쿼리 결과를 뉴스 리스트로 변환 (game_data.txt 구조에 맞게 수정)

        Args:
            results: ChromaDB 쿼리 결과

        Returns:
            List[Dict]: 뉴스 리스트
        """
        news_items = []
        # The result from query is a list of lists
        ids = results.get("ids", [[]])[0]
        documents = results.get("documents", [[]])[0]
        metadatas = results.get("metadatas", [[]])[0]

        for i in range(len(ids)):
            doc = documents[i]
            meta = metadatas[i]

            item_data = {
                "id": ids[i],
                "news_id": meta.get("news_id", ""),
                "title": meta.get("title", ""),
                "content": doc,  # game_data.txt의 content 필드
                "document": doc,  # 기존 호환성 유지
                "review": meta.get("review", ""),  # game_data.txt의 review 필드
                "summary": meta.get("review", ""),  # llm_adjustment.py 호환성을 위해 review를 summary로도 제공
                "status": meta.get("status", ""),  # positive/negative/neutral
                "group_id": meta.get("group_id", 0),
                "price": meta.get("price", 0),
                "sector": meta.get("sector", ""),  # game_data.txt의 새로운 sector 필드
                # 기존 필드들 (빈 값으로 유지하여 호환성 보장)
                "company": meta.get("company", ""),
            }
            news_items.append(item_data)

        return news_items