import time

from fastapi import APIRouter, HTTPException, Depends
from loguru import logger

from app.models.prediction.request_models import PredictionRequest
from app.models.prediction.response_models import PredictionResponse, create_game_response
from app.services.prediction.orchestrator import PredictionOrchestrator

# 순환 import 방지를 위한 늦은 import
def get_prediction_orchestrator():
    from app.main import get_prediction_orchestrator as _get_orchestrator
    return _get_orchestrator()

router = APIRouter(tags=["ai"])

@router.post("/start")
async def start_multi_day_prediction(
    request: PredictionRequest,
    orchestrator: PredictionOrchestrator = Depends(get_prediction_orchestrator)
) -> PredictionResponse:
    """
    10일 연속 주식 가격 예측 API (Game Backend 전용)
    
    Args:
        request: Game Backend 형식의 요청 데이터
        
    Returns:
        Dict[str, List[GameOHLCResponse]]: 종목별 10일 예측 결과
    """
    start_ts = time.perf_counter()
    logger.info(
        "/ai/start 요청 수신: news={}, stocks={}",
        len(request.news),
        len(request.stock),
    )
    try:
        # 10일 예측 검증
        if len(request.news) != 10:
            raise ValueError("start 엔드포인트는 정확히 10개의 뉴스 ID가 필요합니다")
        
        # Game 형식을 내부 형식으로 변환
        internal_request = request.to_internal_format()
        
        # 예측 실행
        result = await orchestrator.predict_game_format(internal_request, "multi")
        
        # Game 형식으로 응답 변환
        response = create_game_response(result)
        elapsed = (time.perf_counter() - start_ts) * 1000
        logger.info("/ai/start 처리 완료: {:.3f} ms", elapsed)
        return response
        
    except ValueError as e:
        logger.warning("/ai/start 검증 실패: {}", e)
        raise HTTPException(status_code=422, detail=str(e))
    except Exception as e:
        logger.exception("/ai/start 처리 실패: {}", e)
        raise HTTPException(status_code=500, detail=f"10일 예측 실패: {str(e)}")


@router.post("/predict")
async def predict_single_day(
    request: PredictionRequest,
    orchestrator: PredictionOrchestrator = Depends(get_prediction_orchestrator)
) -> PredictionResponse:
    """
    단일 날짜 주식 가격 예측 API (Game Backend 전용)
    
    Args:
        request: Game Backend 형식의 요청 데이터
        
    Returns:
        Dict[str, List[GameOHLCResponse]]: 종목별 1일 예측 결과
    """
    start_ts = time.perf_counter()
    logger.info(
        "/ai/predict 요청 수신: news={}, stocks={}",
        len(request.news),
        len(request.stock),
    )
    try:
        # 1일 예측 검증
        if len(request.news) != 1:
            raise ValueError("predict 엔드포인트는 정확히 1개의 뉴스 ID가 필요합니다")
        
        # Game 형식을 내부 형식으로 변환
        internal_request = request.to_internal_format()
        
        # 예측 실행
        result = await orchestrator.predict_game_format(internal_request, "single")
        
        # Game 형식으로 응답 변환
        response = create_game_response(result)
        elapsed = (time.perf_counter() - start_ts) * 1000
        logger.info("/ai/predict 처리 완료: {:.3f} ms", elapsed)
        return response
        
    except ValueError as e:
        logger.warning("/ai/predict 검증 실패: {}", e)
        raise HTTPException(status_code=422, detail=str(e))
    except Exception as e:
        logger.exception("/ai/predict 처리 실패: {}", e)
        raise HTTPException(status_code=500, detail=f"단일 예측 실패: {str(e)}")
