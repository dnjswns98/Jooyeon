"""
헬스체크 라우터
"""

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel
from datetime import datetime
from app.services.kis.token_manager import KISTokenManager
from app.services.kis.scheduler import token_scheduler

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

@router.get("/kis")
async def kis_status():
    """KIS API 연결 상태 확인"""
    token_manager = KISTokenManager()
    try:
        # 토큰 확인
        token = await token_manager.get_valid_token()

        return {
            "status": "healthy" if token else "unhealthy",
            "has_token": bool(token),
            "token_preview": f"{token[:10]}..." if token else None,
            "timestamp": datetime.now().isoformat()
        }
    except Exception as e:
        return {
            "status": "error",
            "error": str(e),
            "timestamp": datetime.now().isoformat()
        }

@router.post("/kis/refresh")
async def refresh_kis_token():
    """KIS 토큰 강제 갱신"""
    token_manager = KISTokenManager()
    try:
        # 기존 토큰 캐시 초기화
        await token_manager.clear_cached_tokens()

        # 새 토큰 발급
        new_token = await token_manager.force_refresh_token()

        if new_token:
            return {
                "status": "success",
                "message": "토큰이 성공적으로 갱신되었습니다",
                "token_preview": f"{new_token[:10]}...",
                "timestamp": datetime.now().isoformat()
            }
        else:
            raise HTTPException(status_code=500, detail="토큰 갱신에 실패했습니다")

    except Exception as e:
        raise HTTPException(status_code=500, detail=f"토큰 갱신 중 오류: {str(e)}")

@router.get("/kis/scheduler")
async def kis_scheduler_status():
    """KIS 토큰 스케줄러 상태 확인"""
    try:
        return {
            "status": "running" if token_scheduler.is_running else "stopped",
            "scheduler_mode": token_scheduler.get_scheduler_status(),
            "next_refresh_time": token_scheduler.get_next_refresh_time(),
            "last_refresh_date": str(token_scheduler.last_token_refresh_date) if token_scheduler.last_token_refresh_date else None,
            "refresh_schedule": "매일 한국시간 02:00 AM (임시 토큰이 없거나 무효한 경우)",
            "timezone": "Asia/Seoul",
            "timestamp": datetime.now().isoformat()
        }
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"스케줄러 상태 확인 중 오류: {str(e)}")

@router.post("/kis/scheduler/test")
async def test_token_refresh():
    """토큰 발급 테스트 (즉시 실행)"""
    try:
        # 정기 발급 로직 테스트
        await token_scheduler._perform_scheduled_refresh()

        return {
            "status": "success",
            "message": "토큰 발급 테스트가 완료되었습니다",
            "timestamp": datetime.now().isoformat()
        }
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"토큰 발급 테스트 중 오류: {str(e)}")

@router.post("/kis/validate")
async def validate_kis_token():
    """KIS_TEMP_TOKEN 유효성 검증"""
    from app.core.config import settings

    try:
        if not settings.KIS_TEMP_TOKEN or not settings.KIS_TEMP_TOKEN.strip():
            raise HTTPException(status_code=400, detail="KIS_TEMP_TOKEN이 설정되지 않았습니다")

        token_manager = KISTokenManager()
        temp_token = settings.KIS_TEMP_TOKEN.strip()

        # 토큰 정보 분석
        token_info = await token_manager.get_token_info(temp_token)

        # 실제 API 호출로 유효성 검증
        is_valid = await token_manager.validate_token(temp_token)

        return {
            "status": "valid" if is_valid else "invalid",
            "token_info": token_info,
            "api_test_result": is_valid,
            "message": "토큰이 정상적으로 동작합니다" if is_valid else "토큰이 유효하지 않거나 만료되었습니다",
            "timestamp": datetime.now().isoformat()
        }

    except HTTPException:
        raise
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"토큰 검증 중 오류: {str(e)}")

@router.get("/kis/token-info")
async def get_temp_token_info():
    """KIS_TEMP_TOKEN 정보 조회 (토큰값 제외)"""
    from app.core.config import settings

    try:
        if not settings.KIS_TEMP_TOKEN or not settings.KIS_TEMP_TOKEN.strip():
            return {
                "has_temp_token": False,
                "message": "KIS_TEMP_TOKEN이 설정되지 않음 - 자동 발급 모드",
                "scheduler_active": token_scheduler.is_running
            }

        token_manager = KISTokenManager()
        temp_token = settings.KIS_TEMP_TOKEN.strip()

        # 토큰 정보만 조회 (실제 API 호출 안함)
        token_info = await token_manager.get_token_info(temp_token)

        return {
            "has_temp_token": True,
            "token_length": len(temp_token),
            "token_preview": f"{temp_token[:10]}...{temp_token[-5:]}" if len(temp_token) > 15 else "토큰이 너무 짧음",
            "token_info": token_info,
            "scheduler_active": token_scheduler.is_running,
            "message": "임시 토큰 사용 중 - 스케줄링 조건부 동작"
        }

    except Exception as e:
        raise HTTPException(status_code=500, detail=f"토큰 정보 조회 중 오류: {str(e)}")