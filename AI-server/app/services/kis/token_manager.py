import asyncio
import os
import yaml
from datetime import datetime, timedelta
from typing import Optional, Dict, Any
from pathlib import Path
import aiofiles
from loguru import logger
import httpx
from app.core.config import settings

class KISTokenManager:
    def __init__(self):
        self.config_root = Path.home() / "KIS" / "config"
        self.config_root.mkdir(parents=True, exist_ok=True)
        self.token_file = self.config_root / f"KIS{datetime.today().strftime('%Y%m%d')}.yml"
        self._token_cache = {}
        self._token_lock = asyncio.Lock()

        # KIS API 설정
        self.base_url = settings.KIS_BASE_URL
        self.token_url = settings.KIS_TOKEN_URL

    async def get_valid_token(self) -> Optional[str]:
        """유효한 토큰 반환 (자동 갱신 포함)"""
        async with self._token_lock:
            # 임시 토큰이 설정되어 있으면 우선 사용
            if settings.KIS_TEMP_TOKEN and settings.KIS_TEMP_TOKEN.strip():
                logger.info("임시 토큰 사용 중 (디버깅 모드)")
                return settings.KIS_TEMP_TOKEN.strip()

            cache_key = "prod"

            # 캐시된 토큰 확인
            if cache_key in self._token_cache:
                token_info = self._token_cache[cache_key]
                if token_info["expires_at"] > datetime.now():
                    return token_info["token"]

            # 파일에서 토큰 읽기
            token = await self._read_token_from_file()
            if token:
                return token

            # 토큰이 없거나 만료된 경우 새로 발급
            return await self._issue_new_token()

    async def _read_token_from_file(self) -> Optional[str]:
        """파일에서 저장된 토큰 읽기"""
        try:
            if not self.token_file.exists():
                return None

            async with aiofiles.open(self.token_file, 'r', encoding='utf-8') as f:
                content = await f.read()

            token_data = yaml.safe_load(content)
            if not token_data:
                return None

            exp_dt = token_data.get("valid-date")
            if not exp_dt:
                return None

            # 만료 시간 확인
            if isinstance(exp_dt, str):
                exp_dt = datetime.strptime(exp_dt, "%Y-%m-%d %H:%M:%S")

            if exp_dt > datetime.now():
                return token_data.get("token")

            return None

        except Exception as e:
            logger.error(f"토큰 파일 읽기 실패: {e}")
            return None

    async def _issue_new_token(self) -> Optional[str]:
        """새로운 토큰 발급"""
        try:
            # API 키 선택 (환경변수에서 로드)
            app_key = settings.KIS_APP_KEY
            app_secret = settings.KIS_APP_SECRET

            # API 키 유효성 검사
            if not app_key or not app_secret:
                logger.error("KIS API 키가 설정되지 않음")
                return None

            # 토큰 발급 요청
            headers = {
                "Content-Type": "application/json",
                "User-Agent": "Mozilla/5.0"
            }

            body = {
                "grant_type": "client_credentials",
                "appkey": app_key,
                "appsecret": app_secret
            }

            async with httpx.AsyncClient(timeout=30.0) as client:
                response = await client.post(
                    f"{self.base_url}{self.token_url}",
                    headers=headers,
                    json=body
                )

            if response.status_code != 200:
                logger.error(f"토큰 발급 실패 (Status: {response.status_code}): {response.text}")
                return None

            token_response = response.json()
            logger.debug(f"KIS 토큰 API 전체 응답: {token_response}")

            # KIS API 공식 응답 구조에 따른 검증
            if "access_token" not in token_response:
                # 에러 메시지 추출 (다양한 필드 시도)
                error_msg = (
                    token_response.get("error_description") or
                    token_response.get("error") or
                    token_response.get("message") or
                    f"토큰 발급 실패 - 응답에 access_token 없음"
                )
                logger.error(f"토큰 발급 오류: {error_msg}")
                logger.error(f"전체 응답: {token_response}")
                return None

            # KIS API 공식 응답 구조에서 토큰 정보 추출
            access_token = token_response["access_token"]
            expires_in = token_response.get("expires_in", 86400)  # 기본 24시간
            token_type = token_response.get("token_type", "Bearer")

            logger.info(f"토큰 발급 성공 - 타입: {token_type}, 만료시간: {expires_in}초")

            # access_token_token_expired 필드가 있으면 로깅
            if "access_token_token_expired" in token_response:
                logger.info(f"토큰 만료 일시: {token_response['access_token_token_expired']}")

            # 만료 시간 계산 (현재 시간 + expires_in 초)
            expires_at = datetime.now() + timedelta(seconds=expires_in)

            # 토큰 저장
            await self._save_token(access_token, expires_at)

            # 캐시 업데이트
            self._token_cache["prod"] = {
                "token": access_token,
                "expires_at": expires_at
            }

            logger.info(f"토큰 발급 성공 (만료: {expires_at})")
            return access_token

        except Exception as e:
            logger.error(f"토큰 발급 중 예외 발생: {e}")
            return None

    async def _save_token(self, token: str, expires_at: datetime):
        """토큰을 파일에 저장"""
        token_data = {
            "token": token,
            "valid-date": expires_at
        }

        async with aiofiles.open(self.token_file, 'w', encoding='utf-8') as f:
            await f.write(yaml.dump(token_data, allow_unicode=True))

    async def clear_cached_tokens(self):
        """캐시된 토큰과 파일 토큰 모두 삭제"""
        try:
            # 메모리 캐시 초기화
            self._token_cache = {}
            logger.info("메모리 토큰 캐시 초기화")

            # 토큰 파일 삭제
            if self.token_file.exists():
                self.token_file.unlink()
                logger.info(f"토큰 파일 삭제: {self.token_file}")

            logger.info("모든 토큰 캐시가 초기화되었습니다")

        except Exception as e:
            logger.error(f"토큰 캐시 초기화 실패: {e}")

    async def force_refresh_token(self) -> Optional[str]:
        """강제로 토큰을 새로 발급받기"""
        try:
            logger.info("강제 토큰 갱신 시작...")

            # 기존 토큰 캐시 삭제
            await self.clear_cached_tokens()

            # 새 토큰 발급
            new_token = await self._issue_new_token()

            if new_token:
                logger.info("강제 토큰 갱신 성공")
            else:
                logger.error("강제 토큰 갱신 실패")

            return new_token

        except Exception as e:
            logger.error(f"강제 토큰 갱신 중 예외: {e}")
            return None

    async def validate_token(self, token: str) -> bool:
        """
        토큰 유효성 검증 (실제 API 호출로 테스트)

        Args:
            token: 검증할 토큰

        Returns:
            bool: 토큰이 유효하면 True, 그렇지 않으면 False
        """
        try:
            # 간단한 API 호출로 토큰 유효성 테스트 (현재가 조회)
            test_stock_code = settings.KIS_TEST_STOCK_CODE
            url = f"{self.base_url}{settings.KIS_CURRENT_PRICE_URL}"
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
                "FID_COND_MRKT_DIV_CODE": "J",
                "FID_INPUT_ISCD": test_stock_code
            }

            async with httpx.AsyncClient(timeout=10.0) as client:
                response = await client.get(url, headers=headers, params=params)

            # 응답 검증
            if response.status_code == 200:
                result = response.json()
                if result.get("rt_cd") == "0":
                    logger.info("토큰 유효성 검증 성공")
                    return True
                else:
                    logger.warning(f"토큰 유효하지만 API 응답 오류: {result.get('msg1')}")
                    return False
            else:
                logger.warning(f"토큰 유효성 검증 실패 (Status: {response.status_code})")
                return False

        except Exception as e:
            logger.error(f"토큰 유효성 검증 중 예외: {e}")
            return False

    async def get_token_info(self, token: str) -> Dict[str, Any]:
        """
        토큰 정보 분석 (JWT 디코딩 없이 기본 정보만)

        Args:
            token: 분석할 토큰

        Returns:
            Dict: 토큰 기본 정보
        """
        try:
            import base64
            import json

            # JWT 토큰 파싱 시도 (간단한 디코딩만, 서명 검증 안함)
            if not token or not token.startswith("eyJ"):
                return {"valid_format": False, "error": "JWT 형식이 아님"}

            # JWT 파싱
            parts = token.split(".")
            if len(parts) != 3:
                return {"valid_format": False, "error": "JWT 구조가 올바르지 않음"}

            # 페이로드 디코딩
            payload_part = parts[1]
            # Base64 패딩 조정
            payload_part += "=" * (-len(payload_part) % 4)

            payload = base64.urlsafe_b64decode(payload_part)
            payload_data = json.loads(payload.decode())

            # 만료시간 확인
            exp = payload_data.get("exp")
            iat = payload_data.get("iat")

            token_info = {
                "valid_format": True,
                "issued_at": datetime.fromtimestamp(iat).isoformat() if iat else None,
                "expires_at": datetime.fromtimestamp(exp).isoformat() if exp else None,
                "is_expired": datetime.now().timestamp() > exp if exp else None,
                "remaining_hours": (exp - datetime.now().timestamp()) / 3600 if exp else None
            }

            return token_info

        except Exception as e:
            logger.debug(f"토큰 정보 분석 실패: {e}")
            return {"valid_format": False, "error": str(e)}

