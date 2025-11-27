from pydantic import BaseModel
from typing import List

class CompanyNewsRequest(BaseModel):
    """기업 뉴스 검색 요청 모델"""
    company_name: str
    max_results: int = 20

    class Config:
        json_schema_extra = {
            "example": {
                "company_name": "삼성전자",
                "max_results": 20
            }
        }