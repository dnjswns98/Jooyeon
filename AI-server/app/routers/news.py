import asyncio
import logging
from functools import lru_cache
from fastapi import APIRouter, HTTPException, Depends

from app.models.news.request_models import CompanyNewsRequest
from app.models.news.response_models import NewsResponse, NewsItem
from app.core.config import settings
from app.services.news.naver_search import NaverNewsSearchService
from app.services.news.stock_news_service import StockNewsService

router = APIRouter()

@lru_cache()
def get_naver_search_service() -> NaverNewsSearchService:
    return NaverNewsSearchService()

@lru_cache()
def get_stock_news_service() -> StockNewsService:
    return StockNewsService()

@router.post("/search", response_model=NewsResponse, summary="기업 뉴스 검색")
async def search_company_news(
    request: CompanyNewsRequest,
    naver_service: NaverNewsSearchService = Depends(get_naver_search_service),
    stock_service: StockNewsService = Depends(get_stock_news_service)
):
    """회사별 최신 뉴스 20건을 반환하는 엔드포인트"""
    company_name = request.company_name
    max_results = request.max_results

    latest_candidates = await naver_service.search_news(
        company_name=company_name,
        max_results=1
    )

    if not latest_candidates:
        raise HTTPException(
            status_code=404,
            detail=f"'{company_name}'와 관련된 기사를 네이버에서 찾을 수 없습니다."
        )

    latest_article = latest_candidates[0]

    exists_in_db = await asyncio.to_thread(
        stock_service.news_exists,
        company_name=company_name,
        link=latest_article.get("link", ""),
        title=latest_article.get("title", ""),
        pub_date=latest_article.get("pubDate", "")
    )

    current_news = []
    if exists_in_db:
        current_news = await asyncio.to_thread(
            stock_service.get_latest_news,
            company_name=company_name,
            limit=max_results
        )

    if len(current_news) < max_results:
        logging.info(f"네이버 API에서 {company_name} 최신 뉴스 재조회")
        fresh_batch = await naver_service.search_news(
            company_name=company_name,
            max_results=max_results
        )
        # 이미지 검색을 포함한 새로운 메소드 사용
        saved_count = await stock_service.save_unique_news_with_images(
            company_name=company_name,
            news_list=fresh_batch
        )
        logging.info(f"신규 뉴스 {saved_count}개 저장 완료 (이미지 검색 포함)")
        current_news = await asyncio.to_thread(
            stock_service.get_latest_news,
            company_name=company_name,
            limit=max_results
        )

    if not current_news:
        raise HTTPException(
            status_code=500,
            detail="최신 뉴스를 확보하지 못했습니다."
        )

    news_items = [
        NewsItem(
            title=news['title'],
            description=news['description'],
            pubDate=news['pubDate'],
            sentiment=news.get('sentiment', 'positive'),
            link=news.get('link'),
            image_url=news.get('image_url') or settings.TEST_IMAGE_URL
        )
        for news in current_news[:max_results]
    ]

    return NewsResponse(
        company_name=company_name,
        total_count=len(news_items),
        news_items=news_items,
        from_cache=exists_in_db
    )

@router.get("/health", summary="뉴스 서비스 상태 확인")
async def news_service_health(
    stock_service: StockNewsService = Depends(get_stock_news_service)
):
    """뉴스 서비스 상태 확인"""
    try:
        total = await asyncio.to_thread(stock_service.total_news_count)
        return {
            "status": "healthy",
            "stock_news_collection": stock_service.settings.CHROMA_STOCK_NEWS_COLLECTION,
            "total_news_count": total,
            "chroma_host": stock_service.settings.CHROMA_HOST,
            "chroma_port": stock_service.settings.CHROMA_PORT
        }
    except Exception as e:
        raise HTTPException(
            status_code=503,
            detail=f"뉴스 서비스 의존성 오류: {str(e)}"
        )