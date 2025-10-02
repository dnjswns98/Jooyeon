#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
ChromaDB 데이터 검증 스크립트

이 스크립트는:
1. ChromaDB에 삽입된 데이터의 개수 확인
2. 각 그룹별 데이터 개수 확인
3. 샘플 데이터 조회 및 구조 확인
4. news_service.py와의 호환성 검증
"""

import os
import chromadb
from typing import List, Dict, Any
import logging

# 로깅 설정
logging.basicConfig(level=logging.INFO, format='%(asctime)s - %(levelname)s - %(message)s')
logger = logging.getLogger(__name__)

# ChromaDB 설정
CHROMA_HOST = os.getenv('CHROMA_HOST', 'localhost')
CHROMA_PORT = int(os.getenv('CHROMA_PORT', 8000))
CHROMA_GAME_NEWS_COLLECTION = os.getenv('CHROMA_GAME_NEWS_COLLECTION', 'game_news')

class DataVerifier:
    def __init__(self):
        self.client = None
        self.collection = None
        self._connect_to_chroma()

    def _connect_to_chroma(self):
        """ChromaDB 연결"""
        try:
            self.client = chromadb.HttpClient(
                host=CHROMA_HOST,
                port=CHROMA_PORT,
                settings=chromadb.config.Settings(
                    chroma_api_impl="chromadb.api.fastapi.FastAPI",
                    chroma_server_http_port=CHROMA_PORT
                )
            )

            self.collection = self.client.get_collection(
                name=CHROMA_GAME_NEWS_COLLECTION
            )
            logger.info(f"ChromaDB 연결 성공: {CHROMA_HOST}:{CHROMA_PORT}")
        except Exception as e:
            logger.error(f"ChromaDB 연결 실패: {e}")
            raise

    def verify_total_count(self):
        """전체 데이터 개수 검증"""
        try:
            count = self.collection.count()
            logger.info(f"✅ 전체 데이터 개수: {count}")
            return count
        except Exception as e:
            logger.error(f"❌ 전체 개수 조회 실패: {e}")
            return 0

    def verify_by_groups(self):
        """그룹별 데이터 개수 검증"""
        try:
            group_counts = {}

            # 그룹 1-10 확인
            for group_id in range(1, 11):
                results = self.collection.query(
                    query_texts=["*"],
                    where={"group_id": group_id},
                    n_results=10,
                    include=["metadatas"]
                )
                count = len(results['ids'][0]) if results['ids'] else 0
                group_counts[group_id] = count

            # 결과 출력
            for group_id, count in group_counts.items():
                status = "✅" if count == 4 else "⚠️"
                logger.info(f"{status} 그룹 {group_id}: {count}개 뉴스")

            return group_counts
        except Exception as e:
            logger.error(f"❌ 그룹별 검증 실패: {e}")
            return {}

    def verify_sample_data(self):
        """샘플 데이터 구조 검증"""
        try:
            # 그룹 1의 데이터 하나 조회
            results = self.collection.query(
                query_texts=["*"],
                where={"group_id": 1},
                n_results=1,
                include=["documents", "metadatas"]
            )

            if not results['ids'] or len(results['ids'][0]) == 0:
                logger.error("❌ 샘플 데이터를 찾을 수 없습니다")
                return None

            # 첫 번째 데이터 분석
            sample_id = results['ids'][0][0]
            sample_doc = results['documents'][0][0]
            sample_meta = results['metadatas'][0][0]

            logger.info("✅ 샘플 데이터 구조:")
            logger.info(f"  - ID: {sample_id}")
            logger.info(f"  - Title: {sample_meta.get('title', 'N/A')[:50]}...")
            logger.info(f"  - Content Length: {len(sample_doc)}")
            logger.info(f"  - Status: {sample_meta.get('status', 'N/A')}")
            logger.info(f"  - Group ID: {sample_meta.get('group_id', 'N/A')}")
            logger.info(f"  - Price: {sample_meta.get('price', 'N/A')}")
            logger.info(f"  - Sector: {sample_meta.get('sector', 'N/A')}")
            logger.info(f"  - Review Length: {len(sample_meta.get('review', ''))}")

            return {
                'id': sample_id,
                'metadata': sample_meta,
                'document': sample_doc
            }
        except Exception as e:
            logger.error(f"❌ 샘플 데이터 검증 실패: {e}")
            return None

    def verify_news_service_compatibility(self):
        """news_service.py 호환성 검증"""
        try:
            # news_service.py의 _parse_news_results 메서드와 동일한 로직으로 테스트
            results = self.collection.query(
                query_texts=["*"],
                where={"group_id": 1},
                n_results=4,
                include=["documents", "metadatas"]
            )

            if not results['documents'] or len(results['documents'][0]) == 0:
                logger.error("❌ 그룹 1 데이터를 찾을 수 없습니다")
                return False

            # news_service.py와 동일한 파싱 로직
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

            logger.info(f"✅ news_service.py 호환성 검증 성공: {len(news_items)}개 항목 파싱")

            # 첫 번째 항목의 필드 확인
            if news_items:
                first_item = news_items[0]
                logger.info("✅ 파싱된 첫 번째 항목:")
                logger.info(f"  - title: {first_item['title'][:30]}...")
                logger.info(f"  - summary: {first_item['summary'][:30]}...")
                logger.info(f"  - status: {first_item['status']}")
                logger.info(f"  - sector: {first_item['sector']}")

            return True

        except Exception as e:
            logger.error(f"❌ news_service.py 호환성 검증 실패: {e}")
            return False

    def verify_status_distribution(self):
        """상태값 분포 확인"""
        try:
            status_counts = {}

            for status in ['positive', 'negative', 'neutral']:
                results = self.collection.query(
                    query_texts=["*"],
                    where={"status": status},
                    n_results=1000,  # 충분히 큰 수
                    include=["metadatas"]
                )
                count = len(results['ids'][0]) if results['ids'] else 0
                status_counts[status] = count

            logger.info("✅ 상태값 분포:")
            for status, count in status_counts.items():
                logger.info(f"  - {status}: {count}개")

            return status_counts
        except Exception as e:
            logger.error(f"❌ 상태값 분포 확인 실패: {e}")
            return {}

def main():
    """메인 검증 함수"""
    try:
        logger.info("=== ChromaDB 데이터 검증 시작 ===")

        verifier = DataVerifier()

        # 1. 전체 개수 확인
        total_count = verifier.verify_total_count()

        # 2. 그룹별 개수 확인
        group_counts = verifier.verify_by_groups()

        # 3. 샘플 데이터 확인
        sample_data = verifier.verify_sample_data()

        # 4. news_service.py 호환성 확인
        compatibility = verifier.verify_news_service_compatibility()

        # 5. 상태값 분포 확인
        status_distribution = verifier.verify_status_distribution()

        # 종합 결과
        logger.info("=== 검증 결과 종합 ===")
        logger.info(f"총 데이터 개수: {total_count}")
        logger.info(f"그룹별 검증: {len([c for c in group_counts.values() if c == 4])}/10 그룹이 정상")
        logger.info(f"샘플 데이터: {'✅ 정상' if sample_data else '❌ 실패'}")
        logger.info(f"news_service.py 호환성: {'✅ 정상' if compatibility else '❌ 실패'}")
        logger.info(f"상태값 분포: {status_distribution}")

        success = (
            total_count > 0 and
            sample_data is not None and
            compatibility
        )

        return success

    except Exception as e:
        logger.error(f"검증 중 오류 발생: {e}")
        return False

if __name__ == "__main__":
    success = main()
    if success:
        print("\n[SUCCESS] ChromaDB data verification completed successfully!")
    else:
        print("\n[ERROR] Data verification failed.")