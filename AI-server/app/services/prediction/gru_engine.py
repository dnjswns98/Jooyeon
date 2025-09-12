import torch
import torch.amp as amp
import numpy as np
import joblib
import logging
import gc
from typing import List, Dict, Any
from app.core.config import settings
from app.models.prediction.gru_model import MultiStockGRUReturns, create_model_from_config

class GRUEngine:
    """실제 훈련된 GRU 모델을 사용한 주식 수익률 예측 엔진"""
    
    def __init__(self):
        self.settings = settings
        self.model = None
        self.scaler_x = None  # 입력 스케일러 (수익률)
        self.scaler_y = None  # 출력 스케일러 (수익률)
        self.config = None
        self.device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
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
                    weights_only=True  # 보안을 위해 weights_only=True 사용
                )
                self.model.load_state_dict(state_dict)
            except TypeError:
                # 구 버전 PyTorch 호환성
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
        """수익률을 실제 OHLC 가격으로 변환"""
        high_return, low_return, open_return, close_return = returns
        
        return {
            "high": last_ohlc["high"] * (1 + high_return / 100),
            "low": last_ohlc["low"] * (1 + low_return / 100), 
            "open": last_ohlc["open"] * (1 + open_return / 100),
            "close": last_ohlc["close"] * (1 + close_return / 100)
        }
    
    def _validate_ohlc_data(self, ohlc_data: List[Dict[str, float]]) -> bool:
        """OHLC 데이터 유효성 검사 강화"""
        if len(ohlc_data) != 10:
            raise ValueError(f"정확히 10일의 데이터가 필요합니다. 현재: {len(ohlc_data)}일")
        
        for i, day in enumerate(ohlc_data):
            required_keys = ['open', 'high', 'low', 'close']
            missing_keys = [k for k in required_keys if k not in day]
            if missing_keys:
                raise ValueError(f"Day {i+1}: 누락된 키 {missing_keys}")
                
            # OHLC 논리 검증
            if not (day['low'] <= day['open'] <= day['high'] and 
                    day['low'] <= day['close'] <= day['high']):
                raise ValueError(f"Day {i+1}: OHLC 논리 오류")
                
            # 가격이 양수인지 확인
            if any(price <= 0 for price in [day['open'], day['high'], day['low'], day['close']]):
                raise ValueError(f"Day {i+1}: 가격은 0보다 커야 합니다")
        
        return True

    @torch.inference_mode()  # no_grad()보다 빠름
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
        try:
            # 0. 데이터 유효성 검증
            self._validate_ohlc_data(ohlc_data)
            
            # 1. OHLC를 수익률로 변환
            returns_data = self._convert_ohlc_to_returns(ohlc_data)
            
            # 2. 수익률 데이터 전처리 (정규화)
            processed_data = self._preprocess_returns_data(returns_data)
            
            # 3. 모델 입력 형태로 변환
            model_input = self._prepare_model_input(processed_data)
            
            # 4. GRU 모델 추론 (수익률 예측) - AMP 추론 모드 활용
            with torch.amp.autocast('cuda', dtype=torch.float16, enabled=self.device.type == 'cuda'):
                prediction = self.model(model_input)
                prediction = prediction.detach().cpu().numpy()
            
            # 5. 수익률 예측 결과 역정규화
            predicted_returns = self._postprocess_prediction(prediction)
            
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
    
    def _preprocess_returns_data(self, returns_data: np.ndarray) -> np.ndarray:
        """
        수익률 데이터 전처리
        
        Args:
            returns_data: 수익률 데이터 (9, 4) - 10일 OHLC에서 9일 수익률 생성
            
        Returns:
            np.ndarray: 정규화된 수익률 데이터 (9, 4)
        """
        # 입력 스케일러를 사용한 정규화 (수익률 기반)
        normalized_data = self.scaler_x.transform(returns_data)
        
        return normalized_data
    
    def _prepare_model_input(self, data: np.ndarray) -> torch.Tensor:
        """
        GRU 모델 입력 형태로 변환
        
        Args:
            data: 전처리된 수익률 데이터 (9, 4)
            
        Returns:
            torch.Tensor: 모델 입력 텐서 (1, 9, 4)
        """
        # 배치 차원 추가
        tensor_data = torch.FloatTensor(data).unsqueeze(0)
        return tensor_data.to(self.device)
    
    def _postprocess_prediction(self, prediction: np.ndarray) -> np.ndarray:
        """
        예측 결과 후처리 (역정규화)
        
        Args:
            prediction: 모델 예측값
            
        Returns:
            np.ndarray: 실제 OHLC 값
        """
        # 출력 스케일러로 역정규화
        denormalized = self.scaler_y.inverse_transform(prediction.reshape(1, -1))
        return denormalized.flatten()
    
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
            # CUDA 캐시 정리 (GPU 사용 시)
            if torch.cuda.is_available() and self.device.type == 'cuda':
                torch.cuda.empty_cache()
                logging.debug("CUDA 메모리 캐시 정리 완료")
            
            # Python 가비지 컬렉션 강제 실행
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
            # __del__에서는 예외를 발생시키지 않음
            pass