import asyncio
from typing import Dict, Any, Optional
from anthropic import Anthropic
from loguru import logger
from app.core.config import settings

class IntentAnalyzer:

    def __init__(self):
        self.client = Anthropic(
            api_key=settings.GMS_API_KEY,
            base_url=settings.GMS_CLAUDE_URL
        )
        self.nano_model = settings.CLAUDE_MODEL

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
                "intent": "stock_inquiry|glossary_inquiry|order|general_chat|unknown",
                "stock_name": "종목명 또는 null",
                "stock_code": "종목코드 또는 null",
                "query_term": "검색할 용어 또는 null",
                "order_type": "buy|sell 또는 null",
                "price": "주문 가격 또는 null",
                "quantity": "주문 수량 또는 null",
                "confidence": 0.0-1.0,
                "keywords": ["추출된", "키워드", "목록"]
            }}

            의도 분류 기준:
            - stock_inquiry: 특정 주식, 종목, 기업에 대한 정보나 분석 요청
            - glossary_inquiry: 금융/주식 용어 설명 요청 (예: "ROE가 뭐야?", "PER 설명해줘", "부채비율이란?")
            - order: 특정 종목 매매 요청 (예: "삼성전자 10주 매수해줘", "카카오 20주 시장가로 팔아줘")
            - general_chat: 일반 대화
            - unknown: 분류하기 어려운 경우

            order 의도 분류 세부 기준:
            1. order_type 추출:
               - 매수 관련 키워드: "사다", "매수", "구매", "buy", "사자", "살게"
               - 매도 관련 키워드: "팔다", "매도", "판매", "sell", "팔자", "팔게"

            2. price 추출:
               - 시장가: "시장가", "시가", "market price" → null 반환
               - 지정가: "50000원", "5만원", "50,000원에" → 숫자만 추출 ("50000")
               - 가격 미지정 시 → null 반환

            3. quantity 추출:
               - "10주", "20개", "100주" → 숫자만 추출 (10, 20, 100)
               - 수량 미지정 시 → null 반환

            4. stock_name과 stock_code:
               - 종목명은 반드시 추출
               - 종목코드는 알고 있다면 6자리 숫자로 추출, 모르면 null

            glossary_inquiry의 경우 query_term에 설명이 필요한 용어를 추출하세요.
            order의 경우 order_type, price, quantity를 정확히 추출하세요.
            """

        try:
            loop = asyncio.get_event_loop()
            response = await loop.run_in_executor(
                None,
                lambda: self.client.messages.create(
                    model=self.nano_model,
                    max_tokens=1024,
                    messages=[{"role": "user", "content": prompt}]
                )
            )

            result = response.content[0].text.strip()
            logger.debug(f"Claude 원본 응답: {result}")

            import json
            if not result:
                logger.warning("Claude에서 빈 응답을 받았습니다")
                raise ValueError("빈 응답")

            # JSON 코드블록 제거 (```json ... ``` 형식 처리)
            if result.startswith("```"):
                lines = result.split("\n")
                if len(lines) > 2:
                    result = "\n".join(lines[1:-1])
                result = result.replace("```json", "").replace("```", "").strip()

            intent_data = json.loads(result)

            # order 의도일 경우 필수 필드 검증
            if intent_data.get("intent") == "order":
                if not intent_data.get("stock_name"):
                    logger.warning("Order intent but missing stock_name")
                    intent_data["intent"] = "unknown"
                if not intent_data.get("order_type"):
                    logger.warning("Order intent but missing order_type")
                    intent_data["intent"] = "unknown"

            return intent_data

        except Exception as e:
            logger.error(f"의도 분석 실패: {e}")
            logger.debug(f"파싱 실패한 응답: {result if 'result' in locals() else 'N/A'}")
            return {
                "intent": "unknown",
                "stock_name": None,
                "stock_code": None,
                "query_term": None,
                "order_type": None,
                "price": None,
                "quantity": None,
                "confidence": 0.0,
                "keywords": []
            }