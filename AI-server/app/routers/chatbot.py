from fastapi import APIRouter, HTTPException, Depends
from loguru import logger
import time
from typing import Dict, Any
from functools import lru_cache

from app.models.chatbot.request_models import ChatbotRequest
from app.models.chatbot.response_models import ChatbotResponse, StockInsightResponse, GlossaryExplanationResponse
from app.services.chatbot.intent_analyzer import IntentAnalyzer
from app.services.chatbot.langchain_tools import ToolSelector

router = APIRouter(tags=["chatbot"])

@lru_cache()
def get_intent_analyzer() -> IntentAnalyzer:
    """의도 분석기 의존성 (싱글톤)"""
    return IntentAnalyzer()

@router.post("/chatbot", response_model=ChatbotResponse, summary="AI 챗봇 대화")
async def chat_with_bot(
    request: ChatbotRequest,
    intent_analyzer: IntentAnalyzer = Depends(get_intent_analyzer)
) -> ChatbotResponse:
    """
    한국어 자연어 입력을 받아 의도를 분석하고 적절한 응답을 제공합니다.
    현재는 주식 종목 인사이트 제공 및 금융 용어 설명 기능을 지원합니다.

    Args:
        request: 사용자 메시지

    Returns:
        ChatbotResponse: 챗봇 응답 결과
    """
    start_time = time.perf_counter()
    user_message = request.message

    logger.info(f"챗봇 요청 수신: {user_message}")

    try:
        # 1. 의도 분석 (GPT-5-nano)
        intent_data = await intent_analyzer.analyze_intent(user_message)

        # 2. 의도에 따른 도구 선택
        selected_tool = ToolSelector.select_tool(intent_data)

        if not selected_tool:
            # 일반 대화 또는 알 수 없는 의도
            return ChatbotResponse(
                response_type="general",
                message="죄송합니다. 현재는 주식 종목 정보와 금융 용어 설명만 가능합니다. 예: '삼성전자 주식 어떻게 생각해?' 또는 'ROE가 뭐야?'"
            )

        # 3. 도구 실행
        tool_input = ToolSelector.prepare_tool_input(intent_data)
        analysis_result = await selected_tool.ainvoke(tool_input)

        # 4. 의도별 응답 생성
        if intent_data.get("intent") == "stock_inquiry":
            # 주식 인사이트 응답
            stock_insight = StockInsightResponse(
                stock_name=intent_data.get("stock_name", ""),
                stock_code=intent_data.get("stock_code"),
                sentiment=analysis_result["sentiment"],
                reason=analysis_result["reason"]
            )

            # 사용자 친화적 메시지 생성
            sentiment_text = {
                "positive": "긍정적",
                "negative": "부정적",
                "neutral": "중립적"
            }.get(analysis_result["sentiment"], "중립적")

            user_message = f"{stock_insight.stock_name}에 대한 최근 뉴스 분석 결과, {sentiment_text}인 전망을 보입니다. {stock_insight.reason}"

            response = ChatbotResponse(
                response_type="stock_insight",
                message=user_message,
                stock_insight=stock_insight
            )

        elif intent_data.get("intent") == "glossary_inquiry":
            # 용어 설명 응답
            glossary_response = GlossaryExplanationResponse(
                query=tool_input.get("query", ""),
                explanation=analysis_result["explanation"],
                source_terms=analysis_result["source_terms"],
                confidence=analysis_result["confidence"]
            )

            response = ChatbotResponse(
                response_type="glossary_explanation",
                message=analysis_result["explanation"],
                glossary_explanation=glossary_response
            )

        else:
            # 기본 응답
            response = ChatbotResponse(
                response_type="general",
                message="처리할 수 없는 요청입니다."
            )

        elapsed = (time.perf_counter() - start_time) * 1000
        logger.info(f"챗봇 처리 완료: {elapsed:.2f}ms")

        return response

    except Exception as e:
        logger.exception(f"챗봇 처리 실패: {e}")

        return ChatbotResponse(
            response_type="error",
            message="죄송합니다. 요청 처리 중 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."
        )