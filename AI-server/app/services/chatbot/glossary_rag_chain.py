from langchain_openai import ChatOpenAI
from langchain_core.prompts import ChatPromptTemplate, MessagesPlaceholder
from langchain_core.runnables import RunnablePassthrough, RunnableLambda, RunnableParallel
from langchain_core.output_parsers import StrOutputParser
from langchain.schema import Document
from typing import Dict, Any, List
import asyncio
from loguru import logger

from app.core.config import settings
from app.services.chatbot.glossary_rag_tool import GlossaryRetriever

class GlossaryRAGChain:
    """Glossary collection 기반 RAG 체인"""

    def __init__(self):
        # OpenAI 클라이언트 초기화 (GMS 설정 사용)
        self.llm = ChatOpenAI(
            api_key=settings.GMS_API_KEY,
            base_url=settings.GMS_CLAUDE_URL,
            model_name=settings.CLAUDE_MODEL,
            default_headers={
                "x-api-key": settings.GMS_API_KEY
            }
        )

        self.retriever = GlossaryRetriever()

        # RAG 프롬프트 템플릿
        self.prompt = ChatPromptTemplate.from_messages([
            ("system", """당신은 금융/주식 용어 전문가입니다.
            사용자의 질문에 대해 검색된 용어 정보를 바탕으로 정확하고 이해하기 쉬운 설명을 제공하세요.

            검색된 용어 정보:
            {context}

            사용자 질문: {question}

            답변 규칙:
            1. 검색된 용어 정보를 바탕으로 정확한 설명 제공
            2. 한국어로 친근하고 이해하기 쉽게 설명
            3. 실제 사례나 예시가 있다면 포함
            4. 검색된 정보가 부족하다면 일반적인 설명 추가
            5. 200자 내외로 간결하게 작성"""),
            ("human", "{question}")
        ])

        # RAG 체인 구성
        self.chain = (
            RunnableParallel(
                context=RunnableLambda(lambda x: self._format_documents(x["documents"])),
                question=RunnableLambda(lambda x: x["question"])
            )
            | self.prompt
            | self.llm
            | StrOutputParser()
        )

    def _format_documents(self, documents: List[Document]) -> str:
        """Document 리스트를 컨텍스트 문자열로 포맷팅"""
        if not documents:
            return "관련 용어 정보를 찾을 수 없습니다."

        formatted = []
        for doc in documents:
            similarity = doc.metadata.get('similarity', 0)
            formatted.append(f"- {doc.page_content} (유사도: {similarity:.2f})")

        return "\n".join(formatted)

    async def generate_explanation(self, question: str) -> Dict[str, Any]:
        """
        질문에 대한 용어 설명 생성

        Args:
            question: 사용자 질문

        Returns:
            Dict: 설명 결과
        """
        try:
            # 1. 벡터 검색으로 관련 용어 찾기
            documents = await self.retriever.retrieve_documents(question, max_results=3)

            # 2. RAG 체인으로 설명 생성
            loop = asyncio.get_event_loop()
            explanation = await loop.run_in_executor(
                None,
                lambda: self.chain.invoke({
                    "documents": documents,
                    "question": question
                })
            )

            return {
                "explanation": explanation,
                "source_terms": [doc.metadata.get('term', '') for doc in documents],
                "confidence": max([doc.metadata.get('similarity', 0) for doc in documents]) if documents else 0.0
            }

        except Exception as e:
            logger.error(f"Glossary RAG 처리 실패: {e}")
            return {
                "explanation": "죄송합니다. 용어 설명을 생성하는 중 오류가 발생했습니다.",
                "source_terms": [],
                "confidence": 0.0
            }