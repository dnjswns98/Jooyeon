
"""
애플리케이션 설정 관리
"""

from typing import List
from pydantic import ConfigDict
from pydantic_settings import BaseSettings


class Settings(BaseSettings):
    """애플리케이션 설정"""

    model_config = ConfigDict(
        env_file=".env",
        case_sensitive=False,
        extra="allow"
    )

    # 환경 설정
    ENVIRONMENT: str = "development"
    DEBUG: bool = True

    # 서버 설정
    HOST: str
    PORT: int

    # AI 모델 설정
    PREDICTION_MODEL_PATH: str = "models/prediction"

    # GRU 모델 설정
    GRU_MODEL_PATH: str = "app/models/prediction/best_returns_model.pth"
    GRU_CONFIG_PATH: str = "app/models/prediction/returns_config.joblib"
    GRU_SCALER_X_PATH: str = "app/models/prediction/returns_scaler_x.joblib"
    GRU_SCALER_Y_PATH: str = "app/models/prediction/returns_scaler_y.joblib"

    # ChromaDB 설정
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
    CHROMA_STOCK_NEWS_COLLECTION: str = "stock_news"

    # 네이버 뉴스 검색 API 설정
    NAVER_CLIENT_ID: str
    NAVER_CLIENT_SECRET: str
    NAVER_CLIENT_ID2: str  # 이미지 검색용 별도 API 키
    NAVER_CLIENT_SECRET2: str  # 이미지 검색용 별도 API 키
    NAVER_SEARCH_URL: str = "https://openapi.naver.com/v1/search/news.json"
    STATIC_FILES_PATH: str = "app/data/static"
    STATIC_URL_PATH: str = "/static"
    PUBLIC_BASE_URL: str = "http://localhost:9000"
    TEST_IMAGE_URL: str = "http://localhost:9000/static/newtitle.png"

    # 이미지 검색 설정
    IMAGE_SEARCH_STRATEGY: str = "cached"  # realtime, cached, background, fallback
    IMAGE_CACHE_TTL: int = 3600 * 24 * 7   # 7일
    IMAGE_SEARCH_TIMEOUT: int = 5          # 5초
    IMAGE_SEARCH_MAX_CONCURRENT: int = 10  # 동시 요청 수
    IMAGE_SEARCH_RATE_LIMIT: int = 200     # 분당 요청 수

    # OpenAI/GMS 설정
    GMS_API_KEY: str
    GMS_BASE_URL: str
    GMS_CLAUDE_URL: str
    OPENAI_GPT_MODEL: str
    CLAUDE_MODEL: str

    CHATBOT_MAX_MESSAGE_LENGTH: int
    STOCK_DATA_PATH: str = "app/data/stock_data.json"

    # 예측 설정
    SEQUENCE_LENGTH: int
    NUM_STOCKS: int
    PREDICTION_BATCH_SIZE: int

    # 로깅 설정
    LOG_LEVEL: str = "INFO"

    # 감정 분석 설정
    SENTIMENT_MODEL_PATH: str = "app/models/sentiment"
    SENTIMENT_CACHE_TTL: int = 3600
    SENTIMENT_BATCH_SIZE: int = 8
    CUDA_VISIBLE_DEVICES: str = "0"

    # CORS 설정
    ALLOWED_ORIGINS: List[str] = ["*"]


# Settings 인스턴스 생성
settings = Settings()


class SentimentSettings(BaseSettings):
    model_config = ConfigDict(
        env_file=".env",
        env_prefix="SENTIMENT_",
        case_sensitive=False,
        extra="allow"
    )

    MODEL_PATH: str = "app/models/sentiment"
    CACHE_TTL: int = 3600
    BATCH_SIZE: int = 8
    USE_CUDA: bool = True
    MAX_CONCURRENT_REQUESTS: int = 10


sentiment_settings = SentimentSettings()
