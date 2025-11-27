import json
import random
from typing import List, Dict, Any

import asyncio
import logging
from anthropic import Anthropic

from app.core.config import settings

class LLMAdjustmentService:
    """LLM을 사용한 뉴스 기반 예측값 조정 서비스"""

    def __init__(self):
        self.settings = settings

        # Anthropic API 클라이언트 설정
        self.client = Anthropic(
            api_key=self.settings.GMS_API_KEY,
            base_url=self.settings.GMS_CLAUDE_URL
        )

        self.model_name = self.settings.CLAUDE_MODEL
    
    async def adjust_predictions(
        self,
        predictions: List[Dict[str, Any]],
        news_data: Dict[str, Any],
        stock_codes: List[str]
    ) -> List[Dict[str, Any]]:
        """
        뉴스 내용을 반영하여 예측값 조정
        
        Args:
            predictions: GRU 모델 예측 결과
            news_data: 뉴스 데이터
            stock_codes: 종목 코드 리스트
            
        Returns:
            List[Dict]: 조정된 예측 결과
        """
        try:

            # 1. LLM 분석을 위한 프롬프트 생성
            prompt = self._create_adjustment_prompt(
                predictions, news_data, stock_codes
            )

            # 2. OpenAI LLM 호출
            response = await self._call_llm_async(prompt)
            
            # 3. LLM 응답 파싱
            adjustments = self._parse_llm_response(response)
            
            # 4. 예측값에 조정 적용
            adjusted_predictions = self._apply_adjustments(
                predictions, adjustments
            )
            
            return adjusted_predictions
            
        except Exception as e:
            logging.error(f"LLM 조정 실패: {e}")
            return predictions
    
    def _create_adjustment_prompt(
        self,
        predictions: List[Dict[str, Any]],
        news_data: Dict[str, Any],
        stock_codes: List[str]
    ) -> str:
        """
        개선된 LLM 분석 프롬프트 생성 (status 필드 활용)

        Args:
            predictions: 예측 데이터
            news_data: 그룹 ID로 조회된 뉴스 데이터 (status 필드 포함)
            stock_codes: 종목 코드

        Returns:
            str: 구조화된 LLM 프롬프트
        """
        news_items = news_data.get("news", [])
        group_id = news_data.get("group_id", 0)

        # 뉴스 데이터 구조화 (status를 sentiment_score로 변환)
        structured_news = []
        for news_item in news_items:
            status = news_item.get("status", "neutral").lower()
            # status를 sentiment_score로 변환
            if status == "neutral":
                sentiment_score = random.uniform(-0.2, 0.2)
            else:
                sentiment_score = {
                    "positive": 0.7,
                    "negative": -0.7
                }.get(status, 0.0)

            structured_news.append({
                "title": news_item.get("title", ""),
                "summary": news_item.get("summary", ""),
                "company": news_item.get("company", ""),
                "sector": news_item.get("sector", ""),
                "status": status,
                "sentiment_score": sentiment_score
            })

        # 종목 정보 압축
        compact_predictions = []
        for pred, code in zip(predictions, stock_codes):
            pred_data = pred.get("prediction", {})
            compact_predictions.append({
                "stock_code": code,
                "open": round(float(pred_data.get("open", 0.0)), 4),
                "high": round(float(pred_data.get("high", 0.0)), 4),
                "low": round(float(pred_data.get("low", 0.0)), 4),
                "close": round(float(pred_data.get("close", 0.0)), 4),
            })

        # 구조화된 분석 지침
        analysis_guide = {
            "분석_절차": [
                "1단계: 각 뉴스의 sentiment_score 확인 (이미 제공됨)",
                "2단계: 뉴스-종목 관련성 레벨 분류 (1~4단계)",
                "3단계: 공식 적용하여 조정값 계산",
                "4단계: -0.08~+0.08 범위 내 최종 값 결정"
            ],
            "관련성_분류_기준": {
                "레벨1_직접관련": {
                    "조건": "뉴스에서 기업명/브랜드 직접 언급",
                    "가중치": 1.0,
                    "예시": "삼성전자 신제품 출시 → 삼성전자(005930)"
                },
                "레벨2_섹터관련": {
                    "조건": "동일 업종/섹터 정책/트렌드 변화",
                    "가중치": 0.6,
                    "예시": "반도체 규제 → 반도체 관련 모든 종목"
                },
                "레벨3_간접관련": {
                    "조건": "공급망/경쟁사/거시경제 영향",
                    "가중치": 0.3,
                    "예시": "원자재 가격 상승 → 제조업 종목들"
                },
                "레벨4_무관": {
                    "조건": "뉴스와 관련성 낮음",
                    "가중치": 0.1,
                    "예시": "부동산 뉴스 → IT 종목"
                }
            },
            "계산_공식": "최종조정값 = sentiment_score × 관련성_가중치 × 기준값(0.08)",
            "계산_예시": {
                "예시1": "긍정뉴스(0.7) × 직접관련(1.0) × 0.08 = 0.056",
                "예시2": "부정뉴스(-0.7) × 섹터관련(0.6) × 0.08 = -0.034",
                "예시3": "중립뉴스(랜덤 -0.2~+0.2) × 간접관련(0.3) × 0.08 = 랜덤값"
            },
            "조정_범위_검증": "모든 adjustment_ratio는 -0.08 ~ +0.08 범위 준수",
            "출력_형식": {
                "adjustments": [
                    {
                        "stock_code": "종목코드",
                        "adjustment_ratio": "계산된_조정값"
                    }
                ]
            }
        }

        prompt_data = {
            "group_id": group_id,
            "news": structured_news,
            "predictions": compact_predictions,
            "analysis_guide": analysis_guide
        }

        return (
            "뉴스 데이터를 체계적으로 분석하여 주식 예측값을 조정하세요.\n\n"
            "핵심 지침:\n"
            "• sentiment_score는 이미 제공됨 (positive: 0.7, negative: -0.7, neutral: 랜덤 -0.2~+0.2)\n"
            "• 관련성 레벨을 정확히 분류하고 가중치 적용\n"
            "• 수학적 공식을 엄격히 준수: sentiment_score × 관련성_가중치 × 0.08\n"
            "• 모든 조정값은 -0.08 ~ +0.08 범위 내 유지\n\n"
            "분석 단계:\n"
            "1. 각 뉴스의 sentiment_score 확인\n"
            "2. 종목별 관련성 레벨 분류 (1=직접, 2=섹터, 3=간접, 4=무관)\n"
            "3. 공식 적용: sentiment × 가중치 × 0.08\n"
            "4. 최종 조정값 결정 및 범위 검증\n\n"
            f"분석 데이터:\n{json.dumps(prompt_data, ensure_ascii=False, indent=2)}\n\n"
            "반드시 다음 JSON 형식으로만 응답하세요:\n"
            '{"adjustments": [{"stock_code": "종목코드", "adjustment_ratio": 조정값}]}'
        )
    
    async def _call_llm_async(self, prompt: str) -> str:
        """
        Claude LLM 비동기 호출 (Anthropic SDK 사용)

        Args:
            prompt: 분석 프롬프트

        Returns:
            str: LLM JSON 응답
        """
        loop = asyncio.get_event_loop()

        def _sync_call():
            try:
                logging.info(f"Claude API 호출 시작 - 모델: {self.model_name}")

                response = self.client.messages.create(
                    model=self.model_name,
                    max_tokens=1024,
                    messages=[
                        {
                            "role": "user",
                            "content": prompt
                        }
                    ]
                )

                logging.info(f"Claude API 응답 받음 - 상태: 성공")

                # 응답 구조 검증
                if not response:
                    logging.error("Claude 응답 객체가 None")
                    return '{"adjustments": []}'

                if not hasattr(response, 'content') or not response.content:
                    logging.error("Claude 응답에 content가 없음")
                    return '{"adjustments": []}'

                if len(response.content) == 0:
                    logging.error("Claude 응답 content가 비어있음")
                    return '{"adjustments": []}'

                # 첫 번째 콘텐츠 블록 검증
                first_content = response.content[0]
                if not hasattr(first_content, 'text') or not first_content.text:
                    logging.error("Claude 응답 첫 번째 블록에 text가 없음")
                    return '{"adjustments": []}'

                message_content = first_content.text
                logging.info(f"Claude 원본 응답 길이: {len(message_content)}")
                logging.debug(f"Claude 원본 응답: {message_content[:500]}")

                # 최소한의 전처리만 수행 (상세한 처리는 _clean_response_for_json에서)
                content = message_content.strip()

                if not content:
                    logging.error("Claude 응답이 공백만 포함")
                    return '{"adjustments": []}'

                return content

            except Exception as e:
                logging.error(f"Claude 모델 호출 실패 - 모델: {self.model_name}, 오류: {str(e)}, 타입: {type(e).__name__}")
                return '{"adjustments": []}'

        try:
            response = await loop.run_in_executor(None, _sync_call)
            logging.info(f"Claude API 호출 완료 - 응답 길이: {len(response) if response else 0}")
            return response
        except Exception as e:
            logging.error(f"Claude 비동기 호출 실패: {str(e)}, 타입: {type(e).__name__}")
            return '{"adjustments": []}'
    
    def _parse_llm_response(self, response: str) -> Dict[str, Any]:
        """
        LLM 응답 파싱 (JSON 모드로 단순화)

        Args:
            response: LLM JSON 응답

        Returns:
            Dict: 파싱된 조정 데이터
        """
        try:
            # 응답 유효성 체크
            if not response or not response.strip():
                logging.error("LLM 응답이 비어있음")
                return {"adjustments": []}

            logging.info(f"LLM 원본 응답 길이: {len(response)}")
            logging.info(f"LLM 원본 응답 (처음 500자): {response[:500]}")

            # JSON 파싱 전 전처리
            cleaned_response = self._clean_response_for_json(response)

            if not cleaned_response or not cleaned_response.strip():
                logging.error("응답 정제 후에도 비어있음")
                return {"adjustments": []}

            logging.info(f"정제된 응답: {cleaned_response}")

            # JSON 파싱 시도
            parsed_data = json.loads(cleaned_response)
            logging.info(f"파싱된 데이터: {parsed_data}")

            adjustments = parsed_data.get("adjustments")
            if not isinstance(adjustments, list):
                logging.error(f"adjustments가 리스트가 아님: {type(adjustments)}, 값: {adjustments}")
                return {"adjustments": []}

            clean_adjustments = []
            for adj in adjustments:
                stock_code = adj.get("stock_code")
                ratio = adj.get("adjustment_ratio", 0.0)
                if stock_code is None:
                    continue
                try:
                    ratio = float(ratio)
                except (TypeError, ValueError):
                    ratio = 0.0
                if not -0.08 <= ratio <= 0.08:
                    logging.warning(f"조정 비율이 범위를 벗어남: {ratio}, 0으로 설정")
                    ratio = 0.0
                clean_adjustments.append({
                    "stock_code": stock_code,
                    "adjustment_ratio": ratio,
                })

            return {"adjustments": clean_adjustments}

        except json.JSONDecodeError as e:
            logging.error(f"LLM 응답 JSON 파싱 실패 (응답: '{response[:200] if response else 'None'}'): {e}")
            return {"adjustments": []}
        except Exception as e:
            logging.error(f"LLM 응답 처리 실패 (응답: '{response[:200] if response else 'None'}'): {e}")
            return {"adjustments": []}

    def _clean_response_for_json(self, response: str) -> str:
        """
        LLM 응답을 JSON 파싱이 가능하도록 정제

        Args:
            response: 원본 LLM 응답

        Returns:
            str: 정제된 JSON 문자열
        """
        if not response:
            return ""

        content = response.strip()

        # 빈 응답 체크
        if not content:
            logging.warning("응답이 비어있거나 공백만 포함")
            return ""

        # 코드블록 제거 (```json ... ``` 또는 ``` ... ```)
        if content.startswith("```"):
            lines = content.split("\n")
            if len(lines) >= 3:
                # 첫 번째와 마지막 줄 제거 (``` 줄들)
                content = "\n".join(lines[1:-1])
            else:
                # 잘못된 코드블록 형태
                content = content.replace("```json", "").replace("```", "")

        # 기타 마크다운 형태 정제
        content = content.replace("```json", "").replace("```", "").strip()

        # 줄바꿈과 불필요한 공백 정제
        content = content.strip()

        # JSON이 아닌 텍스트가 앞뒤에 있는 경우 JSON 부분만 추출
        content = self._extract_json_from_text(content)

        return content

    def _extract_json_from_text(self, text: str) -> str:
        """
        텍스트에서 JSON 객체를 추출

        Args:
            text: 원본 텍스트

        Returns:
            str: 추출된 JSON 문자열
        """
        # { 로 시작하는 JSON 찾기
        start_idx = text.find('{')
        if start_idx == -1:
            logging.warning("JSON 시작 문자 '{'를 찾을 수 없음")
            return text

        # 마지막 } 찾기
        end_idx = text.rfind('}')
        if end_idx == -1 or end_idx <= start_idx:
            logging.warning("JSON 끝 문자 '}'를 찾을 수 없음")
            return text

        # JSON 부분만 추출
        json_part = text[start_idx:end_idx + 1]

        logging.info(f"추출된 JSON 부분: {json_part[:200]}...")
        return json_part

    def _apply_adjustments(
        self,
        predictions: List[Dict[str, Any]],
        adjustments: Dict[str, Any]
    ) -> List[Dict[str, Any]]:
        """
        OHLC 논리를 보장하면서 예측값에 LLM 조정 적용

        Args:
            predictions: 원본 예측값
            adjustments: LLM 조정 데이터

        Returns:
            List[Dict]: OHLC 규칙이 보장된 조정 예측값
        """
        adjusted_predictions = []
        adjustment_map = {
            adj["stock_code"]: adj["adjustment_ratio"]
            for adj in adjustments.get("adjustments", [])
        }

        for prediction in predictions:
            stock_code = prediction["stock_code"]
            adjustment_ratio = adjustment_map.get(stock_code, 0.0)

            # 원본 OHLC 값 추출
            pred_data = prediction["prediction"].copy()
            original_open = pred_data.get("open", 0.0)
            original_high = pred_data.get("high", 0.0)
            original_low = pred_data.get("low", 0.0)
            original_close = pred_data.get("close", 0.0)

            # Close 기준으로 조정 및 최소 변화량 보장
            close_adjusted = original_close * (1 + adjustment_ratio)
            close_adjusted = self._ensure_minimum_change(original_close, close_adjusted)

            # Close의 실제 변화 비율 계산
            actual_ratio = (close_adjusted / original_close) - 1 if original_close != 0 else 0

            # 동일한 비율을 다른 값들에 적용
            open_adjusted = original_open * (1 + actual_ratio)
            high_candidate = original_high * (1 + actual_ratio)
            low_candidate = original_low * (1 + actual_ratio)

            # OHLC 관계 보장
            high_final = max(high_candidate, open_adjusted, close_adjusted)
            low_final = min(low_candidate, open_adjusted, close_adjusted)

            pred_data["open"] = original_open
            pred_data["high"] = high_final
            pred_data["low"] = low_final
            pred_data["close"] = close_adjusted


            adjusted_prediction = prediction.copy()
            adjusted_prediction["prediction"] = pred_data
            adjusted_prediction["llm_adjustment"] = {
                "ratio": adjustment_ratio,
                "actual_ratio": actual_ratio,  
                "ohlc_validated": True
            }
            adjusted_predictions.append(adjusted_prediction)

        return adjusted_predictions

    def _ensure_minimum_change(
        self,
        original_value: float,
        adjusted_value: float,
        min_change: float = 100.0,
    ) -> float:
        """최소 변화량 보장 """
        change = abs(adjusted_value - original_value)

        if 0 < change <= min_change:
            direction = 1 if adjusted_value > original_value else -1
            return original_value + (direction * min_change)

        return adjusted_value

