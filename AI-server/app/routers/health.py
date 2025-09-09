"""
헬스체크 라우터
"""

from fastapi import APIRouter
from pydantic import BaseModel

router = APIRouter()

class HealthResponse(BaseModel):
    """헬스체크 응답 모델"""
    status: str
    message: str
    version: str

@router.get("/", response_model=HealthResponse)
async def health_check():
    """서버 상태 확인"""
    return HealthResponse(
        status="healthy",
        message="AI FastAPI Server is running",
        version="1.0.0"
    )

@router.get("/models")
async def models_status():
    """AI 모델 상태 확인"""
    return {
        "sentiment_model": "ready",
        "prediction_model": "ready", 
        "news_adjustment": "ready"
    }