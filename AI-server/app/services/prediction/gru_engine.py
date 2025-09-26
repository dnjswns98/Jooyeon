import torch
import torch.amp as amp
import numpy as np
import joblib
import logging
import gc
import time
from typing import List, Dict, Any

import pandas as pd
from loguru import logger

from app.core.config import settings
from app.models.prediction.gru_model import MultiStockGRUReturns, create_model_from_config

class GRUEngine:
    """실제 훈련된 GRU 모델을 사용한 주식 수익률 예측 엔진"""
    
    def __init__(self, volatility_scale_factor: float = 3.0):
        self.settings = settings
        self.model = None
        self.scaler_x = None
        self.scaler_y = None
        self.config = None
        self.device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
        # 🎯 변화율 조정 파라미터 추가
        self.volatility_scale_factor = volatility_scale_factor
        self._load_model()
    
    def _load_model(self):
        """실제 훈련된 GRU 모델과 스케일러들 로드"""
        try:
            # 1. 설정 파일 로드 (config.joblib)
            self.config = joblib.load(self.settings.GRU_CONFIG_PATH)
            
            # 2. 모델 구조 생성 (실제 훈련 파라미터 사용)
            self.model = create_model_from_config(self.config)
            
            # 3. 훈련된 가중치 로드 (best_model.pth)
            try:
                state_dict = torch.load(
                    self.settings.GRU_MODEL_PATH, 
                    map_location=self.device,
                    weights_only=True  
                )
                self.model.load_state_dict(state_dict)
            except TypeError:
                state_dict = torch.load(self.settings.GRU_MODEL_PATH, map_location=self.device)
                self.model.load_state_dict(state_dict)
            
            self.model.to(self.device)
            self.model.eval()
            
            # 4. 스케일러들 로드 (RobustScaler)
            self.scaler_x = joblib.load(self.settings.GRU_SCALER_X_PATH)  # 입력용
            self.scaler_y = joblib.load(self.settings.GRU_SCALER_Y_PATH)  # 출력용
                
            import logging
            logging.info(f"GRU 모델 로드 완료: {self.device}")
            logging.info(f"모델 구조: {self.model.get_model_info()}")
            logging.info(f"훈련 기간: {self.config.get('start_date')} ~ {self.config.get('end_date')}")
            
        except Exception as e:
            import logging
            logging.error(f"GRU 모델 로드 실패: {e}")
            raise RuntimeError(f"GRU 모델 로드 실패: {e}")
    
    def _convert_ohlc_to_returns(self, ohlc_data: List[Dict[str, float]]) -> np.ndarray:
        """OHLC 가격을 수익률로 변환 (train_code.py와 동일한 로직)"""
        if len(ohlc_data) < 2:
            raise ValueError("수익률 계산을 위해 최소 2일의 데이터가 필요합니다")
        
        returns = []
        for i in range(1, len(ohlc_data)):
            prev_day = ohlc_data[i-1]
            curr_day = ohlc_data[i]
            
            # 0으로 나누기 방지 및 안전한 수익률 계산
            high_return = self._safe_calculate_return(prev_day["high"], curr_day["high"])
            low_return = self._safe_calculate_return(prev_day["low"], curr_day["low"])
            open_return = self._safe_calculate_return(prev_day["open"], curr_day["open"])
            close_return = self._safe_calculate_return(prev_day["close"], curr_day["close"])
            
            returns.append([high_return, low_return, open_return, close_return])
        
        return np.array(returns, dtype=np.float32)
    
    def _safe_calculate_return(self, prev_price: float, curr_price: float) -> float:
        """0으로 나누기를 방지하는 안전한 수익률 계산"""
        if prev_price <= 0:
            raise ValueError(f"이전 가격이 유효하지 않습니다: {prev_price}")
        try:
            return (curr_price - prev_price) / prev_price * 100
        except (ZeroDivisionError, OverflowError) as e:
            logging.warning(f"수익률 계산 오류: prev={prev_price}, curr={curr_price}, error={e}")
            return 0.0
    
    def _convert_returns_to_ohlc(self, last_ohlc: Dict[str, float], returns: np.ndarray) -> Dict[str, float]:
        """개선된 수익률을 실제 OHLC 가격으로 변환 (다양성 증대 + OHLC 규칙 준수)"""
        high_return, low_return, open_return, close_return = returns
        prev_close = last_ohlc["close"]

        next_open = prev_close

        next_close = prev_close * (1 + close_return / 100)

        # High 계산: 양수면 상승, 음수면 기본값 사용
        if high_return >= 0:
            high_adjustment = high_return / 100
            potential_high = max(next_open, next_close) * (1 + high_adjustment)
        else:
            # 음수일 때는 Open/Close 중 큰 값을 기본으로 사용
            potential_high = max(next_open, next_close) * (1 + abs(high_return) / 200)

        # Low 계산: 음수면 하락, 양수면 기본값 사용
        if low_return <= 0:
            low_adjustment = abs(low_return) / 100
            potential_low = min(next_open, next_close) * (1 - low_adjustment)
        else:
            # 양수일 때는 Open/Close 중 작은 값을 기본으로 사용
            potential_low = min(next_open, next_close) * (1 - low_return / 200)

        # OHLC 규칙 적용 전 기본값 설정
        max_oc = max(next_open, next_close)
        min_oc = min(next_open, next_close)

        next_high = max(max_oc, potential_high)
        next_low = min(min_oc, potential_low)

        # CRITICAL: OHLC 규칙 강제 적용
        next_high = max(next_high, next_open, next_close)
        next_low = min(next_low, next_open, next_close)

        if next_high < next_low:
            logging.warning(f"OHLC 규칙 위반 감지: High={next_high:.2f} < Low={next_low:.2f}")
            # 더 작은 버퍼로 보수성 감소
            safe_range = abs(max_oc - min_oc) * 0.03  # 3% 버퍼
            if safe_range < 0.01:  # 최소 범위 보장
                safe_range = prev_close * 0.005  # 0.5%
            next_high = max_oc + safe_range
            next_low = min_oc - safe_range

        if any(price <= 0 for price in [next_open, next_high, next_low, next_close]):
            logging.error(f"음수 가격 생성: O={next_open:.3f}, H={next_high:.3f}, L={next_low:.3f}, C={next_close:.3f}")
            # 전날 가격 기반 안전값 설정
            # next_open = max(next_open, prev_close * 0.95) if next_open > 0 else prev_close * 0.95
            next_close = max(next_close, prev_close * 0.95) if next_close > 0 else prev_close * 1.05
            next_high = max(next_high, max(next_open, next_close) * 1.01)
            next_low = max(next_low, min(next_open, next_close) * 0.99)

        result = {
            "open": max(next_open, 0.01),
            "high": max(next_high, 0.01),
            "low": max(next_low, 0.01),
            "close": max(next_close, 0.01)
        }

        # 디버그 정보 (옵션)
        if abs(close_return) > 0.1:  # 0.1% 이상 변화시만 로그
            logging.debug(f"OHLC 변환: 수익률={close_return:.3f}% → Close {prev_close:.2f}→{result['close']:.2f}")

        return result
    
    def _sanitize_ohlc_day(self, day: Dict[str, float], day_index: int) -> Dict[str, float]:
        """Adjust a single OHLC entry to satisfy Open/Close within [Low, High]."""
        sanitized = day.copy()
        open_val = sanitized["open"]
        close_val = sanitized["close"]
        high_val = sanitized["high"]
        low_val = sanitized["low"]

        adjusted_high = max(high_val, open_val, close_val)
        adjusted_low = min(low_val, open_val, close_val)

        if adjusted_high != high_val or adjusted_low != low_val:
            logger.warning(
                "OHLC range adjusted (Day {}): high {:.2f} -> {:.2f}, low {:.2f} -> {:.2f}",
                day_index + 1,
                high_val,
                adjusted_high,
                low_val,
                adjusted_low,
            )
            sanitized["high"] = adjusted_high
            sanitized["low"] = adjusted_low

        return sanitized

    def _validate_ohlc_data(self, ohlc_data: List[Dict[str, float]]) -> bool:
        """Validate and coerce raw OHLC data into a consistent range."""
        if len(ohlc_data) != 10:
            raise ValueError(f"Exactly 10 days of data are required. Current: {len(ohlc_data)}")

        required_keys = ["open", "high", "low", "close"]

        for i, day in enumerate(ohlc_data):
            missing_keys = [k for k in required_keys if k not in day]
            if missing_keys:
                raise ValueError(f"Day {i + 1}: missing keys {missing_keys}")

            if any(day[k] <= 0 for k in required_keys):
                negative_keys = [k for k in required_keys if day[k] <= 0]
                raise ValueError(
                    f"Day {i + 1}: non-positive prices {negative_keys} - "
                    f"O:{day['open']:.2f}, H:{day['high']:.2f}, L:{day['low']:.2f}, C:{day['close']:.2f}"
                )

            sanitized_day = self._sanitize_ohlc_day(day, i)
            ohlc_data[i].update(sanitized_day)

            high_val = sanitized_day["high"]
            low_val = sanitized_day["low"]
            open_val = sanitized_day["open"]
            close_val = sanitized_day["close"]

            if high_val < low_val:
                raise ValueError(
                    f"Day {i + 1}: High({high_val:.2f}) < Low({low_val:.2f}) - OHLC invariant violated"
                )

            if not (low_val <= open_val <= high_val):
                raise ValueError(
                    f"Day {i + 1}: Open({open_val:.2f}) outside range - "
                    f"Low({low_val:.2f}) <= Open <= High({high_val:.2f})"
                )

            if not (low_val <= close_val <= high_val):
                raise ValueError(
                    f"Day {i + 1}: Close({close_val:.2f}) outside range - "
                    f"Low({low_val:.2f}) <= Close <= High({high_val:.2f})"
                )

        return True



    @torch.inference_mode() 
    async def predict_next_day(
        self, 
        stock_code: str, 
        ohlc_data: List[Dict[str, float]]
    ) -> Dict[str, Any]:
        """
        단일 종목의 다음날 OHLC 예측
        
        Args:
            stock_code: 종목 코드
            ohlc_data: 10일간의 OHLC 데이터
            
        Returns:
            Dict: 예측된 다음날 OHLC 값
        """
        start_ts = time.perf_counter()
        stage_start = start_ts
        try:
            # 0. 데이터 유효성 검증
            self._validate_ohlc_data(ohlc_data)
            stage_start = time.perf_counter()
            
            # 1. OHLC를 수익률로 변환
            returns_data = self._convert_ohlc_to_returns(ohlc_data)
            stage_start = time.perf_counter()
            
            # 2. 수익률 데이터 전처리 (정규화)
            processed_data = self._preprocess_returns_data(returns_data)
            stage_start = time.perf_counter()
            
            # 3. 모델 입력 형태로 변환
            model_input = self._prepare_model_input(processed_data)
            stage_start = time.perf_counter()
            
            # 4. GRU 모델 추론 (수익률 예측)
            with torch.amp.autocast('cuda', dtype=torch.float16, enabled=self.device.type == 'cuda'):
                prediction = self.model(model_input)
                prediction = prediction.detach().cpu().numpy()
            stage_start = time.perf_counter()
            
            # 5. 수익률 예측 결과 역정규화
            predicted_returns = self._postprocess_prediction(prediction)
            stage_start = time.perf_counter()
            
            # 6. 수익률을 실제 OHLC 가격으로 변환
            last_day_ohlc = ohlc_data[-1]  # 마지막 날 OHLC 데이터
            final_ohlc = self._convert_returns_to_ohlc(last_day_ohlc, predicted_returns)
            
            return {
                "stock_code": stock_code,
                "prediction": {
                    "open": float(final_ohlc["open"]),
                    "high": float(final_ohlc["high"]), 
                    "low": float(final_ohlc["low"]),
                    "close": float(final_ohlc["close"])
                },
                "confidence": self._calculate_confidence(processed_data)
            }
            
        except Exception as e:
            raise RuntimeError(f"GRU 예측 실패 ({stock_code}): {e}")
        finally:
            elapsed = time.perf_counter() - start_ts
            logger.info("GRU 예측 완료({}): {:.3f}ms", stock_code, elapsed * 1000)
    
    def _preprocess_returns_data(self, returns_data: np.ndarray) -> np.ndarray:
        """
        수익률 데이터 전처리
        
        Args:
            returns_data: 수익률 데이터 (9, 4) - 10일 OHLC에서 9일 수익률 생성
            
        Returns:
            np.ndarray: 정규화된 수익률 데이터 (9, 4)
        """
        feature_names = getattr(self.scaler_x, "feature_names_in_", None)
        data_for_scaler = returns_data
        if feature_names is not None:
            data_for_scaler = pd.DataFrame(returns_data, columns=feature_names)

        normalized_data = self.scaler_x.transform(data_for_scaler)
        return normalized_data
    
    def _prepare_model_input(self, data: np.ndarray) -> torch.Tensor:
        """
        GRU 모델 입력 형태로 변환
        
        Args:
            data: 전처리된 수익률 데이터 (9, 4)
            
        Returns:
            torch.Tensor: 모델 입력 텐서 (1, 9, 4)
        """
        tensor_data = torch.FloatTensor(data).unsqueeze(0)
        return tensor_data.to(self.device)
    
    def _postprocess_prediction(self, prediction: np.ndarray) -> np.ndarray:
        """
        예측 결과 후처리 (역정규화 + 변화율 조정)

        Args:
            prediction: 모델 예측값

        Returns:
            np.ndarray: 조정된 수익률 값
        """
        feature_names = getattr(self.scaler_y, "feature_names_in_", None)
        prediction_2d = prediction.reshape(1, -1)
        data_for_scaler = prediction_2d
        if feature_names is not None:
            data_for_scaler = pd.DataFrame(prediction_2d, columns=feature_names)

        denormalized = self.scaler_y.inverse_transform(data_for_scaler)
        if hasattr(denormalized, "to_numpy"):
            denormalized = denormalized.to_numpy()

        base_returns = denormalized.flatten()

        if self.volatility_scale_factor != 1.0:
            adjusted_returns = base_returns * self.volatility_scale_factor

            adjusted_returns = np.clip(adjusted_returns, -20.0, 20.0)  # ±20% 제한

            logging.debug(f"변화율 조정: {self.volatility_scale_factor}x 적용, "
                         f"원본: [{base_returns.min():.3f}, {base_returns.max():.3f}] "
                         f"→ 조정: [{adjusted_returns.min():.3f}, {adjusted_returns.max():.3f}]")

            return adjusted_returns

        return base_returns
    
    def _calculate_confidence(self, data: np.ndarray) -> float:
        """
        예측 신뢰도 계산
        
        Args:
            data: 입력 데이터
            
        Returns:
            float: 신뢰도 (0.0 ~ 1.0)
        """
        # 데이터 분산을 기반으로 신뢰도 계산
        variance = np.var(data)
        confidence = max(0.1, min(0.95, 1.0 - variance))
        return confidence
    
    def cleanup_memory(self):
        """
        PyTorch CUDA 메모리 캐시 정리 및 가비지 컬렉션
        메모리 누수 방지를 위한 명시적 메모리 정리
        """
        try:
            # CUDA 캐시 정리
            if torch.cuda.is_available() and self.device.type == 'cuda':
                torch.cuda.empty_cache()
                logging.debug("CUDA 메모리 캐시 정리 완료")
            
            gc.collect()
            logging.debug("가비지 컬렉션 실행 완료")
            
        except Exception as e:
            logging.warning(f"메모리 정리 중 오류 발생: {e}")
    
    def __del__(self):
        """
        GRUEngine 인스턴스 소멸 시 메모리 정리
        """
        try:
            self.cleanup_memory()
            logging.debug("GRUEngine 인스턴스 소멸 시 메모리 정리 완료")
        except:

            pass
