from pydantic import BaseModel, Field
from typing import Optional, Literal, List
from datetime import datetime

class OrderResponse(BaseModel):
    """주문 응답 모델 (단일 JSON 형태)"""
    order_type: Literal["buy", "sell"] = Field(..., description="매수(buy) 또는 매도(sell)")
    stock_name: str = Field(..., description="종목명")
    stock_code: str = Field(..., description="종목코드 (6자리)")
    price: Optional[str] = Field(None, description="주문 가격 (시장가인 경우 null)")
    quantity: int = Field(..., description="주문 수량", gt=0)

class StockInsightResponse(BaseModel):
    stock_name: str = Field(..., description="종목명")
    stock_code: Optional[str] = Field(None, description="종목코드")
    sentiment: Literal["positive", "negative", "neutral"] = Field(..., description="감정 분석 결과")
    reason: str = Field(..., description="분석 근거")
    analysis_time: datetime = Field(default_factory=datetime.now, description="분석 시간")

class GlossaryExplanationResponse(BaseModel):
    """용어 설명 응답 모델"""
    query: str = Field(..., description="검색 용어")
    explanation: str = Field(..., description="용어 설명")
    source_terms: List[str] = Field(default_factory=list, description="참조된 용어들")
    confidence: float = Field(default=0.0, description="신뢰도")

class ChatbotResponse(BaseModel):
    response_type: Literal["stock_insight", "glossary_explanation", "order", "general", "error"] = Field(..., description="응답 타입")
    message: Optional[str] = Field(None, description="사용자에게 전달할 메시지 (선택적)")
    stock_insight: Optional[StockInsightResponse] = Field(None, description="주식 인사이트 (해당시)")
    glossary_explanation: Optional[GlossaryExplanationResponse] = Field(None, description="주식 용어 (해당시)")
    order: Optional[OrderResponse] = Field(None, description="주문 정보 (해당시)")

    class Config:
        json_schema_extra = {
            "example": {
                "response_type": "stock_insight",
                "message": "삼성전자에 대한 최근 뉴스를 분석한 결과를 알려드립니다.",
                "stock_insight": {
                    "stock_name": "삼성전자",
                    "stock_code": "005930",
                    "sentiment": "positive",
                    "reason": "최근 반도체 수요 증가와 신제품 출시로 긍정적 전망",
                    "analysis_time": "2024-09-19T10:30:00",
                    "message": "삼성전자는 현재 긍정적인 시장 반응을 얻고 있습니다."
                }
            }
        }