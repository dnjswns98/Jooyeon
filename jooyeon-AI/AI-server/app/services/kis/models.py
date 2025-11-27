from pydantic import BaseModel, Field
from typing import Optional, List
from datetime import datetime

class InvestmentOpinionItem(BaseModel):
    """투자의견 개별 항목 모델"""
    stck_bsop_date: str = Field(..., description="주식영업일자")
    invt_opnn: str = Field(..., description="투자의견")
    invt_opnn_cls_code: str = Field(..., description="투자의견구분코드")
    rgbf_invt_opnn: str = Field(..., description="직전투자의견")
    rgbf_invt_opnn_cls_code: str = Field(..., description="직전투자의견구분코드")
    mbcr_name: str = Field(..., description="회원사명")
    hts_goal_prc: str = Field(..., description="HTS목표가격")
    stck_prdy_clpr: str = Field(..., description="주식전일종가")
    stck_nday_esdg: str = Field(..., description="주식N일괴리도")
    nday_dprt: str = Field(..., description="N일괴리율")
    stft_esdg: str = Field(..., description="주식선물괴리도")
    dprt: str = Field(..., description="괴리율")

class InvestmentOpinionInfo(BaseModel):
    """투자의견 정보 모델 (내부 사용)"""
    stock_code: str = Field(..., description="종목코드")
    opinions: List[InvestmentOpinionItem] = Field(..., description="투자의견 목록")
    total_count: int = Field(..., description="총 데이터 건수")
    updated_at: str = Field(..., description="업데이트 시간")