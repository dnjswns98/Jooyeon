from pydantic import BaseModel
from typing import List, Optional
from datetime import datetime
from app.core.config import settings

class NewsItem(BaseModel):
    """개별 뉴스 데이터"""
    title: str
    description: str
    pubDate: datetime  # UTC ISO8601 형식으로 전달
    sentiment: str = "positive"
    link: Optional[str] = None
    image_url: Optional[str] = settings.TEST_IMAGE_URL

class NewsResponse(BaseModel):
    """뉴스 검색 응답 모델"""
    company_name: str
    total_count: int
    news_items: List[NewsItem]
    from_cache: bool  # ChromaDB에서 불러왔는지 여부

    class Config:
        json_schema_extra = {
            "example": {
                "company_name": "삼성전자",
                "total_count": 20,
                "news_items": [
                    {
                        "title": "삼성전자 3분기 실적 발표",
                        "description": "삼성전자가 3분기 실적을 발표했습니다...",
                        "pubDate": "2024-10-14T01:30:00+00:00",
                        "sentiment": "positive",
                        "link": "https://news.example.com/article/123",
                        "image_url": settings.TEST_IMAGE_URL
                    }
                ],
                "from_cache": True
            }
        }
