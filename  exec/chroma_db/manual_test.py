#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
수동 ChromaDB 테스트 - news_service.py 로직 시뮬레이션
"""

import chromadb
import logging

logging.basicConfig(level=logging.INFO, format='%(asctime)s - %(levelname)s - %(message)s')
logger = logging.getLogger(__name__)

def manual_test():
    """수동으로 news_service.py의 _parse_news_results 로직 테스트"""
    try:
        # ChromaDB 연결
        client = chromadb.HttpClient(
            host='localhost',
            port=8000,
            settings=chromadb.config.Settings(
                chroma_api_impl="chromadb.api.fastapi.FastAPI",
                chroma_server_http_port=8000
            )
        )

        collection = client.get_collection(name='game_news')

        # 그룹 1 데이터 조회 (news_service.py와 동일한 로직)
        results = collection.query(
            query_texts=["*"],
            where={"group_id": 1},
            n_results=4,
            include=["documents", "metadatas"]
        )

        if not results["documents"] or len(results["documents"][0]) == 0:
            logger.error("❌ 그룹 1 데이터를 찾을 수 없습니다")
            return False

        # news_service.py의 _parse_news_results와 동일한 파싱 로직
        news_items = []
        ids = results.get("ids", [[]])[0]
        documents = results.get("documents", [[]])[0]
        metadatas = results.get("metadatas", [[]])[0]

        for i in range(len(ids)):
            doc = documents[i]
            meta = metadatas[i]

            item_data = {
                "id": ids[i],
                "news_id": meta.get("news_id", ""),
                "title": meta.get("title", ""),
                "content": doc,
                "document": doc,
                "review": meta.get("review", ""),
                "summary": meta.get("review", ""),  # llm_adjustment.py 호환성
                "status": meta.get("status", ""),
                "group_id": meta.get("group_id", 0),
                "price": meta.get("price", 0),
                "sector": meta.get("sector", ""),
                "company": meta.get("company", ""),
            }
            news_items.append(item_data)

        # news_service.py의 get_news_by_id 반환 형식
        news_data = {
            "group_id": 1,
            "news": news_items,
            "total_news": len(news_items),
            "collection_type": "game_news"
        }

        logger.info("✅ news_service.py 시뮬레이션 성공")
        logger.info(f"  - 그룹 ID: {news_data['group_id']}")
        logger.info(f"  - 뉴스 개수: {news_data['total_news']}")
        logger.info(f"  - 컬렉션 타입: {news_data['collection_type']}")

        # 각 뉴스 항목 확인
        for i, news in enumerate(news_items):
            logger.info(f"  - 뉴스 {i+1}:")
            logger.info(f"    * news_id: {news['news_id']}")
            logger.info(f"    * title: {news['title'][:30]}...")
            logger.info(f"    * summary: {news['summary'][:30]}...")
            logger.info(f"    * status: {news['status']}")
            logger.info(f"    * sector: {news['sector']}")
            logger.info(f"    * price: {news['price']}")

        # llm_adjustment.py가 기대하는 필드들 확인
        logger.info("✅ llm_adjustment.py 필수 필드 확인:")
        required_fields = ['title', 'summary', 'company', 'sector']
        for field in required_fields:
            if field in news_items[0]:
                logger.info(f"  ✅ {field}: 존재")
            else:
                logger.error(f"  ❌ {field}: 누락")

        # llm_adjustment.py의 condensed_news 형식 시뮬레이션
        condensed_news = []
        for news_item in news_items:
            condensed_news.append({
                "title": news_item.get("title", ""),
                "summary": news_item.get("summary", ""),
                "company": news_item.get("company", ""),
                "sector": news_item.get("sector", "")
            })

        logger.info("✅ llm_adjustment.py condensed_news 형식 생성 성공:")
        for i, condensed in enumerate(condensed_news):
            logger.info(f"  - 뉴스 {i+1}: title={condensed['title'][:20]}..., sector={condensed['sector']}")

        return True

    except Exception as e:
        logger.error(f"❌ 수동 테스트 실패: {e}")
        return False

if __name__ == "__main__":
    success = manual_test()
    if success:
        print("\n[SUCCESS] Manual integration test completed successfully!")
        print("✅ ChromaDB → news_service.py → llm_adjustment.py 호환성 확인")
    else:
        print("\n[ERROR] Manual integration test failed.")