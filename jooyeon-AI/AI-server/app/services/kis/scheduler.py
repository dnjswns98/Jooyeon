import asyncio
from datetime import datetime, timedelta, time
from zoneinfo import ZoneInfo
from loguru import logger
from .token_manager import KISTokenManager
from app.core.config import settings

class KISTokenScheduler:
    def __init__(self):
        self.token_manager = KISTokenManager()
        self.is_running = False
        self._task = None

        # 한국시간 설정
        self.korea_tz = ZoneInfo("Asia/Seoul")

        # 토큰 발급 시간 설정 (새벽 2시)
        self.token_refresh_time = time(2, 0)  # 02:00 AM

        # 마지막 토큰 발급 날짜 추적
        self.last_token_refresh_date = None

    async def start(self):
        """스케줄러 시작"""
        if self.is_running:
            return

        self.is_running = True
        self._task = asyncio.create_task(self._scheduler_loop())
        logger.info("KIS 토큰 스케줄러 시작됨")

    async def stop(self):
        """스케줄러 중지"""
        if not self.is_running:
            return

        self.is_running = False
        if self._task:
            self._task.cancel()
            try:
                await self._task
            except asyncio.CancelledError:
                pass
        logger.info("KIS 토큰 스케줄러 중지됨")

    async def _scheduler_loop(self):
        """스케줄러 메인 루프"""
        logger.info(f"토큰 스케줄러 시작 - 매일 한국시간 {self.token_refresh_time.strftime('%H:%M')}에 토큰 발급")

        # 시작시 임시 토큰 상태 확인
        await self._check_temp_token_status()

        while self.is_running:
            try:
                # 임시 토큰 사용 중인지 확인
                if await self._should_skip_scheduling():
                    # 임시 토큰이 유효하면 더 긴 대기 (4시간마다 재확인)
                    logger.debug("임시 토큰 사용 중 - 스케줄링 건너뜀")
                    await asyncio.sleep(settings.TEMP_TOKEN_CHECK_INTERVAL)
                    continue

                # 현재 한국시간
                now_korea = datetime.now(self.korea_tz)

                # 토큰 발급 시간인지 확인
                if await self._should_refresh_token(now_korea):
                    logger.info("정기 토큰 발급 시간 도달")
                    await self._perform_scheduled_refresh()
                    self.last_token_refresh_date = now_korea.date()

                # 다음 체크까지 대기 시간 계산
                sleep_seconds = self._calculate_sleep_time(now_korea)
                logger.debug(f"다음 체크까지 {sleep_seconds}초 대기")

                await asyncio.sleep(sleep_seconds)

            except asyncio.CancelledError:
                break
            except Exception as e:
                logger.error(f"스케줄러 루프 오류: {e}")
                await asyncio.sleep(settings.TOKEN_VALIDATION_INTERVAL)

    async def _check_and_refresh_tokens(self):
        """토큰 확인 및 갱신"""
        try:
            # 토큰 확인
            token = await self.token_manager.get_valid_token()
            if token:
                logger.debug("토큰 유효함")
            else:
                logger.warning("토큰 갱신 실패")

        except Exception as e:
            logger.error(f"토큰 확인 중 오류: {e}")

    async def _should_refresh_token(self, current_time: datetime) -> bool:
        """토큰을 발급받을 시간인지 확인"""
        current_time_only = current_time.time()
        current_date = current_time.date()

        # 발급 시간 범위 (02:00 ~ 02:05) - 5분 윈도우
        refresh_start = self.token_refresh_time
        refresh_end = time(2, 5)  # 02:05 AM

        # 시간 범위 내에 있고, 오늘 아직 발급하지 않았으면 발급
        is_refresh_time = refresh_start <= current_time_only <= refresh_end
        is_new_day = self.last_token_refresh_date != current_date

        if is_refresh_time and is_new_day:
            return True

        return False

    async def _perform_scheduled_refresh(self):
        """정기 토큰 발급 수행"""
        try:
            logger.info("=== 정기 토큰 발급 시작 ===")

            # 기존 토큰 캐시 초기화
            await self.token_manager.clear_cached_tokens()

            # 토큰 발급
            token = await self.token_manager.force_refresh_token()
            if token:
                logger.info("✅ 토큰 발급 성공")
            else:
                logger.error("❌ 토큰 발급 실패")

            logger.info("=== 정기 토큰 발급 완료 ===")

        except Exception as e:
            logger.error(f"정기 토큰 발급 중 오류: {e}")

    def _calculate_sleep_time(self, current_time: datetime) -> int:
        """다음 체크까지의 대기시간 계산 (초)"""
        current_time_only = current_time.time()

        # 새벽 2시 이전이면 오늘 2시까지 기다림
        if current_time_only < self.token_refresh_time:
            target_datetime = current_time.replace(
                hour=self.token_refresh_time.hour,
                minute=self.token_refresh_time.minute,
                second=0,
                microsecond=0
            )
        else:
            # 새벽 2시 이후면 내일 2시까지 기다림
            next_day = current_time + timedelta(days=1)
            target_datetime = next_day.replace(
                hour=self.token_refresh_time.hour,
                minute=self.token_refresh_time.minute,
                second=0,
                microsecond=0
            )

        # 대기 시간 계산
        sleep_seconds = int((target_datetime - current_time).total_seconds())

        # 최소/최대 대기시간 제한
        return max(settings.SCHEDULER_MIN_SLEEP, min(sleep_seconds, settings.SCHEDULER_MAX_SLEEP))

    def get_next_refresh_time(self) -> str:
        """다음 토큰 발급 예정 시간 반환"""
        now_korea = datetime.now(self.korea_tz)
        current_time_only = now_korea.time()

        if current_time_only < self.token_refresh_time:
            # 오늘 발급 예정
            next_refresh = now_korea.replace(
                hour=self.token_refresh_time.hour,
                minute=self.token_refresh_time.minute,
                second=0,
                microsecond=0
            )
        else:
            # 내일 발급 예정
            tomorrow = now_korea + timedelta(days=1)
            next_refresh = tomorrow.replace(
                hour=self.token_refresh_time.hour,
                minute=self.token_refresh_time.minute,
                second=0,
                microsecond=0
            )

        return next_refresh.strftime("%Y-%m-%d %H:%M:%S %Z")

    async def _check_temp_token_status(self):
        """시작시 임시 토큰 상태 확인"""
        from app.core.config import settings

        try:
            if settings.KIS_TEMP_TOKEN and settings.KIS_TEMP_TOKEN.strip():
                temp_token = settings.KIS_TEMP_TOKEN.strip()
                logger.info("임시 토큰이 설정되어 있음 - 유효성 검증 시작")

                # 토큰 정보 확인
                token_info = await self.token_manager.get_token_info(temp_token)

                if token_info.get("valid_format"):
                    # JWT 형식이 올바르면 API 테스트
                    is_valid = await self.token_manager.validate_token(temp_token)

                    if is_valid:
                        logger.info("✅ 임시 토큰 검증 성공 - 정기 스케줄링 일시 중단")
                        if token_info.get("remaining_hours"):
                            logger.info(f"토큰 남은 시간: {token_info['remaining_hours']:.1f}시간")
                    else:
                        logger.warning("⚠️ 임시 토큰 검증 실패 - 정기 스케줄링 활성화")
                else:
                    logger.warning("⚠️ 임시 토큰 형식 오류 - 정기 스케줄링 활성화")
            else:
                logger.info("임시 토큰 없음 - 정기 스케줄링 모드")

        except Exception as e:
            logger.error(f"임시 토큰 상태 확인 중 오류: {e}")

    async def _should_skip_scheduling(self) -> bool:
        """스케줄링을 건너뛸지 결정"""
        from app.core.config import settings

        try:
            # 임시 토큰이 없으면 정상 스케줄링
            if not settings.KIS_TEMP_TOKEN or not settings.KIS_TEMP_TOKEN.strip():
                return False

            temp_token = settings.KIS_TEMP_TOKEN.strip()

            # 토큰 정보 확인 (만료 여부 체크)
            token_info = await self.token_manager.get_token_info(temp_token)

            if not token_info.get("valid_format"):
                logger.info("임시 토큰 형식 오류 - 정기 스케줄링 활성화")
                return False

            # 만료 확인
            if token_info.get("is_expired"):
                logger.info("임시 토큰 만료됨 - 정기 스케줄링 활성화")
                return False

            # 남은 시간이 2시간 미만이면 정기 스케줄링 준비
            remaining_hours = token_info.get("remaining_hours", 0)
            if remaining_hours < 2:
                logger.info(f"임시 토큰 만료 임박 ({remaining_hours:.1f}시간) - 정기 스케줄링 활성화")
                return False

            # 정기적으로 API 테스트 (4시간마다)
            current_hour = datetime.now().hour
            if current_hour % 4 == 0 and datetime.now().minute < 5:
                is_valid = await self.token_manager.validate_token(temp_token)
                if not is_valid:
                    logger.warning("임시 토큰 API 테스트 실패 - 정기 스케줄링 활성화")
                    return False

            # 모든 조건을 통과하면 스케줄링 건너뜀
            return True

        except Exception as e:
            logger.error(f"스케줄링 결정 중 오류: {e}")
            return False  # 오류 시 안전하게 정기 스케줄링 활성화

    def get_scheduler_status(self) -> str:
        """스케줄러 현재 상태 반환"""
        from app.core.config import settings

        try:
            if not self.is_running:
                return "중지됨"

            if settings.KIS_TEMP_TOKEN and settings.KIS_TEMP_TOKEN.strip():
                return "임시 토큰 모드 (조건부 동작)"
            else:
                return "정기 스케줄링 모드"

        except:
            return "상태 확인 실패"

# 싱글톤 인스턴스
token_scheduler = KISTokenScheduler()