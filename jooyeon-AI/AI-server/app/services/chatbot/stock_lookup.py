import json
from pathlib import Path
from typing import Optional, Dict
from functools import lru_cache
from loguru import logger

class StockCodeLookup:
    """종목명으로 종목코드를 조회하는 유틸리티"""

    _instance = None
    _stock_data: Dict[str, str] = {}

    def __new__(cls):
        if cls._instance is None:
            cls._instance = super().__new__(cls)
            cls._instance._load_stock_data()
        return cls._instance

    def _load_stock_data(self):
        """stock_data.json 파일을 로드합니다"""
        try:
            stock_data_path = Path(__file__).parent.parent.parent / "data" / "stock_data.json"

            if not stock_data_path.exists():
                logger.error(f"Stock data file not found: {stock_data_path}")
                self._stock_data = {}
                return

            with open(stock_data_path, "r", encoding="utf-8") as f:
                self._stock_data = json.load(f)

            logger.info(f"Loaded {len(self._stock_data)} stocks from {stock_data_path}")

        except Exception as e:
            logger.error(f"Failed to load stock data: {e}")
            self._stock_data = {}

    @lru_cache(maxsize=1000)
    def get_stock_code(self, stock_name: str) -> Optional[str]:
        """
        종목명으로 종목코드를 조회합니다.

        Args:
            stock_name: 종목명 (예: "삼성전자", "카카오")

        Returns:
            종목코드 (6자리) 또는 None
        """
        if not stock_name:
            return None

        # 정확한 매칭
        stock_code = self._stock_data.get(stock_name)
        if stock_code:
            logger.debug(f"Found exact match: {stock_name} -> {stock_code}")
            return stock_code

        # 부분 매칭 (예: "삼성" -> "삼성전자")
        normalized_name = stock_name.strip().lower()
        for name, code in self._stock_data.items():
            if normalized_name in name.lower():
                logger.debug(f"Found partial match: {stock_name} -> {name} ({code})")
                return code

        logger.warning(f"Stock code not found for: {stock_name}")
        return None

    def get_stock_name(self, stock_code: str) -> Optional[str]:
        """
        종목코드로 종목명을 조회합니다.

        Args:
            stock_code: 종목코드 (6자리)

        Returns:
            종목명 또는 None
        """
        if not stock_code:
            return None

        for name, code in self._stock_data.items():
            if code == stock_code:
                return name

        return None

    def is_valid_stock(self, stock_name: str) -> bool:
        """종목명이 유효한지 확인합니다"""
        return self.get_stock_code(stock_name) is not None


# 싱글톤 인스턴스 생성
stock_lookup = StockCodeLookup()