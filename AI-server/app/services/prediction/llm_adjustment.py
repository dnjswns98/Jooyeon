import google.generativeai as genai
from typing import List, Dict, Any
import json
import asyncio
import logging
from app.core.config import settings

class LLMAdjustmentService:
    """Gemini LLM을 사용한 뉴스 기반 예측값 조정 서비스"""
    
    def __init__(self):
        self.settings = settings
        self._configure_genai()
    
    def _configure_genai(self):
        """Gemini API 설정 - JSON 모드 포함"""
        genai.configure(api_key=self.settings.GEMINI_API_KEY)
        
        # JSON 응답을 위한 생성 설정
        generation_config = genai.GenerationConfig(
            response_mime_type="application/json",
            temperature=0.1  # 일관된 응답을 위해 낮은 temperature 설정
        )
        
        self.model = genai.GenerativeModel(
            self.settings.GEMINI_MODEL,
            generation_config=generation_config
        )
    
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
            
            # 2. Gemini LLM 호출
            response = await self._call_gemini_async(prompt)
            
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
        
        prompt = f"""
주식 시장 뉴스 분석 및 예측 조정 (게임 뉴스 ID: {news_id})

**4개 레벨 뉴스 정보:**
"""
        
        # 4개 레벨 뉴스를 모두 포함
        for level_data in news_levels:
            level = level_data.get("level", 0)
            title = level_data.get("title", "")
            content = level_data.get("content", "")
            sentiment = level_data.get("sentiment", "neutral")
            summary = level_data.get("summary", "")
            
            prompt += f"""
**레벨 {level} 뉴스:**
- 제목: {title}
- 감정: {sentiment}
- 요약: {summary}
- 내용: {content[:300]}{"..." if len(content) > 300 else ""}
"""
        
        prompt += f"""

**현재 AI 예측값:**
"""
        
        # 예측값 정보 추가
        for i, (pred, code) in enumerate(zip(predictions, stock_codes)):
            pred_data = pred.get("prediction", {})
            prompt += f"- {code}: Open={pred_data.get('open', 0):.2f}, High={pred_data.get('high', 0):.2f}, Low={pred_data.get('low', 0):.2f}, Close={pred_data.get('close', 0):.2f}\n"
        
        prompt += """

**요청 사항:**
1. 위 4개 레벨 뉴스를 종합적으로 분석하여 각 종목에 미치는 영향을 평가해주세요
2. 레벨1(포괄적) → 레벨4(상세)까지의 정보를 모두 고려하여 조정 비율을 제안해주세요
3. 조정 비율은 -20% ~ +20% 범위 내에서 제안해주세요
4. 각 레벨별 뉴스의 감정분석 결과도 함께 고려해주세요

**응답 형식:**
반드시 다음 JSON 스키마를 따라 응답해주세요:
{
  "analysis": "4개 레벨 뉴스 종합 분석 요약",
  "level_impact": {
    "level_1": "레벨1 뉴스 영향 분석",
    "level_2": "레벨2 뉴스 영향 분석", 
    "level_3": "레벨3 뉴스 영향 분석",
    "level_4": "레벨4 뉴스 영향 분석"
  },
  "adjustments": [
    {
      "stock_code": "종목코드",
      "adjustment_ratio": 0.05,
      "reason": "4개 레벨 종합 조정 이유"
    }
  ]
}
"""
        
        return prompt
    
    async def _call_gemini_async(self, prompt: str) -> str:
        """
        Gemini LLM 비동기 호출 (JSON 모드 사용)
        
        Args:
            prompt: 분석 프롬프트
            
        Returns:
            str: LLM JSON 응답
        """
        loop = asyncio.get_event_loop()
        
        def _sync_call():
            try:
                # JSON 모드로 설정된 모델 사용
                response = self.model.generate_content(prompt)
                return response.text
            except Exception as e:
                logging.error(f"Gemini API 호출 실패: {e}")
                # 기본 JSON 응답 반환
                return '{"analysis": "LLM 호출 실패", "adjustments": []}'
        
        # 동기 함수를 비동기로 실행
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
            # JSON 모드 사용으로 응답 자체가 JSON 문자열
            parsed_data = json.loads(response)
            
            # 필수 필드 검증
            if "analysis" not in parsed_data or "adjustments" not in parsed_data:
                raise ValueError("필수 필드가 누락되었습니다")
            
            # level_impact 필드는 선택사항 (없으면 경고 로그만)
            if "level_impact" not in parsed_data:
                import logging
                logging.warning("LLM 응답에 level_impact 필드가 없습니다")
                
            # adjustment_ratio 범위 검증 (-0.2 ~ 0.2)
            for adj in parsed_data.get("adjustments", []):
                if "adjustment_ratio" in adj:
                    ratio = adj["adjustment_ratio"]
                    if not -0.2 <= ratio <= 0.2:
                        logging.warning(f"조정 비율이 범위를 벗어남: {ratio}, 0으로 설정")
                        adj["adjustment_ratio"] = 0.0
            
            return parsed_data
            
        except json.JSONDecodeError as e:
            logging.error(f"LLM 응답 JSON 파싱 실패: {e}")
            return {"analysis": "JSON 파싱 실패", "adjustments": []}
        except Exception as e:
            logging.error(f"LLM 응답 처리 실패: {e}")
            return {"analysis": "응답 처리 실패", "adjustments": []}
    
    def _apply_adjustments(
        self,
        predictions: List[Dict[str, Any]],
        adjustments: Dict[str, Any]
    ) -> List[Dict[str, Any]]:
        """
        예측값에 LLM 조정 적용
        
        Args:
            predictions: 원본 예측값
            adjustments: LLM 조정 데이터
            
        Returns:
            List[Dict]: 조정된 예측값
        """
        adjusted_predictions = []
        adjustment_map = {
            adj["stock_code"]: adj["adjustment_ratio"] 
            for adj in adjustments.get("adjustments", [])
        }
        
        for prediction in predictions:
            stock_code = prediction["stock_code"]
            adjustment_ratio = adjustment_map.get(stock_code, 0.0)
            
            # 조정 비율 적용
            pred_data = prediction["prediction"].copy()
            for key in ["open", "high", "low", "close"]:
                if key in pred_data:
                    original_value = pred_data[key]
                    adjusted_value = original_value * (1 + adjustment_ratio)
                    pred_data[key] = adjusted_value
            
            adjusted_prediction = prediction.copy()
            adjusted_prediction["prediction"] = pred_data
            adjusted_prediction["llm_adjustment"] = {
                "ratio": adjustment_ratio,
                "reason": next(
                    (adj["reason"] for adj in adjustments.get("adjustments", []) 
                     if adj["stock_code"] == stock_code),
                    "조정 없음"
                )
            }
            
            adjusted_predictions.append(adjusted_prediction)
        
        return adjusted_predictions