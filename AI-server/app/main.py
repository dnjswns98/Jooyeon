
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from loguru import logger

from app.routers import sentiment, prediction, health
from app.core.config import settings

# FastAPI 애플리케이션 생성
app = FastAPI()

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
app.include_router(sentiment.router, prefix="/api/v1/sentiment", tags=["sentiment"])
app.include_router(prediction.router, prefix="/api/v1/prediction", tags=["prediction"])

@app.on_event("startup")
async def startup_event():
    logger.info("AI FastAPI Server Starting...")
    logger.info(f"Environment: {settings.ENVIRONMENT}")

@app.on_event("shutdown")
async def shutdown_event():
    logger.info("AI FastAPI Server Shutting down...")

@app.get("/")
async def root():
    return {
        "message": "AI Stock Analysis API",
        "version": "1.0.0",
        "docs": "/docs"
    }





