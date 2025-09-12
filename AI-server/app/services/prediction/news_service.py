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
        게임 뉴스 ID로 4개 레벨 뉴스 조회
        
        Args:
            news_id: 게임 뉴스 식별자
            
        Returns:
            Dict: 4개 레벨 뉴스 데이터 (레벨1: 포괄적 → 레벨4: 회사명 상세)
        """
        try:
            # ChromaDB 게임 뉴스 컬렉션에서 조회 (1개 ID → 4개 레벨 뉴스)
            # 게임 뉴스 ID 패턴: news_id_level_1, news_id_level_2, news_id_level_3, news_id_level_4
            level_ids = [f"{news_id}_level_{level}" for level in range(1, 5)]
            results = self.game_collection.get(
                ids=level_ids,
                include=["documents", "metadatas"]
            )
            
            if not results["documents"] or len(results["documents"]) == 0:
                raise ValueError(f"게임 뉴스 ID {news_id}를 찾을 수 없습니다")
            
            # 4개 레벨 뉴스 데이터 파싱
            news_levels = self._parse_four_level_news(results)
            
            return {
                "news_id": news_id,
                "levels": news_levels,  # 4개 레벨 뉴스 리스트
                "total_levels": len(news_levels),
                "collection_type": "game_news"
            }
            
        except Exception as e:
            raise RuntimeError(f"게임 뉴스 조회 실패 (ID: {news_id}): {e}")
    
    def _parse_four_level_news(self, results: Dict) -> List[Dict[str, Any]]:
        """
        ChromaDB 결과를 4개 레벨 게임 뉴스로 변환
        
        Args:
            results: ChromaDB 쿼리 결과 (documents 4개, metadatas 4개)
            
        Returns:
            List[Dict]: 4개 레벨 뉴스 [레벨1(포괄적) → 레벨4(회사명 상세)]
        """
        documents = results.get("documents", [])
        metadatas = results.get("metadatas", [])
        
        # 4개 뉴스 레벨 데이터 구성
        news_levels = []
        for i in range(min(4, len(documents))):  # 최대 4개 레벨
            document = documents[i] if i < len(documents) else ""
            metadata = metadatas[i] if i < len(metadatas) else {}
            
            level_data = {
                "level": i + 1,  # 레벨 1~4
                "title": metadata.get("title", f"게임 뉴스 레벨 {i+1}"),
                "content": document,  # 뉴스 내용
                "sentiment": metadata.get("sentiment", "neutral"),  # 감정분석 결과
                "summary": metadata.get("summary", document[:200] + "..." if len(document) > 200 else document)  # 뉴스 요약
            }
            news_levels.append(level_data)
        
        # 4개 레벨이 없는 경우 경고 로그
        if len(news_levels) < 4:
            import logging
            logging.warning(f"게임 뉴스 ID에 4개 레벨이 없습니다. 실제 레벨 수: {len(news_levels)}")
        
        return news_levels