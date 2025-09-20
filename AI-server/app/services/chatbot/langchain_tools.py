from langchain_core.tools import BaseTool
from langchain_core.tools import tool
from typing import Dict, Any, Optional
from pydantic import BaseModel, Field
import json
import os
from app.services.chatbot.stock_insight_service import StockInsightService
from app.services.chatbot.glossary_rag_chain import GlossaryRAGChain

class StockInquiryInput(BaseModel):
    stock_name: str = Field(..., description="주식 종목명")
    stock_code: Optional[str] = Field(None, description="종목코드")

class GlossaryQueryInput(BaseModel):
    """용어 검색 입력 모델"""
    query: str = Field(..., description="검색할 금융/주식 용어")
    max_results: int = Field(default=3, description="최대 검색 결과 수")

@tool("stock_insight_provider", args_schema=StockInquiryInput)
async def get_stock_insight(stock_name: str, stock_code: Optional[str] = None) -> Dict[str, Any]:
    """
    특정 주식 종목에 대한 뉴스 기반 인사이트를 제공합니다.

    Args:
        stock_name: 주식 종목명
        stock_code: 종목코드 (선택적)

    Returns:
        Dict: 주식 인사이트 분석 결과
    """
    service = StockInsightService()
    return await service.analyze_stock_sentiment(stock_name, stock_code)

@tool("glossary_explanation", args_schema=GlossaryQueryInput)
async def get_glossary_explanation(query: str, max_results: int = 3) -> Dict[str, Any]:
    """
    금융/주식 용어에 대한 설명을 제공합니다.

    Args:
        query: 설명이 필요한 용어
        max_results: 참조할 최대 용어 수

    Returns:
        Dict: 용어 설명 결과
    """
    rag_chain = GlossaryRAGChain()
    return await rag_chain.generate_explanation(query)

# 확장 가능한 도구 목록
AVAILABLE_TOOLS = [
    get_stock_insight,
    get_glossary_explanation,
]

class ToolSelector:
    """의도 분석 결과에 따라 적절한 도구를 선택"""

    _stock_mapping = None

    @classmethod
    def _load_stock_mapping(cls) -> Dict[str, str]:
        """주식 종목명-코드 매핑 데이터 로드 (캐시됨)"""
        if cls._stock_mapping is None:
            try:
                from app.core.config import settings
                # Docker 환경에서는 /code/data/stock_data.json 경로 사용
                stock_data_path = settings.STOCK_DATA_PATH
                if not os.path.isabs(stock_data_path):
                    # 상대 경로면 애플리케이션 루트 기준으로 변환
                    import app
                    app_root = os.path.dirname(os.path.dirname(app.__file__))
                    stock_data_path = os.path.join(app_root, stock_data_path)

                with open(stock_data_path, 'r', encoding='utf-8') as f:
                    cls._stock_mapping = json.load(f)
            except Exception as e:
                print(f"주식 데이터 로드 실패: {e}")
                cls._stock_mapping = {}
        return cls._stock_mapping

    @classmethod
    def _get_stock_code(cls, stock_name: str) -> Optional[str]:
        """종목명으로 종목코드 조회"""
        stock_mapping = cls._load_stock_mapping()
        return stock_mapping.get(stock_name)

    @staticmethod
    def select_tool(intent_data: Dict[str, Any]) -> Optional[BaseTool]:
        intent = intent_data.get("intent")

        if intent == "stock_inquiry" and intent_data.get("stock_name"):
            return get_stock_insight
        elif intent == "glossary_inquiry": 
            return get_glossary_explanation

        return None

    @classmethod
    def prepare_tool_input(cls, intent_data: Dict[str, Any]) -> Dict[str, Any]:
        """도구 실행을 위한 입력 데이터 준비"""
        if intent_data.get("intent") == "stock_inquiry":
            stock_name = intent_data.get("stock_name")
            stock_code = intent_data.get("stock_code")

            # 종목코드가 없으면 stock_data.json에서 조회
            if not stock_code and stock_name:
                stock_code = cls._get_stock_code(stock_name)

            return {
                "stock_name": stock_name,
                "stock_code": stock_code
            }
        
        elif intent_data.get("intent") == "glossary_inquiry":
            keywords = intent_data.get("keywords", [])
            query = " ".join(keywords) if keywords else intent_data.get("original_message", "")

            return {
                "query": query,
                "max_results": 3
            }

        return {}
    
    