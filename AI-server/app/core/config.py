"""
애플리케이션 설정 관리
"""

import os
from typing import List
from pydantic_settings import BaseSettings

class Settings(BaseSettings):
    """애플리케이션 설정"""
    
    # 환경 설정
    ENVIRONMENT: str = "development"
    DEBUG: bool = True
    
    # 서버 설정
    HOST: str = "0.0.0.0"
    PORT: int = 8000
    
    # AI 모델 설정
    SENTIMENT_MODEL_PATH: str = "models/sentiment"
    PREDICTION_MODEL_PATH: str = "models/prediction"
    
    # 로깅 설정
    LOG_LEVEL: str = "INFO"
    
    # CORS 설정
    ALLOWED_ORIGINS: List[str] = ["*"]
    
    class Config:
        env_file = ".env"

# 설정 인스턴스
settings = Settings()