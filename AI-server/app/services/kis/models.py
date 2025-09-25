from pydantic import BaseModel, Field
from typing import Optional
from datetime import datetime

class CurrentPriceInfo(BaseModel):
    """현재가 정보 모델 (내부 사용)"""
    stock_code: str = Field(..., description="종목코드")
    current_price: int = Field(..., description="현재가")
    change_amount: int = Field(..., description="전일대비 금액")
    change_rate: float = Field(..., description="전일대비 비율(%)")
    change_sign: str = Field(..., description="등락 부호")
    volume: int = Field(..., description="거래량")
    trade_amount: int = Field(..., description="거래대금")
    open_price: int = Field(..., description="시가")
    high_price: int = Field(..., description="고가")
    low_price: int = Field(..., description="저가")
    per: float = Field(..., description="PER")
    pbr: float = Field(..., description="PBR")
    market_cap: int = Field(..., description="시가총액")
    updated_at: str = Field(..., description="업데이트 시간")