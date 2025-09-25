
from fastapi import FastAPI, Request, Response, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from fastapi.staticfiles import StaticFiles
from loguru import logger
from functools import lru_cache
from pathlib import Path
import json
import time

from app.routers import ai, health, news, chatbot
from app.core.config import settings
from app.services.prediction.orchestrator import PredictionOrchestrator
from app.services.kis.scheduler import token_scheduler

# 싱글톤 PredictionOrchestrator 의존성 함수
@lru_cache(maxsize=1)
def get_prediction_orchestrator() -> PredictionOrchestrator:
    """
    PredictionOrchestrator 싱글톤 인스턴스 반환
    메모리 누수 방지를 위해 애플리케이션 생명주기 동안 단일 인스턴스만 생성
    """
    return PredictionOrchestrator()

# FastAPI 애플리케이션 생성
app = FastAPI()

# Configure static file serving
static_directory = Path(settings.STATIC_FILES_PATH).resolve()
static_directory.mkdir(parents=True, exist_ok=True)
app.mount(settings.STATIC_URL_PATH, StaticFiles(directory=str(static_directory)), name="static")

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
    start_time = time.perf_counter()
    logger.info("AI FastAPI Server Starting...")

    # KIS 토큰 스케줄러 시작
    await token_scheduler.start()

    startup_time = (time.perf_counter() - start_time) * 1000
    logger.info(f"Server startup completed: {startup_time:.3f}ms (Environment: {settings.ENVIRONMENT})")

@app.on_event("shutdown")
async def shutdown_event():
    start_time = time.perf_counter()
    logger.info("AI FastAPI Server Shutting down...")

    # KIS 토큰 스케줄러 중지
    await token_scheduler.stop()

    # 싱글톤 인스턴스 리소스 정리
    try:
        orchestrator = get_prediction_orchestrator()
        orchestrator.cleanup_resources()
    except Exception as e:
        logger.warning(f"Orchestrator 리소스 정리 중 오류: {e}")

    # 싱글톤 인스턴스 캐시 정리
    get_prediction_orchestrator.cache_clear()
    shutdown_time = (time.perf_counter() - start_time) * 1000
    logger.info(f"Server shutdown completed: {shutdown_time:.3f}ms")

@app.get("/")
async def root():
    return {
        "message": "AI Stock Analysis API",
        "version": "1.0.0",
        "docs": "/docs"
    }





