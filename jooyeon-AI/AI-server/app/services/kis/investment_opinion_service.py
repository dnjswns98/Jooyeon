import asyncio
import httpx
from typing import Dict, Any, Optional, List
from datetime import datetime, timedelta
from loguru import logger
from .token_manager import KISTokenManager
from .models import InvestmentOpinionInfo, InvestmentOpinionItem
from app.core.config import settings

class InvestmentOpinionService:
    def __init__(self):
        self.token_manager = KISTokenManager()
        self._opinion_cache = {}
        self._cache_ttl = settings.KIS_PRICE_CACHE_TTL * 2  # 투자의견은 더 긴 캐시 시간

    async def get_investment_opinions(
        self,
        stock_code: str,
        start_date: str,
        end_date: str
    ) -> Optional[InvestmentOpinionInfo]:
        """주식 투자의견 조회

        Args:
            stock_code: 종목코드 (ex: 005930)
            start_date: 조회 시작일 (YYYYMMDD format)
            end_date: 조회 종료일 (YYYYMMDD format)
        """
        try:
            # 캐시 확인
            cache_key = f"{stock_code}_{start_date}_{end_date}"
            cached_data = self._get_cached_opinion(cache_key)
            if cached_data:
                return cached_data

            # API 호출
            opinion_data = await self._fetch_opinions_from_api(stock_code, start_date, end_date)
            if opinion_data:
                # 캐시 저장
                self._cache_opinion(cache_key, opinion_data)
                return opinion_data

            return None

        except Exception as e:
            logger.error(f"투자의견 조회 실패 ({stock_code}, {start_date}~{end_date}): {e}")
            return None

    async def get_recent_investment_opinions(
        self,
        stock_code: str,
        days: int = 30
    ) -> Optional[InvestmentOpinionInfo]:
        """최근 N일간의 투자의견 조회

        Args:
            stock_code: 종목코드
            days: 조회 기간 (일수, 기본값: 30일)
        """
        try:
            end_date = datetime.now().strftime("%Y%m%d")
            start_date = (datetime.now() - timedelta(days=days)).strftime("%Y%m%d")

            return await self.get_investment_opinions(stock_code, start_date, end_date)

        except Exception as e:
            logger.error(f"최근 투자의견 조회 실패 ({stock_code}, {days}일): {e}")
            return None

    def _get_cached_opinion(self, cache_key: str) -> Optional[InvestmentOpinionInfo]:
        """캐시된 투자의견 정보 반환"""
        if cache_key in self._opinion_cache:
            cached_item = self._opinion_cache[cache_key]
            if cached_item["expires_at"] > datetime.now():
                return cached_item["data"]

        return None

    def _cache_opinion(self, cache_key: str, opinion_data: InvestmentOpinionInfo):
        """투자의견 정보 캐싱"""
        self._opinion_cache[cache_key] = {
            "data": opinion_data,
            "expires_at": datetime.now() + timedelta(seconds=self._cache_ttl)
        }

    async def _fetch_opinions_from_api(
        self,
        stock_code: str,
        start_date: str,
        end_date: str
    ) -> Optional[InvestmentOpinionInfo]:
        """KIS API에서 투자의견 조회"""
        try:
            # 토큰 취득
            token = await self.token_manager.get_valid_token()
            if not token:
                logger.error("유효한 토큰을 얻을 수 없습니다")
                return None

            # API 호출 설정
            url = f"{settings.KIS_BASE_URL}{settings.KIS_INVESTMENT_OPINION_URL}"
            tr_id = "FHKST663300C0"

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

            # 날짜 포맷 확인 및 변환 (API는 '00'으로 시작하는 10자리를 요구)
            formatted_start_date = f"00{start_date}" if len(start_date) == 8 else start_date
            formatted_end_date = f"00{end_date}" if len(end_date) == 8 else end_date

            params = {
                "FID_COND_MRKT_DIV_CODE": "J",  # 시장구분코드
                "FID_COND_SCR_DIV_CODE": "16633",  # 화면분류코드
                "FID_INPUT_ISCD": stock_code,
                "FID_INPUT_DATE_1": formatted_start_date,
                "FID_INPUT_DATE_2": formatted_end_date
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
            return self._normalize_opinion_data(result.get("output", []), stock_code)

        except Exception as e:
            logger.error(f"API 호출 중 예외 ({stock_code}, {start_date}~{end_date}): {e}")
            return None

    def _normalize_opinion_data(
        self,
        raw_data: List[Dict[str, Any]],
        stock_code: str
    ) -> InvestmentOpinionInfo:
        """API 응답 데이터를 정규화된 형태로 변환"""
        try:
            opinions = []
            for item in raw_data:
                opinion_item = InvestmentOpinionItem(
                    stck_bsop_date=item.get("stck_bsop_date", ""),
                    invt_opnn=item.get("invt_opnn", ""),
                    invt_opnn_cls_code=item.get("invt_opnn_cls_code", ""),
                    rgbf_invt_opnn=item.get("rgbf_invt_opnn", ""),
                    rgbf_invt_opnn_cls_code=item.get("rgbf_invt_opnn_cls_code", ""),
                    mbcr_name=item.get("mbcr_name", ""),
                    hts_goal_prc=item.get("hts_goal_prc", ""),
                    stck_prdy_clpr=item.get("stck_prdy_clpr", ""),
                    stck_nday_esdg=item.get("stck_nday_esdg", ""),
                    nday_dprt=item.get("nday_dprt", ""),
                    stft_esdg=item.get("stft_esdg", ""),
                    dprt=item.get("dprt", "")
                )
                opinions.append(opinion_item)

            return InvestmentOpinionInfo(
                stock_code=stock_code,
                opinions=opinions,
                total_count=len(opinions),
                updated_at=datetime.now().isoformat()
            )

        except Exception as e:
            logger.error(f"투자의견 데이터 정규화 실패 ({stock_code}): {e}")
            return InvestmentOpinionInfo(
                stock_code=stock_code,
                opinions=[],
                total_count=0,
                updated_at=datetime.now().isoformat()
            )