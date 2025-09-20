from langchain_core.tools import tool
from langchain.schema import Document
from typing import Dict, Any, List, Optional
from pydantic import BaseModel, Field
import asyncio
from loguru import logger

from app.services.chatbot.glossary_service import GlossaryService
from app.core.config import settings

class GlossaryQueryInput(BaseModel):
    """용어 검색 입력 모델"""
    query: str = Field(..., description="검색할 금융/주식 용어")
    max_results: int = Field(default=3, description="최대 검색 결과 수")

class GlossaryRetriever:
    """ChromaDB glossary collection 기반 검색기"""

    def __init__(self):
        self.glossary_service = GlossaryService()

    async def retrieve_documents(self, query: str, max_results: int = 3) -> List[Document]:
        """
        용어 검색하여 LangChain Document 형태로 반환

        Args:
            query: 검색 쿼리
            max_results: 최대 결과 수

        Returns:
            List[Document]: 검색된 용어 문서들
        """
        try:
            # ChromaDB 벡터 검색 실행
            loop = asyncio.get_event_loop()
            search_results = await loop.run_in_executor(
                None,
                self.glossary_service.search_term,
                query,
                max_results
            )

            # LangChain Document 형태로 변환
            documents = []
            for result in search_results:
                doc = Document(
                    page_content=f"용어: {result['term']}\n설명: {result['description']}",
                    metadata={
                        "term": result['term'],
                        "similarity": result['similarity'],
                        "source": "glossary_collection"
                    }
                )
                documents.append(doc)

            logger.info(f"Glossary 검색 완료: {len(documents)}개 결과 (query: {query})")
            return documents

        except Exception as e:
            logger.error(f"Glossary 검색 실패: {e}")
            return []

@tool("glossary_search", args_schema=GlossaryQueryInput, response_format="content_and_artifact")
async def search_glossary_terms(query: str, max_results: int = 3) -> tuple[str, List[Document]]:
    """
    금융/주식 용어를 glossary collection에서 검색합니다.

    Args:
        query: 검색할 용어
        max_results: 최대 검색 결과 수

    Returns:
        tuple: (검색 결과 텍스트, Document 리스트)
    """
    retriever = GlossaryRetriever()
    documents = await retriever.retrieve_documents(query, max_results)

    if not documents:
        return f"'{query}' 관련 용어를 찾을 수 없습니다.", []

    # 검색 결과를 텍스트로 포맷팅
    result_text = f"'{query}' 검색 결과:\n\n"
    for i, doc in enumerate(documents, 1):
        similarity = doc.metadata.get('similarity', 0)
        result_text += f"{i}. {doc.page_content}\n"
        result_text += f"   (유사도: {similarity:.2f})\n\n"

    return result_text.strip(), documents