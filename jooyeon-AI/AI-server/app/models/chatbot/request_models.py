from pydantic import BaseModel, Field
from app.core.config import settings

class ChatbotRequest(BaseModel):
    message: str = Field(..., description="사용자 입력 한국어 메시지", min_length=1, max_length=settings.CHATBOT_MAX_MESSAGE_LENGTH)

    class Config:
        json_schema_extra = {
            "example": {
                "message": "삼성전자 주식 어떻게 생각해?"
            }
        }