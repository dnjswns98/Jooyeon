import asyncio
from typing import Dict, Any, List, Optional
from anthropic import Anthropic
import chromadb
from chromadb.config import Settings
from loguru import logger
from app.core.config import settings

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

    async def analyze_stock_sentiment(self, stock_name: str, stock_code: Optional[str] = None) -> Dict[str, Any]:
        """
        특정 주식에 대한 뉴스 기반 감정 분석

        Args:
            stock_name: 종목명
            stock_code: 종목코드 (선택적)

        Returns:
            Dict: 감정 분석 결과
        """
        try:
            news_data = await self._get_relevant_news(stock_name, stock_code)

            if not news_data:
                return {
                    "sentiment": "neutral",
                    "confidence": 0.0,
                    "reason": "관련 뉴스를 찾을 수 없습니다.",
                    "news_count": 0
                }

            analysis_result = await self._analyze_with_llm(stock_name, news_data)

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

    async def _analyze_with_llm(self, stock_name: str, news_data: List[Dict[str, Any]]) -> Dict[str, Any]:

        # 뉴스 내용 정리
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

        news_text = "\n\n".join(news_contents)

        prompt = f"""
다음은 '{stock_name}' 관련 최근 뉴스들입니다. 이를 분석하여 주식에 대한 감정을 평가하고 JSON 형태로 응답하세요.

=== 뉴스 내용 ===
{news_text}

=== 분석 요청 ===
위 뉴스들을 종합하여 '{stock_name}' 주식에 대한 시장 심리를 분석하세요.

응답 형식:
{{
    "sentiment": "positive|negative|neutral",
    "confidence": 0.0-1.0,
    "reason": "분석 근거를 한국어로 2-3문장",
    "key_factors": ["주요", "영향", "요인", "목록"],
    "news_count": {len(news_data)}
}}

분석 기준:
- positive: 주가 상승 요인이 더 많거나 긍정적 뉴스가 우세
- negative: 주가 하락 요인이나 부정적 뉴스가 우세
- neutral: 긍정/부정 요인이 균형적이거나 중립적
- confidence: 분석의 확신도 (뉴스 품질, 관련성, 일관성 고려)
- reason: 결론에 도달한 주요 근거를 간단명료하게
"""

        try:
            loop = asyncio.get_event_loop()
            response = await loop.run_in_executor(
                None,
                lambda: self.anthropic_client.messages.create(
                    model=self.gpt_model,
                    max_tokens=1024,
                    messages=[{"role": "user", "content": prompt}]
                )
            )

            result_text = response.content[0].text.strip()
            logger.debug(f"Claude 원본 응답: {result_text}")

            import json

            # JSON 코드블록 제거 (```json ... ``` 형식 처리)
            if result_text.startswith("```"):
                lines = result_text.split("\n")
                if len(lines) > 2:
                    result_text = "\n".join(lines[1:-1])
                result_text = result_text.replace("```json", "").replace("```", "").strip()

            analysis_result = json.loads(result_text)
            return analysis_result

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