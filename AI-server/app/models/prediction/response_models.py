from pydantic import BaseModel
from typing import Dict, List


def round_to_hundreds(value: float) -> int:

    return int(round(value / 100) * 100)

class GameOHLCResponse(BaseModel):
    """Game Backend OHLC 응답 (정수형)"""
    open: int
    close: int
    high: int
    low: int

# Game Backend 기대 형식: Dict[str, List[GameOHLCResponse]]
# 타입 알리어스로 명확하게 정의
PredictionResponse = Dict[str, List[GameOHLCResponse]]

def create_game_response(internal_result: Dict) -> PredictionResponse:
    """
    내부 예측 결과를 Game Backend 형식으로 변환
    
    Args:
        internal_result: 내부 예측 엔진 결과
        
    Returns:
        Dict[str, List[GameOHLCResponse]]: 종목별 예측 결과
    """
    game_format = {}
    
    # multi_day 형식 처리 (10일 예측)
    if "multi_day" in internal_result:
        multi_day_data = internal_result["multi_day"]
        
        # 종목별로 10일 데이터 수집
        for day_key, day_predictions in multi_day_data.items():
            for prediction in day_predictions:
                stock_code = prediction["stock_code"]
                pred_data = prediction["prediction"]
                
                if stock_code not in game_format:
                    game_format[stock_code] = []
                
                game_format[stock_code].append(GameOHLCResponse(
                    open=round_to_hundreds(pred_data["open"]),
                    close=round_to_hundreds(pred_data["close"]),
                    high=round_to_hundreds(pred_data["high"]),
                    low=round_to_hundreds(pred_data["low"])
                ))
    
    # next_day 형식 처리 (1일 예측)
    elif "next_day" in internal_result:
        for prediction in internal_result["next_day"]:
            stock_code = prediction["stock_code"]
            pred_data = prediction["prediction"]
            
            game_format[stock_code] = [GameOHLCResponse(
                open=round_to_hundreds(pred_data["open"]),
                close=round_to_hundreds(pred_data["close"]),
                high=round_to_hundreds(pred_data["high"]),
                low=round_to_hundreds(pred_data["low"])
            )]
    
    return game_format