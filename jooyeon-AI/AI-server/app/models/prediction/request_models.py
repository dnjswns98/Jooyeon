from pydantic import BaseModel, Field, validator
from typing import List, Dict, Union
from abc import ABC, abstractmethod

class OHLCData(BaseModel):
    """OHLC 가격 데이터 (Game Backend 호환 - 정수형)"""
    open: int = Field(..., description="시가")
    close: int = Field(..., description="종가")
    high: int = Field(..., description="고가")
    low: int = Field(..., description="저가")

    @validator('high')
    def high_must_be_highest(cls, v, values):
        if 'low' in values and v < values['low']:
            raise ValueError('고가는 저가보다 높아야 합니다')
        return v

class StockInfo(BaseModel):
    """종목 정보 (Game Backend 호환)"""
    sector: str = Field(..., description="섹터")
    value: List[OHLCData] = Field(..., description="10일간 OHLC 데이터")

    @validator('value')
    def value_must_have_10_days(cls, v):
        if len(v) != 10:
            raise ValueError('정확히 10일의 데이터가 필요합니다')
        return v

class BasePredictionRequest(BaseModel, ABC):
    """예측 요청 베이스 모델 (공통 기능 포함)"""
    stock: Dict[str, StockInfo] = Field(..., description="종목별 데이터")

    @validator('stock')
    def stock_must_have_22_items(cls, v):
        if len(v) != 22:
            raise ValueError('정확히 22개 종목이 필요합니다')
        return v

    def _convert_stock_to_internal(self) -> Dict[str, Dict]:
        """종목 데이터를 내부 형식으로 변환 (공통 로직)"""
        internal_stock = {}
        for stock_code, stock_info in self.stock.items():
            internal_ohlc = []
            for ohlc in stock_info.value:
                internal_ohlc.append({
                    "open": float(ohlc.open),
                    "high": float(ohlc.high),
                    "low": float(ohlc.low),
                    "close": float(ohlc.close)
                })
            internal_stock[stock_code] = {
                "sector": stock_info.sector,
                "value": internal_ohlc
            }
        return internal_stock

    @abstractmethod
    def to_internal_format(self) -> Dict:
        """Game 형식을 내부 처리용 형식으로 변환 (하위 클래스에서 구현)"""
        pass

class MultiDayPredictionRequest(BasePredictionRequest):
    """10일 예측 요청 모델 (Game Backend 호환)"""
    news: List[Union[int, str]] = Field(..., description="뉴스 ID 리스트 (10개)")

    @validator('news')
    def news_must_have_10_items_and_convert(cls, v):
        if len(v) != 10:
            raise ValueError('뉴스는 정확히 10개여야 합니다')

        # 문자열을 정수로 변환
        converted = []
        for item in v:
            try:
                converted.append(int(item))
            except (ValueError, TypeError):
                raise ValueError(f'뉴스 ID는 정수로 변환 가능해야 합니다: {item}')
        return converted

    def to_internal_format(self) -> Dict:
        """Game 형식을 내부 처리용 형식으로 변환"""
        return {
            "news": self.news,
            "stock": self._convert_stock_to_internal()
        }

class SingleDayPredictionRequest(BasePredictionRequest):
    """단일일 예측 요청 모델 (Game Backend 호환)"""
    news: Union[int, str] = Field(..., description="뉴스 ID")

    @validator('news')
    def convert_news_to_int(cls, v):
        try:
            return int(v)
        except (ValueError, TypeError):
            raise ValueError(f'뉴스 ID는 정수로 변환 가능해야 합니다: {v}')

    def to_internal_format(self) -> Dict:
        """Game 형식을 내부 처리용 형식으로 변환"""
        return {
            "news": [self.news],  # 단일 값을 리스트로 변환
            "stock": self._convert_stock_to_internal()
        }

# 하위 호환성을 위한 별칭
PredictionRequest = MultiDayPredictionRequest