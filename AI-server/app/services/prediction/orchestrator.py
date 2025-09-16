from typing import Dict, List, Any
import asyncio
import time

from loguru import logger

from app.models.prediction.request_models import PredictionRequest
from app.services.prediction.gru_engine import GRUEngine
from app.services.prediction.news_service import NewsService
from app.services.prediction.llm_adjustment import LLMAdjustmentService

class PredictionOrchestrator:
    """예측 프로세스 전체를 관리하는 오케스트레이터"""
    
    def __init__(self):
        self.gru_engine = GRUEngine()
        self.news_service = NewsService()
        self.llm_service = LLMAdjustmentService()
    
    async def predict(self, request: PredictionRequest, mode: str) -> Dict[str, Any]:
        """
        주식 예측 메인 프로세스
        
        Args:
            request: API 요청 데이터
            mode: 예측 모드 ("single" | "multi")
            
        Returns:
            Dict: 예측 결과
        """
        # PydanticRequest를 딕셔너리로 변환
        request_data = {
            "news": request.news,
            "stock": {code: {"value": info.value} for code, info in request.stock.items()}
        }
        
        start_ts = time.perf_counter()
        logger.info(
            "PredictionOrchestrator 처리 시작(mode={}, news={}, stocks={})",
            mode,
            len(request_data["news"]),
            len(request_data["stock"]),
        )

        if mode == "single":
            result = await self._predict_single_day(request_data)
        else:
            result = await self._predict_multiple_days(request_data)

        elapsed = (time.perf_counter() - start_ts) * 1000
        logger.info(
            "PredictionOrchestrator 처리 완료(mode={}): {:.3f} ms",
            mode,
            elapsed,
        )
        return result
    
    async def _predict_single_day(self, request_data: Dict) -> Dict[str, Any]:
        """
        단일 날짜 예측 (1개 뉴스)
        
        Process:
        1. 뉴스 조회
        2. GRU 예측 (22개 종목)
        3. LLM 조정
        4. 결과 포맷팅
        """
        news_id = request_data["news"][0]
        
        # 1. 뉴스 데이터 조회
        stage_start = time.perf_counter()
        logger.debug("단일 예측 - 뉴스 조회 시작(news_id={})", news_id)
        news_data = await self.news_service.get_news_by_id(news_id)
        logger.debug(
            "단일 예측 - 뉴스 조회 완료(news_id={}): {:.3f} ms",
            news_id,
            (time.perf_counter() - stage_start) * 1000,
        )
        
        # 2. 병렬 GRU 예측 (22개 종목)
        stage_start = time.perf_counter()
        logger.debug("단일 예측 - GRU 추론 시작(stocks={})", len(request_data["stock"]))
        prediction_tasks = []
        for stock_code, stock_data in request_data["stock"].items():
            task = self.gru_engine.predict_next_day(
                stock_code=stock_code,
                ohlc_data=stock_data["value"]
            )
            prediction_tasks.append(task)
        
        raw_predictions = await asyncio.gather(*prediction_tasks)
        logger.debug(
            "단일 예측 - GRU 추론 완료(stocks={}): {:.3f} ms",
            len(raw_predictions),
            (time.perf_counter() - stage_start) * 1000,
        )
        
        # 3. LLM을 통한 뉴스 반영 조정
        stage_start = time.perf_counter()
        logger.debug("단일 예측 - LLM 조정 시작")
        adjusted_predictions = await self.llm_service.adjust_predictions(
            predictions=raw_predictions,
            news_data=news_data,
            stock_codes=list(request_data["stock"].keys())
        )
        logger.debug(
            "단일 예측 - LLM 조정 완료: {:.3f} ms",
            (time.perf_counter() - stage_start) * 1000,
        )
        
        # 4. 결과 포맷팅
        return self._format_single_day_result(adjusted_predictions)
    
    async def _predict_multiple_days(self, request_data: Dict) -> Dict[str, Any]:
        """
        연속 날짜 예측 (10개 뉴스) - 병렬 처리 성능 개선
        
        Process:
        1. 10일간 반복
        2. 각 날마다 뉴스 조회 및 병렬 GRU 예측 및 LLM 조정
        3. 다음 입력 데이터 업데이트
        4. 10일 결과 집계
        """
        current_stock_data = {code: info["value"] for code, info in request_data["stock"].items()}
        all_predictions = []
        stock_codes = list(request_data["stock"].keys())
        
        for day_idx, news_id in enumerate(request_data["news"]):
            logger.info("연속 예측 진행: {}/{}일", day_idx + 1, len(request_data["news"]))
            
            # 1. 단일 뉴스 조회
            stage_start = time.perf_counter()
            logger.debug("연속 예측 - 뉴스 조회 시작(day={}, news_id={})", day_idx + 1, news_id)
            news_data = await self.news_service.get_news_by_id(news_id)
            logger.debug(
                "연속 예측 - 뉴스 조회 완료(day={}, news_id={}): {:.3f} ms",
                day_idx + 1,
                news_id,
                (time.perf_counter() - stage_start) * 1000,
            )
            
            # 2. 단일 예측 (22개 종목 병렬 처리)
            stage_start = time.perf_counter()
            logger.debug(
                "연속 예측 - GRU 추론 시작(day={}, stocks={})",
                day_idx + 1,
                len(stock_codes),
            )
            prediction_tasks = []
            for stock_code in stock_codes:
                task = self.gru_engine.predict_next_day(
                    stock_code=stock_code,
                    ohlc_data=current_stock_data[stock_code]
                )
                prediction_tasks.append(task)
            
            # 병렬로 모든 종목 예측 수행
            raw_predictions = await asyncio.gather(*prediction_tasks)
            logger.debug(
                "연속 예측 - GRU 추론 완료(day={}, stocks={}): {:.3f} ms",
                day_idx + 1,
                len(raw_predictions),
                (time.perf_counter() - stage_start) * 1000,
            )
            
            # 3. LLM 조정
            stage_start = time.perf_counter()
            logger.debug("연속 예측 - LLM 조정 시작(day={})", day_idx + 1)
            adjusted_predictions = await self.llm_service.adjust_predictions(
                predictions=raw_predictions,
                news_data=news_data,
                stock_codes=stock_codes
            )
            logger.debug(
                "연속 예측 - LLM 조정 완료(day={}): {:.3f} ms",
                day_idx + 1,
                (time.perf_counter() - stage_start) * 1000,
            )
            
            all_predictions.append(adjusted_predictions)
            
            # 4. 다음 입력 데이터 업데이트 (마지막 날 제외)
            if day_idx < len(request_data["news"]) - 1:
                stage_start = time.perf_counter()
                current_stock_data = self._update_stock_data_for_next_day(
                    current_stock_data, adjusted_predictions
                )
                logger.debug(
                    "연속 예측 - 입력 업데이트 완료(day={}): {:.3f} ms",
                    day_idx + 1,
                    (time.perf_counter() - stage_start) * 1000,
                )
        
        return self._format_multi_day_result(all_predictions)
    
    def _format_single_day_result(self, predictions: List[Dict[str, Any]]) -> Dict[str, Any]:
        """단일 예측 결과를API 응답 형식으로 변환"""
        return {
            "success": True,
            "prediction_type": "single", 
            "predicted_days": 1,
            "total_stocks": len(predictions),
            "next_day": predictions,
            "metadata": {
            }
        }
    
    def _format_multi_day_result(self, all_predictions: List[List[Dict[str, Any]]]) -> Dict[str, Any]:
        """연중 예측 결과를API 응답 형식으로 변환"""
        multi_day_dict = {}
        for day_idx, day_predictions in enumerate(all_predictions, 1):
            multi_day_dict[f"day_{day_idx}"] = day_predictions
        
        return {
            "success": True,
            "prediction_type": "multi",
            "predicted_days": len(all_predictions),
            "total_stocks": len(all_predictions[0]) if all_predictions else 0,
            "multi_day": multi_day_dict,
            "metadata": {
            }
        }
    
    def _update_stock_data_for_next_day(
        self,
        current_data: Dict[str, List[Dict[str, float]]], 
        predictions: List[Dict[str, Any]]
    ) -> Dict[str, List[Dict[str, float]]]:
        """예측 결과를다음입력 데이터로 업데이트"""
        prediction_map = {p["stock_code"]: p["prediction"] for p in predictions}
        updated_data = {}
        
        for stock_code, ohlc_list in current_data.items():
            if stock_code in prediction_map:
                # 가상래데이터거고 예측 추정
                new_ohlc_list = ohlc_list[1:]  # 첫번째 값 제거
                new_prediction = prediction_map[stock_code]
                new_ohlc_list.append({
                    "open": new_prediction["open"],
                    "high": new_prediction["high"], 
                    "low": new_prediction["low"],
                    "close": new_prediction["close"]
                })
                updated_data[stock_code] = new_ohlc_list
            else:
                updated_data[stock_code] = ohlc_list  
                
        return updated_data
    
    async def predict_game_format(self, request_data: Dict, mode: str) -> Dict[str, Any]:
        """
        Game Backend 형식 요청을 직접 처리하는 예측 메서드
        
        Args:
            request_data: 게임 형식으로 변환된 요청 데이터
            mode: 예측 모드 ("single" | "multi")
            
        Returns:
            Dict: 예측 결과
        """
        start_ts = time.perf_counter()
        logger.debug("Game 형식 예측 시작(mode={})", mode)
        try:
            if mode == "single":
                result = await self._predict_single_day(request_data)
            else:
                result = await self._predict_multiple_days(request_data)
            
            return result
        finally:
            # 예측 완료 후 메모리 정리
            self.gru_engine.cleanup_memory()
            logger.debug(
                "Game 형식 예측 종료(mode={}): {:.3f} ms",
                mode,
                (time.perf_counter() - start_ts) * 1000,
            )
    
    def cleanup_resources(self):
        """
        PredictionOrchestrator 리소스 정리
        애플리케이션 종료 시 호출
        """
        try:
            # GRU 엔진 메모리 정리
            if hasattr(self, 'gru_engine'):
                self.gru_engine.cleanup_memory()
            
            # ChromaDB 클라이언트 정리 (필요 시)
            if hasattr(self, 'news_service') and hasattr(self.news_service, 'client'):
                self.news_service.client = None
                
            import logging
            logging.info("PredictionOrchestrator 리소스 정리 완료")
            
        except Exception as e:
            import logging
            logging.warning(f"리소스 정리 중 오류 발생: {e}")
    

