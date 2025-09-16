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
        self.client = OpenAI(api_key=self.settings.OPENAI_API_KEY)

        self.model_name = self.settings.OPENAI_GPT_MODEL
        self.temperature = 0.1
    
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
            # 실패 시 원본 예측값 반환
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
            "task": "CRITICAL MARKET ANALYSIS: Apply STRONG adjustments based on comprehensive OHLC pattern analysis and news impact.",
            "analysis_focus": [
                "Gap signals from open vs previous close patterns",
                "Momentum strength from high-low spread analysis",
                "Market sentiment from OHLC closing patterns",
                "News impact severity on price volatility"
            ],
            "adjustment_strategy": "Be AGGRESSIVE for significant news. Apply SUBSTANTIAL ratios (±0.2 to ±0.5) when news clearly indicates major market impact. Conservative small adjustments miss real market movements.",
            "rules": {
                "ratio_range": [-0.5, 0.5],
                "impact_guidelines": "Strong positive news: +0.3 to +0.5 | Moderate positive: +0.1 to +0.3 | Neutral: -0.05 to +0.05 | Moderate negative: -0.1 to -0.3 | Strong negative: -0.3 to -0.5",
                "ohlc_constraints": "Maintain High>=max(Open,Close,Low) and Low<=min(Open,Close,High)",
                "required_outputs": "Return every stock_code with meaningful adjustment_ratio reflecting true market impact"
            },
            "response_schema": {
                "adjustments": [
                    {
                        "stock_code": "code",
                        "adjustment_ratio": "decimal"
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
            "You are an EXPERT financial analyst specializing in rapid market movements and news impact analysis. "
            "Analyze the COMPLETE OHLC patterns alongside multi-level news data to determine REAL market impact. "
            "Apply BOLD adjustments that reflect how markets actually move - small adjustments indicate you're being too conservative. "
            "Focus on the TOTAL picture: news severity + OHLC momentum + market sentiment. "
            "Respond strictly with JSON matching the response_schema (no extra text).\n"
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
                response = self.client.responses.create(
                    model=self.model_name,
                    input=prompt,
                    temperature=self.temperature,
                    response_format={"type": "json_object"},
                )
                if response.output and response.output[0].content:
                    return response.output[0].content[0].text
                return '{"adjustments": []}'
            except Exception as e:
                logging.error(f"OpenAI 모델 호출 실패: {e}")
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
                if not -0.5 <= ratio <= 0.5:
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

            # 기준가격(Close) 기반 조정
            close_adjusted = original_close * (1 + adjustment_ratio)

            # 다른 값들은 Close 기준으로 비례 조정
            high_adjusted = max(original_high * (1 + adjustment_ratio), close_adjusted)
            low_adjusted = min(original_low * (1 + adjustment_ratio), close_adjusted)
            open_adjusted = original_open * (1 + adjustment_ratio)

            # OHLC 논리 최종 검증 및 보정
            high_final = max(high_adjusted, low_adjusted, open_adjusted, close_adjusted)
            low_final = min(high_adjusted, low_adjusted, open_adjusted, close_adjusted)

            # 조정된 값 적용
            pred_data["open"] = open_adjusted
            pred_data["high"] = high_final
            pred_data["low"] = low_final
            pred_data["close"] = close_adjusted

            # OHLC 규칙 검증 (디버깅용 - 운영시 제거 가능)
            try:
                assert pred_data["high"] >= pred_data["open"], f"High < Open: {stock_code}"
                assert pred_data["high"] >= pred_data["close"], f"High < Close: {stock_code}"
                assert pred_data["high"] >= pred_data["low"], f"High < Low: {stock_code}"
                assert pred_data["low"] <= pred_data["open"], f"Low > Open: {stock_code}"
                assert pred_data["low"] <= pred_data["close"], f"Low > Close: {stock_code}"
            except AssertionError as e:
                logging.warning(f"OHLC 규칙 위반 감지 및 자동 보정: {e}")

            adjusted_prediction = prediction.copy()
            adjusted_prediction["prediction"] = pred_data
            adjusted_prediction["llm_adjustment"] = {
                "ratio": adjustment_ratio,
                "ohlc_validated": True
            }

            adjusted_predictions.append(adjusted_prediction)
        
        return adjusted_predictions
