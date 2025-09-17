
from fastapi import FastAPI, Request, Response
from fastapi.middleware.cors import CORSMiddleware
from loguru import logger
from functools import lru_cache
import json

from app.routers import ai, health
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

# 요청 로깅 미들웨어 (422 에러 디버깅용)
@app.middleware("http")
async def log_requests(request: Request, call_next):
    # AI 엔드포인트에 대한 요청만 로깅
    if request.url.path.startswith("/ai/"):
        try:
            # 요청 body 읽기
            body = await request.body()
            if body:
                try:
                    body_str = body.decode('utf-8')
                    logger.info(f"[REQUEST] {request.method} {request.url.path}")
                    logger.info(f"[RAW_BODY] {body_str}")

                    # JSON 파싱 시도
                    try:
                        body_json = json.loads(body_str)
                        logger.info(f"[PARSED_JSON] {json.dumps(body_json, indent=2, ensure_ascii=False)}")
                    except json.JSONDecodeError:
                        logger.warning(f"[INVALID_JSON] JSON 파싱 실패")

                except UnicodeDecodeError:
                    logger.warning(f"[DECODE_ERROR] Body 디코딩 실패: {body}")
            else:
                logger.info(f"[REQUEST] {request.method} {request.url.path} - Empty body")

            # 새로운 Request 객체 생성 (body는 한 번만 읽을 수 있음)
            request = Request(request.scope, receive=lambda: {"type": "http.request", "body": body})

        except Exception as e:
            logger.error(f"[REQUEST_LOG_ERROR] {e}")

    response = await call_next(request)

    # 422 에러 응답 로깅
    if request.url.path.startswith("/ai/") and response.status_code == 422:
        logger.error(f"[422_ERROR] {request.method} {request.url.path} - Validation failed")

    return response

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





