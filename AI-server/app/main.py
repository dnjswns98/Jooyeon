
from fastapi import FastAPI, Request, Response, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from loguru import logger
from functools import lru_cache
import json

from app.routers import ai, health, news, chatbot
from app.core.config import settings
from app.services.prediction.orchestrator import PredictionOrchestrator

# 싱글톤 PredictionOrchestrator 의존성 함수
@lru_cache(maxsize=1)
def get_prediction_orchestrator() -> PredictionOrchestrator:
    """
    PredictionOrchestrator 싱글톤 인스턴스 반환
    메모리 누수 방지를 위해 애플리케이션 생명주기 동안 단일 인스턴스만 생성
    """
    logger.info("PredictionOrchestrator 싱글톤 인스턴스 생성")
    return PredictionOrchestrator()

# FastAPI 애플리케이션 생성
app = FastAPI()

# Validation Error Handler (422 에러 디버깅용)
@app.exception_handler(RequestValidationError)
async def validation_exception_handler(request: Request, exc: RequestValidationError):
    # AI 엔드포인트에서 422 에러 발생 시 상세 로깅
    if request.url.path.startswith("/ai/"):
        logger.error(f"[422_VALIDATION_ERROR] {request.method} {request.url.path}")

        # 요청 body 읽기 시도
        try:
            body = await request.body()
            if body:
                body_str = body.decode('utf-8')
                logger.error(f"[FAILED_REQUEST_BODY] {body_str}")

                try:
                    body_json = json.loads(body_str)
                    logger.error(f"[FAILED_PARSED_JSON] {json.dumps(body_json, indent=2, ensure_ascii=False)}")
                except json.JSONDecodeError:
                    logger.error(f"[FAILED_INVALID_JSON] JSON 파싱 실패")
        except Exception as e:
            logger.error(f"[BODY_READ_ERROR] {e}")

        # 검증 에러 상세 정보
        logger.error(f"[VALIDATION_ERRORS] {exc.errors()}")

    return JSONResponse(
        status_code=422,
        content={"detail": exc.errors()}
    )

# CORS 미들웨어 설정
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# 라우터 등록
app.include_router(health.router, prefix="/health", tags=["health"])
app.include_router(ai.router, prefix="/ai", tags=["ai"])
app.include_router(news.router, prefix="/news", tags=["news"])
app.include_router(chatbot.router, prefix="/api", tags=["chatbot"])

@app.on_event("startup")
async def startup_event():
    logger.info("AI FastAPI Server Starting...")
    logger.info(f"Environment: {settings.ENVIRONMENT}")

@app.on_event("shutdown")
async def shutdown_event():
    logger.info("AI FastAPI Server Shutting down...")
    
    # 싱글톤 인스턴스 리소스 정리
    try:
        orchestrator = get_prediction_orchestrator()
        orchestrator.cleanup_resources()
    except Exception as e:
        logger.warning(f"Orchestrator 리소스 정리 중 오류: {e}")
    
    # 싱글톤 인스턴스 캐시 정리
    get_prediction_orchestrator.cache_clear()
    logger.info("PredictionOrchestrator 싱글톤 인스턴스 정리 완료")

@app.get("/")
async def root():
    return {
        "message": "AI Stock Analysis API",
        "version": "1.0.0",
        "docs": "/docs"
    }





