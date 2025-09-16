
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

    # 서버 설정 (.env에서 필수로 받음)
    HOST: str
    PORT: int

    # AI 모델 설정 (.env에서 받거나 기본값 사용)
    SENTIMENT_MODEL_PATH: str = "models/sentiment"
    PREDICTION_MODEL_PATH: str = "models/prediction"

    # GRU 모델 설정 (.env에서 받거나 기본값 사용)
    GRU_MODEL_PATH: str = "app/models/prediction/best_returns_model.pth"
    GRU_CONFIG_PATH: str = "app/models/prediction/returns_config.joblib"
    GRU_SCALER_X_PATH: str = "app/models/prediction/returns_scaler_x.joblib"
    GRU_SCALER_Y_PATH: str = "app/models/prediction/returns_scaler_y.joblib"

    # ChromaDB 설정 (.env에서 필수로 받음)
    CHROMA_HOST: str
    CHROMA_PORT: int
    CHROMA_PORT_INTERNAL: int
    CHROMA_PORT_EXTERNAL: int
    CHROMA_GAME_NEWS_COLLECTION: str
    
    # ChromaDB 토큰 인증 설정
    CHROMA_SERVER_AUTHN_PROVIDER: str = ""
    CHROMA_SERVER_AUTHN_CREDENTIALS_PROVIDER: str = ""
    CHROMA_SERVER_AUTHN_CREDENTIALS: str = ""
    CHROMA_AUTH_TOKEN_TRANSPORT_HEADER: str = "X_CHROMA_TOKEN_YH"

    # OpenAI 설정 (.env에서 필수로 받음)
    OPENAI_API_KEY: str
    OPENAI_GPT_MODEL: str

    # 예측 설정 (.env에서 필수로 받음)
    SEQUENCE_LENGTH: int
    NUM_STOCKS: int
    PREDICTION_BATCH_SIZE: int

    # 로깅 설정
    LOG_LEVEL: str = "INFO"

    # CORS 설정 (개발 용도 - 운영시 변경 필요)
    ALLOWED_ORIGINS: List[str] = ["*"]

    class Config:
        env_file = ".env"

# Settings 인스턴스 생성
settings = Settings()

