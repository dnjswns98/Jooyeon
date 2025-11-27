import asyncio
from typing import Dict, Any, List, Optional
from anthropic import Anthropic
import chromadb
from chromadb.config import Settings
from loguru import logger
from app.core.config import settings
from app.services.kis import InvestmentOpinionService
from app.services.kis.models import InvestmentOpinionInfo
from app.services.chatbot.stock_lookup import stock_lookup

class StockInsightService:

    def __init__(self):
        self.anthropic_client = Anthropic(
            api_key=settings.GMS_API_KEY,
            base_url=settings.GMS_CLAUDE_URL
        )
        self.gpt_model = settings.CLAUDE_MODEL

        # ChromaDB 클라이언트 설정 (기존 패턴과 동일하게)
        headers = {}
        auth_token = settings.CHROMA_SERVER_AUTHN_CREDENTIALS
        if auth_token:
            header_name = settings.CHROMA_AUTH_TOKEN_TRANSPORT_HEADER.replace('_', '-')
            headers[header_name] = auth_token

        self.chroma_client = chromadb.HttpClient(
            host=settings.CHROMA_HOST,
            port=settings.CHROMA_PORT,
            headers=headers or None,
            settings=chromadb.config.Settings(
                chroma_api_impl="chromadb.api.fastapi.FastAPI",
                chroma_server_http_port=settings.CHROMA_PORT
            )
        )

        self.collection_name = settings.CHROMA_STOCK_NEWS_COLLECTION
        self.investment_opinion_service = InvestmentOpinionService()

    async def analyze_stock_sentiment(self, stock_name: str, stock_code: Optional[str] = None) -> Dict[str, Any]:
        """
        뉴스 기반 감정 분석 (투자의견 정보 포함하여 분석 정확도 향상)

        Args:
            stock_name: 종목명
            stock_code: 종목코드 (선택적)

        Returns:
            Dict: 감정 분석 결과 (기존 형태 유지)
        """
        try:
            # 종목 코드 조회 (없는 경우)
            if not stock_code:
                try:
                    lookup_result = await stock_lookup(stock_name)
                    if lookup_result and len(lookup_result) > 0:
                        stock_code = lookup_result[0].get("code")
                except Exception as e:
                    logger.debug(f"종목 코드 조회 실패: {e}")

            # 병렬로 뉴스와 투자의견 정보 수집
            news_task = self._get_relevant_news(stock_name, stock_code)
            opinion_task = self._get_investment_opinion_info(stock_code) if stock_code else None

            if opinion_task:
                news_data, opinion_data = await asyncio.gather(news_task, opinion_task)
            else:
                news_data = await news_task
                opinion_data = None

            if not news_data:
                return {
                    "sentiment": "neutral",
                    "confidence": 0.0,
                    "reason": "관련 뉴스를 찾을 수 없습니다.",
                    "news_count": 0
                }

            # LLM으로 분석 (투자의견 정보 포함하여 더 정확한 감정 분석)
            analysis_result = await self._analyze_with_enhanced_llm(stock_name, stock_code, news_data, opinion_data)

            return analysis_result

        except Exception as e:
            logger.error(f"주식 인사이트 분석 실패 ({stock_name}): {e}")
            return {
                "sentiment": "neutral",
                "confidence": 0.0,
                "reason": "분석 중 오류가 발생했습니다.",
                "news_count": 0
            }

    async def _get_relevant_news(self, stock_name: str, stock_code: Optional[str] = None) -> List[Dict[str, Any]]:
        """ChromaDB에서 관련 뉴스 검색 (시간 가중치 적용)"""
        try:
            loop = asyncio.get_event_loop()

            def _search_news():
                collection = self.chroma_client.get_collection(self.collection_name)

                # 검색 쿼리 구성
                query_texts = [stock_name]
                if stock_code:
                    query_texts.append(stock_code)

                results = collection.query(
                    query_texts=query_texts,
                    n_results=20,  # 더 많이 가져와서 시간 가중치 적용 후 상위 10개 선택
                    include=["documents", "metadatas", "distances"]
                )

                return results

            search_results = await loop.run_in_executor(None, _search_news)

            # 결과 정리 및 시간 가중치 적용
            news_list = []
            if search_results["documents"] and search_results["documents"][0]:
                from datetime import datetime

                for i, doc in enumerate(search_results["documents"][0]):
                    metadata = search_results["metadatas"][0][i] if search_results["metadatas"][0] else {}
                    distance = search_results["distances"][0][i] if search_results["distances"][0] else 1.0

                    # 기본 관련도 점수
                    relevance_score = 1.0 - distance

                    # 시간 가중치 계산 (메타데이터에 날짜 정보가 있는 경우)
                    time_weight = 1.0
                    if "date" in metadata or "published_date" in metadata or "timestamp" in metadata:
                        date_str = metadata.get("date") or metadata.get("published_date") or metadata.get("timestamp")
                        try:
                            news_date = datetime.fromisoformat(str(date_str).replace('Z', '+00:00'))
                            now = datetime.now(news_date.tzinfo) if news_date.tzinfo else datetime.now()
                            days_old = (now - news_date).days

                            # 시간 감쇠 함수: 최신 뉴스일수록 높은 가중치
                            # 0일: 1.0, 7일: 0.7, 30일: 0.3
                            time_weight = max(0.3, 1.0 - (days_old * 0.023))
                        except Exception as e:
                            logger.debug(f"날짜 파싱 실패: {date_str}, {e}")

                    # 최종 점수 = 관련도 * 시간 가중치
                    final_score = relevance_score * time_weight

                    news_list.append({
                        "content": doc,
                        "metadata": metadata,
                        "relevance_score": relevance_score,
                        "time_weight": time_weight,
                        "final_score": final_score
                    })

                # 최종 점수 기준 정렬 및 상위 10개만 선택
                news_list.sort(key=lambda x: x["final_score"], reverse=True)
                news_list = news_list[:10]

            return news_list

        except Exception as e:
            logger.error(f"뉴스 검색 실패 ({stock_name}): {e}")
            return []

    async def _get_investment_opinion_info(self, stock_code: str) -> Optional[Dict[str, Any]]:
        """투자의견 정보 조회"""
        if not stock_code:
            return None

        try:
            opinion_data = await self.investment_opinion_service.get_recent_investment_opinions(stock_code)
            return opinion_data
        except Exception as e:
            logger.error(f"투자의견 정보 조회 실패 ({stock_code}): {e}")
            return None

    def _get_change_direction(self, sign: str) -> str:
        """등락 부호를 방향 표시로 변환"""
        sign_map = {
            "1": "↑↑",  # 상한
            "2": "↑",   # 상승
            "3": "→",   # 보합
            "4": "↓↓",  # 하한
            "5": "↓"    # 하락
        }
        return sign_map.get(sign, "→")

    def _format_news_content(self, news_data: List[Dict[str, Any]]) -> str:
        """
        뉴스 데이터를 분석용 텍스트로 포맷팅

        Args:
            news_data: 뉴스 데이터 목록

        Returns:
            str: 포맷팅된 뉴스 텍스트
        """
        if not news_data:
            return "관련 뉴스를 찾을 수 없습니다."

        news_contents = []
        for news in news_data[:5]:  # 상위 5개 뉴스만 사용
            content = news["content"][:500]  # 각 뉴스당 500자 제한
            final_score = news.get("final_score", 0.0)
            time_weight = news.get("time_weight", 1.0)

            # 날짜 정보 추가
            date_info = ""
            metadata = news.get("metadata", {})
            if "date" in metadata or "published_date" in metadata:
                date_str = metadata.get("date") or metadata.get("published_date")
                date_info = f" ({date_str[:10]})"

            news_contents.append(f"[점수: {final_score:.2f}, 시간가중치: {time_weight:.2f}]{date_info} {content}")

        return "\n\n".join(news_contents)

    def _format_investment_opinion_text(self, opinion_data: Optional[InvestmentOpinionInfo]) -> str:
        """
        투자의견 데이터를 분석용 텍스트로 포맷팅

        Args:
            opinion_data: 투자의견 데이터

        Returns:
            str: 포맷팅된 투자의견 텍스트
        """
        if not opinion_data or not opinion_data.opinions:
            return "투자의견 정보가 없습니다."

        opinions = opinion_data.opinions[:5]  # 최근 5개만 사용
        opinion_texts = []

        for opinion in opinions:
            date = opinion.stck_bsop_date
            if len(date) == 8:  # YYYYMMDD 형식
                formatted_date = f"{date[:4]}-{date[4:6]}-{date[6:]}"
            else:
                formatted_date = date

            opinion_text = f"""
[{formatted_date}] {opinion.mbcr_name or '증권사'}
- 투자의견: {opinion.invt_opnn} (이전: {opinion.rgbf_invt_opnn})
- 목표가격: {opinion.hts_goal_prc or '0'}원
- 전일종가: {opinion.stck_prdy_clpr or '0'}원
"""
            opinion_texts.append(opinion_text.strip())

        return "\n\n".join(opinion_texts)

    def _create_analysis_prompt(self, stock_name: str, stock_code: Optional[str], news_text: str, opinion_text: str, news_count: int) -> str:
        """
        LLM 분석용 프롬프트 생성

        Args:
            stock_name: 종목명
            stock_code: 종목코드
            news_text: 뉴스 텍스트
            opinion_text: 투자의견 텍스트
            news_count: 뉴스 개수

        Returns:
            str: 완성된 프롬프트
        """
        return f"""
'{stock_name}' ({stock_code or '종목코드 미상'}) 주식에 대한 감정 분석을 수행하세요.

=== 뉴스 분석 정보 ===
{news_text}

=== 투자의견 및 목표가 정보 ===
{opinion_text}

=== 분석 요청 ===
위 뉴스와 투자의견 정보를 종합하여 다음 JSON 형식으로 감정 분석 결과를 제공하세요:

{{
    "sentiment": "positive|negative|neutral",
    "confidence": 0.0-1.0,
    "reason": "뉴스와 투자의견을 종합한 분석 근거를 한국어로 3-4문장",
    "key_factors": ["주요", "영향", "요인", "목록"],
    "news_count": {news_count}
}}

분석 지침:
1. sentiment: 뉴스 감정과 전문가 투자의견을 종합한 감정 분석
   - positive: 긍정적 뉴스 + 매수/상향 의견 또는 높은 목표가
   - negative: 부정적 뉴스 + 매도/하향 의견 또는 낮은 목표가
   - neutral: 중립적이거나 긍정/부정 요인이 상쇄
2. reason: 뉴스 내용과 전문가 투자의견을 모두 고려한 종합적 근거
3. key_factors: 뉴스와 투자의견에서 언급된 주요 요인들
4. confidence: 뉴스 품질, 투자의견 일관성, 목표가 합리성을 고려한 확신도
5. 자연스럽고 전문적인 분석 결과 제공 - 불필요한 한정 표현이나 면책 문구 없이 명확한 결론 제시
**주의사항**: 투자의견 정보가 있을 경우 뉴스와의 일치성 및 목표가 수준도 고려하여 분석하세요.
"""

    def _parse_llm_response(self, result_text: str) -> Dict[str, Any]:
        """
        LLM 응답을 JSON으로 파싱

        Args:
            result_text: LLM 원본 응답 텍스트

        Returns:
            Dict: 파싱된 분석 결과
        """
        import json

        # JSON 코드블록 제거 (```json ... ``` 형식 처리)
        if result_text.startswith("```"):
            lines = result_text.split("\n")
            if len(lines) > 2:
                result_text = "\n".join(lines[1:-1])
            result_text = result_text.replace("```json", "").replace("```", "").strip()

        return json.loads(result_text)

    async def _analyze_with_enhanced_llm(self, stock_name: str, stock_code: Optional[str], news_data: List[Dict[str, Any]], opinion_data: Optional[Dict[str, Any]]) -> Dict[str, Any]:
        """
        뉴스와 투자의견 정보를 종합한 LLM 감정 분석 수행

        Args:
            stock_name: 종목명
            stock_code: 종목코드
            news_data: 뉴스 데이터 목록
            opinion_data: 투자의견 데이터

        Returns:
            Dict: 감정 분석 결과
        """
        # 단계별로 데이터 포맷팅
        news_text = self._format_news_content(news_data)
        opinion_text = self._format_investment_opinion_text(opinion_data)
        prompt = self._create_analysis_prompt(stock_name, stock_code, news_text, opinion_text, len(news_data))

        try:
            # LLM API 호출
            loop = asyncio.get_event_loop()
            response = await loop.run_in_executor(
                None,
                lambda: self.anthropic_client.messages.create(
                    model=self.gpt_model,
                    max_tokens=1500,
                    messages=[{"role": "user", "content": prompt}]
                )
            )

            result_text = response.content[0].text.strip()
            logger.debug(f"Claude 원본 응답: {result_text}")

            # 응답 파싱
            return self._parse_llm_response(result_text)

        except Exception as e:
            logger.error(f"LLM 분석 실패 ({stock_name}): {e}")
            logger.debug(f"파싱 실패한 응답: {result_text if 'result_text' in locals() else 'N/A'}")
            return {
                "sentiment": "neutral",
                "confidence": 0.0,
                "reason": "분석 처리 중 오류가 발생했습니다.",
                "key_factors": [],
                "news_count": len(news_data)
            }