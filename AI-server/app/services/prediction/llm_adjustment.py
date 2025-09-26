import json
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
        LLM 분석을 위한 프롬프트 생성 (group_id로 조회된 뉴스 활용)
        
        Args:
            predictions: 예측 데이터
            news_data: 그룹 ID로 조회된 뉴스 데이터
            stock_codes: 종목 코드
            
        Returns:
            str: LLM 프롬프트
        """
        news_items = news_data.get("news", [])
        group_id = news_data.get("group_id", 0)

        condensed_news = []
        for news_item in news_items:
            condensed_news.append({
                "title": news_item.get("title", ""),
                "summary": news_item.get("summary", ""),
                "company": news_item.get("company", ""),
                "sector": news_item.get("sector", "")
            })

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

        instruction = {
            "task": "뉴스 1개당 가장 관련있는 종목 또는 섹터 4개만 조정하세요.",
            "rules": [
                "생각하고 진행",
                "뉴스와 직접 관련된 종목 또는 섹터들만 조정 (4개만 조정, -0.08 ~ +0.08 범위)",
                "관련없는 종목은 0.03으로 설정",
                "각 종목별로 서로 다른 일중 변동폭을 설정하여 high-low 스프레드를 다양화",
                "일부 종목은 큰 변동폭(high-low 차이 8~10%), 일부는 작은 변동폭(4~5%)으로 차별화",
                "뉴스 민감도가 높은 종목은 변동폭을 크게, 안정적인 종목은 변동폭을 작게 설정"
            ],
            "response_format": {
                "adjustments": [
                    {
                        "stock_code": "종목코드",
                        "adjustment_ratio": "조정비율 (관련없으면 0.0)"
                    }
                ]
            }
        }

        prompt_payload = {
            "group_id": group_id,
            "news": condensed_news,
            "predictions": compact_predictions,
            "instruction": instruction
        }

        return (
            "뉴스 내용을 분석하여 종목 또는 섹터 4개만 조정하세요.\n"
            "긍정 뉴스면 +0.05~+0.08, 부정 뉴스면 -0.05~-0.08, 관련없으면 +0.03 or - 0.03\n"
            "중요: 각 종목마다 서로 다른 일중 변동폭을 가지도록 high-low 스프레드를 차별화하세요.\n"
            "변동성이 큰 종목은 8-10% 변동폭, 안정적인 종목은 4-5% 변동폭으로 설정\n"
            "다음 형식으로만 응답하세요:\n"
            '{"adjustments": [{"stock_code": "종목코드", "adjustment_ratio": 조정값}]}\n\n'
            f"분석할 데이터:\n{json.dumps(prompt_payload, ensure_ascii=False)}"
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

                if response.content and len(response.content) > 0:
                    message_content = response.content[0].text
                    if message_content:
                        logging.debug(f"Claude 원본 응답: {message_content}")

                        # JSON 코드블록 제거 처리
                        content = message_content.strip()
                        if content.startswith("```"):
                            lines = content.split("\n")
                            if len(lines) > 2:
                                content = "\n".join(lines[1:-1])
                            content = content.replace("```json", "").replace("```", "").strip()

                        return content

                logging.warning("Claude 응답이 비어있음")
                return '{"adjustments": []}'

            except Exception as e:
                logging.error(f"Claude 모델 호출 실패 - 모델: {self.model_name}, 오류: {e}")
                return '{"adjustments": []}'

        response = await loop.run_in_executor(None, _sync_call)
        return response
    
    def _parse_llm_response(self, response: str) -> Dict[str, Any]:
        """
        LLM 응답 파싱 (JSON 모드로 단순화)
        
        Args:
            response: LLM JSON 응답
            
        Returns:
            Dict: 파싱된 조정 데이터
        """
        try:
            logging.info(f"LLM 원본 응답: {response}")
            parsed_data = json.loads(response)
            logging.info(f"파싱된 데이터: {parsed_data}")

            adjustments = parsed_data.get("adjustments")
            if not isinstance(adjustments, list):
                logging.error(f"adjustments가 리스트가 아님: {type(adjustments)}, 값: {adjustments}")
                raise ValueError("adjustments 리스트가 필요합니다")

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
            logging.error(f"LLM 응답 JSON 파싱 실패: {e}")
            return {"adjustments": []}
        except Exception as e:
            logging.error(f"LLM 응답 처리 실패: {e}")
            return {"adjustments": []}
    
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

