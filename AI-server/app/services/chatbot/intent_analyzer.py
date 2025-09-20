import asyncio
from typing import Dict, Any, Optional
from openai import OpenAI
from loguru import logger
from app.core.config import settings

class IntentAnalyzer:
    """GPT-5-nano를 사용한 한국어 의도 분석"""

    def __init__(self):
        self.client = OpenAI(
            api_key=settings.GMS_API_KEY,
            base_url=settings.GMS_BASE_URL
        )
        self.nano_model = "gpt-5-nano"

    async def analyze_intent(self, message: str) -> Dict[str, Any]:
        """
        사용자 메시지의 의도를 분석합니다.

        Args:
            message: 사용자 입력 한국어 메시지

        Returns:
            Dict: 의도 분석 결과
        """
        prompt = f"""
            다음 한국어 메시지의 의도를 분석하여 JSON 형태로 응답하세요.

            메시지: "{message}"

            응답 형식:
            {{
                "intent": "stock_inquiry|glossary_inquiry|general_chat|unknown",
                "stock_name": "종목명 또는 null",
                "stock_code": "종목코드 또는 null",
                "query_term": "검색할 용어 또는 null",
                "confidence": 0.0-1.0,
                "keywords": ["추출된", "키워드", "목록"]
            }}

            의도 분류 기준:
            - stock_inquiry: 특정 주식, 종목, 기업에 대한 정보나 분석 요청
            - glossary_inquiry: 금융/주식 용어 설명 요청 (예: "ROE가 뭐야?", "PER 설명해줘", "부채비율이란?")
            - general_chat: 일반적인 대화나 인사
            - unknown: 분류하기 어려운 경우

            glossary_inquiry의 경우 query_term에 설명이 필요한 용어를 추출하세요.
            """

        try:
            loop = asyncio.get_event_loop()
            response = await loop.run_in_executor(
                None,
                lambda: self.client.chat.completions.create(
                    model=self.nano_model,
                    messages=[{"role": "user", "content": prompt}]
                )
            )

            result = response.choices[0].message.content.strip()
            logger.info(f"OpenAI 응답: {result}")

            # JSON 파싱 시도
            import json
            if not result:
                logger.warning("OpenAI에서 빈 응답을 받았습니다")
                raise ValueError("빈 응답")

            intent_data = json.loads(result)
            logger.info(f"의도 분석 완료: {intent_data}")
            return intent_data

        except Exception as e:
            logger.error(f"의도 분석 실패: {e}")
            return {
                "intent": "unknown",
                "stock_name": None,
                "stock_code": None,
                "confidence": 0.0,
                "keywords": []
            }