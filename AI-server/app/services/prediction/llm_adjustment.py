import json
from typing import List, Dict, Any

import asyncio
import logging
from openai import OpenAI

from app.core.config import settings

class LLMAdjustmentService:
    """LLM을 사용한 뉴스 기반 예측값 조정 서비스"""
    
    def __init__(self):
        self.settings = settings

        # GMS API 클라이언트 설정
        self.client = OpenAI(
            api_key=self.settings.GMS_API_KEY,  
            base_url=self.settings.GMS_BASE_URL 
        )

        self.model_name = self.settings.OPENAI_GPT_MODEL
    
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
        LLM 분석을 위한 프롬프트 생성 (4개 레벨 뉴스 활용)
        
        Args:
            predictions: 예측 데이터
            news_data: 4개 레벨 뉴스 데이터
            stock_codes: 종목 코드
            
        Returns:
            str: LLM 프롬프트
        """
        news_levels = news_data.get("levels", [])
        news_id = news_data.get("news_id", 0)

        condensed_levels = []
        for level_data in news_levels:
            condensed_levels.append({
                "level": level_data.get("level", 0),
                "title": level_data.get("title", "")[:60],
                "sentiment": level_data.get("sentiment", "neutral"),
                "summary": (level_data.get("summary") or level_data.get("content", ""))[:160]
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
            "task": "뉴스 내용을 기반으로 주식 예측값을 조정해주세요.",
            "analysis_focus": [
                "뉴스의 긍정적/부정적 sentiment 분석",
                "게임 관련 뉴스가 주식에 미치는 영향도 평가",
                "전체적인 시장 분위기 파악"
            ],
            "adjustment_strategy": "뉴스의 sentiment에 따라 적절한 조정값을 적용하되, 너무 급격한 변화는 피해주세요. 일반적으로 -0.1 ~ +0.1 범위 내에서 조정하고, 매우 중요한 뉴스의 경우에만 -0.2 ~ +0.2 범위까지 사용하세요.",
            "rules": {
                "ratio_range": [-0.3, 0.3],
                "impact_guidelines": "매우 긍정적: +0.1~+0.3 | 긍정적: +0.05~+0.1 | 중립: -0.02~+0.02 | 부정적: -0.05~-0.1 | 매우 부정적: -0.1~-0.3",
                "ohlc_constraints": "OHLC 관계 유지: High >= max(Open,Close,Low), Low <= min(Open,Close,High)",
                "stability": "기존 예측값의 전체적인 패턴을 크게 왜곡하지 않도록 주의"
            },
            "response_schema": {
                "adjustments": [
                    {
                        "stock_code": "종목코드",
                        "adjustment_ratio": "조정비율(-0.3~0.3 범위의 소수)"
                    }
                ]
            }
        }

        prompt_payload = {
            "news_id": news_id,
            "news_levels": condensed_levels,
            "predictions": compact_predictions,
            "instruction": instruction
        }

        return (
            "뉴스 sentiment 분석으로 주식 예측 조정:\n"
            "- 긍정 뉴스: +0.05~+0.3 조정\n"
            "- 부정 뉴스: -0.05~-0.3 조정\n"
            "- 중립: -0.02~+0.02\n"
            "JSON만 응답:\n"
            + json.dumps(prompt_payload, ensure_ascii=False)
        )
    
    async def _call_llm_async(self, prompt: str) -> str:
        """
        OpenAI LLM 비동기 호출 (JSON 모드 사용)
        
        Args:
            prompt: 분석 프롬프트
            
        Returns:
            str: LLM JSON 응답
        """
        loop = asyncio.get_event_loop()

        def _sync_call():
            try:
                response = self.client.chat.completions.create(
                    model=self.model_name,  
                    messages=[
                        {
                            "role": "developer", 
                            "content": "Answer in Korean and provide JSON response only."
                        },
                        {
                            "role": "user",
                            "content": prompt
                        }
                    ],
                    response_format={"type": "json_object"},
                )

                if response.choices and len(response.choices) > 0:
                    message_content = response.choices[0].message.content
                    if message_content:
                        return message_content

                logging.warning("OpenAI 응답이 비어있음")
                return '{"adjustments": []}'

            except Exception as e:
                logging.error(f"OpenAI 모델 호출 실패 - 모델: {self.model_name}, 오류: {e}")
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
            parsed_data = json.loads(response)

            adjustments = parsed_data.get("adjustments")
            if not isinstance(adjustments, list):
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
                if not -0.3 <= ratio <= 0.3:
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

            pred_data["open"] = open_adjusted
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

