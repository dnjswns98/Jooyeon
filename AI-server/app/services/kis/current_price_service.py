import asyncio
import httpx
from typing import Dict, Any, Optional, List
from datetime import datetime, timedelta
from loguru import logger
import pandas as pd
from .token_manager import KISTokenManager
from app.core.config import settings

class CurrentPriceService:
    def __init__(self):
        self.token_manager = KISTokenManager()
        self._price_cache = {}
        self._cache_ttl = settings.KIS_PRICE_CACHE_TTL

    async def get_current_price(self, stock_code: str) -> Optional[Dict[str, Any]]:
        """주식 현재가 조회"""
        try:
            # 캐시 확인
            cache_key = stock_code
            cached_data = self._get_cached_price(cache_key)
            if cached_data:
                return cached_data

            # API 호출
            price_data = await self._fetch_price_from_api(stock_code)
            if price_data:
                # 캐시 저장
                self._cache_price(cache_key, price_data)
                return price_data

            return None

        except Exception as e:
            logger.error(f"현재가 조회 실패 ({stock_code}): {e}")
            return None

    async def get_multiple_prices(self, stock_codes: List[str]) -> Dict[str, Optional[Dict[str, Any]]]:
        """여러 종목 현재가 조회"""
        tasks = []
        for code in stock_codes:
            task = self.get_current_price(code)
            tasks.append(task)

        results = await asyncio.gather(*tasks, return_exceptions=True)

        price_data = {}
        for i, result in enumerate(results):
            stock_code = stock_codes[i]
            if isinstance(result, Exception):
                logger.error(f"종목 {stock_code} 조회 실패: {result}")
                price_data[stock_code] = None
            else:
                price_data[stock_code] = result

        return price_data

    def _get_cached_price(self, cache_key: str) -> Optional[Dict[str, Any]]:
        """캐시된 가격 정보 반환"""
        if cache_key in self._price_cache:
            cached_item = self._price_cache[cache_key]
            if cached_item["expires_at"] > datetime.now():
                return cached_item["data"]

        return None

    def _cache_price(self, cache_key: str, price_data: Dict[str, Any]):
        """가격 정보 캐싱"""
        self._price_cache[cache_key] = {
            "data": price_data,
            "expires_at": datetime.now() + timedelta(seconds=self._cache_ttl)
        }

    async def _fetch_price_from_api(self, stock_code: str) -> Optional[Dict[str, Any]]:
        """KIS API에서 현재가 조회"""
        try:
            # 토큰 취득
            token = await self.token_manager.get_valid_token()
            if not token:
                logger.error("유효한 토큰을 얻을 수 없습니다")
                return None

            # API 호출 설정
            url = f"{settings.KIS_BASE_URL}{settings.KIS_CURRENT_PRICE_URL}"
            tr_id = "FHKST01010100"

            # API 키 선택
            app_key = settings.KIS_APP_KEY
            app_secret = settings.KIS_APP_SECRET

            headers = {
                "Content-Type": "application/json",
                "Authorization": f"Bearer {token}",
                "appkey": app_key,
                "appsecret": app_secret,
                "tr_id": tr_id,
                "custtype": "P"
            }

            params = {
                "FID_COND_MRKT_DIV_CODE": "J",  # KRX 시장
                "FID_INPUT_ISCD": stock_code
            }

            async with httpx.AsyncClient(timeout=10.0) as client:
                response = await client.get(url, headers=headers, params=params)

            if response.status_code != 200:
                logger.error(f"API 호출 실패 (Status: {response.status_code}): {response.text}")
                return None

            result = response.json()

            # 응답 검증
            if result.get("rt_cd") != "0":
                logger.error(f"API 응답 오류 ({stock_code}): {result.get('msg1')}")
                return None

            # 데이터 정규화
            return self._normalize_price_data(result.get("output", {}), stock_code)

        except Exception as e:
            logger.error(f"API 호출 중 예외 ({stock_code}): {e}")
            return None

    def _normalize_price_data(self, raw_data: Dict[str, Any], stock_code: str) -> Dict[str, Any]:
        """API 응답 데이터를 정규화된 형태로 변환"""
        try:
            return {
                "stock_code": stock_code,
                "current_price": int(raw_data.get("stck_prpr", 0)),  # 현재가
                "change_amount": int(raw_data.get("prdy_vrss", 0)),  # 전일대비
                "change_rate": float(raw_data.get("prdy_ctrt", 0.0)),  # 전일대비율
                "change_sign": raw_data.get("prdy_vrss_sign", "3"),  # 부호 (1:상한, 2:상승, 3:보합, 4:하한, 5:하락)
                "volume": int(raw_data.get("acml_vol", 0)),  # 누적거래량
                "trade_amount": int(raw_data.get("acml_tr_pbmn", 0)),  # 누적거래대금
                "open_price": int(raw_data.get("stck_oprc", 0)),  # 시가
                "high_price": int(raw_data.get("stck_hgpr", 0)),  # 최고가
                "low_price": int(raw_data.get("stck_lwpr", 0)),  # 최저가
                "per": float(raw_data.get("per", 0.0)),  # PER
                "pbr": float(raw_data.get("pbr", 0.0)),  # PBR
                "market_cap": int(raw_data.get("hts_avls", 0)),  # 시가총액
                "updated_at": datetime.now().isoformat()
            }
        except Exception as e:
            logger.error(f"데이터 정규화 실패 ({stock_code}): {e}")
            return {}

