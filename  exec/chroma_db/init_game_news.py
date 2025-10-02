#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
ChromaDB game_news collection 초기화 및 game_data.txt 데이터 삽입 스크립트

이 스크립트는:
1. 기존 game_news collection을 삭제
2. 새로운 game_news collection 생성
3. game_data.txt의 SQL INSERT 문을 파싱하여 ChromaDB에 삽입
4. 데이터 삽입 완료 후 검증
"""

import os
import re
import sys
import chromadb
from typing import List, Dict, Any
import logging

# 로깅 설정
logging.basicConfig(level=logging.INFO, format='%(asctime)s - %(levelname)s - %(message)s')
logger = logging.getLogger(__name__)

# ChromaDB 설정 (news_service.py와 동일한 설정 사용)
CHROMA_HOST = os.getenv('CHROMA_HOST', 'localhost')
CHROMA_PORT = int(os.getenv('CHROMA_PORT', 8000))
CHROMA_GAME_NEWS_COLLECTION = os.getenv('CHROMA_GAME_NEWS_COLLECTION', 'game_news')
CHROMA_AUTH_TOKEN_TRANSPORT_HEADER = os.getenv('CHROMA_AUTH_TOKEN_TRANSPORT_HEADER', 'Authorization')
CHROMA_SERVER_AUTHN_CREDENTIALS = os.getenv('CHROMA_SERVER_AUTHN_CREDENTIALS', None)

class ChromaDBInitializer:
    def __init__(self):
        self.client = None
        self.collection = None
        self._connect_to_chroma()

    def _connect_to_chroma(self):
        """ChromaDB 연결 초기화"""
        try:
            # 토큰 인증 헤더 설정
            headers = {}
            if CHROMA_SERVER_AUTHN_CREDENTIALS:
                header_name = CHROMA_AUTH_TOKEN_TRANSPORT_HEADER.replace('_', '-')
                headers[header_name] = CHROMA_SERVER_AUTHN_CREDENTIALS

            self.client = chromadb.HttpClient(
                host=CHROMA_HOST,
                port=CHROMA_PORT,
                headers=headers if headers else None,
                settings=chromadb.config.Settings(
                    chroma_api_impl="chromadb.api.fastapi.FastAPI",
                    chroma_server_http_port=CHROMA_PORT
                )
            )
            logger.info(f"ChromaDB 연결 성공: {CHROMA_HOST}:{CHROMA_PORT}")
        except Exception as e:
            logger.error(f"ChromaDB 연결 실패: {e}")
            raise

    def reset_collection(self):
        """기존 collection 삭제 후 새로 생성"""
        try:
            # 기존 collection 삭제 시도
            try:
                self.client.delete_collection(name=CHROMA_GAME_NEWS_COLLECTION)
                logger.info(f"기존 '{CHROMA_GAME_NEWS_COLLECTION}' collection 삭제 완료")
            except Exception as e:
                logger.warning(f"기존 collection 삭제 중 오류 (무시됨): {e}")

            # 새 collection 생성
            self.collection = self.client.create_collection(
                name=CHROMA_GAME_NEWS_COLLECTION
            )
            logger.info(f"새로운 '{CHROMA_GAME_NEWS_COLLECTION}' collection 생성 완료")
        except Exception as e:
            logger.error(f"Collection 초기화 실패: {e}")
            raise

    def parse_game_data_txt(self, file_path: str) -> List[Dict[str, Any]]:
        """game_data.txt 파일을 파싱하여 뉴스 데이터 추출"""
        news_data = []

        try:
            with open(file_path, 'r', encoding='utf-8') as file:
                content = file.read()

            # SQL INSERT 문에서 VALUES 부분 추출
            # 패턴: (news_id, 'title', 'content', 'review', 'status', group_id, price, 'sector')
            # 개선된 패턴: 문자열 내부의 이스케이프된 작은따옴표 ('') 처리
            pattern = r'\((\d+),\s*\'([^\']*(?:\'\'[^\']*)*)\',\s*\'([^\']*(?:\'\'[^\']*)*)\',\s*\'([^\']*(?:\'\'[^\']*)*)\',\s*\'([^\']+)\',\s*(\d+),\s*(\d+),\s*\'([^\']+)\'\)'

            matches = re.findall(pattern, content, re.DOTALL)

            for match in matches:
                news_id, title, content_text, review, status, group_id, price, sector = match

                # 문자열 내의 작은따옴표 처리 (SQL 이스케이프)
                title = title.replace("''", "'")
                content_text = content_text.replace("''", "'")
                review = review.replace("''", "'")

                news_item = {
                    'news_id': int(news_id),
                    'title': title,
                    'content': content_text,
                    'review': review,
                    'status': status,
                    'group_id': int(group_id),
                    'price': int(price),
                    'sector': sector
                }
                news_data.append(news_item)

            logger.info(f"총 {len(news_data)}개의 뉴스 데이터 파싱 완료")
            return news_data

        except Exception as e:
            logger.error(f"game_data.txt 파싱 실패: {e}")
            raise

    def insert_news_data(self, news_data: List[Dict[str, Any]]):
        """ChromaDB에 뉴스 데이터 삽입"""
        try:
            batch_size = 50  # 배치 크기

            for i in range(0, len(news_data), batch_size):
                batch = news_data[i:i + batch_size]

                # ChromaDB 형식에 맞게 데이터 변환
                ids = [str(item['news_id']) for item in batch]
                documents = [item['content'] for item in batch]
                metadatas = [
                    {
                        'news_id': item['news_id'],
                        'title': item['title'],
                        'review': item['review'],
                        'status': item['status'],
                        'group_id': item['group_id'],
                        'price': item['price'],
                        'sector': item['sector'],
                        'company': ''  # 기존 호환성을 위한 빈 값
                    }
                    for item in batch
                ]

                # ChromaDB에 삽입
                self.collection.add(
                    ids=ids,
                    documents=documents,
                    metadatas=metadatas
                )

                logger.info(f"배치 {i//batch_size + 1} 삽입 완료 ({len(batch)}개 항목)")

            logger.info("모든 뉴스 데이터 삽입 완료")

        except Exception as e:
            logger.error(f"데이터 삽입 실패: {e}")
            raise

    def verify_data(self) -> Dict[str, Any]:
        """삽입된 데이터 검증"""
        try:
            # 전체 데이터 개수 확인
            total_count = self.collection.count()

            # 샘플 데이터 조회
            sample_results = self.collection.query(
                query_texts=["*"],
                n_results=5,
                include=["documents", "metadatas"]
            )

            # 그룹별 데이터 확인 (그룹 1)
            group1_results = self.collection.query(
                query_texts=["*"],
                where={"group_id": 1},
                n_results=10,
                include=["documents", "metadatas"]
            )

            verification_result = {
                'total_count': total_count,
                'sample_data': {
                    'count': len(sample_results['ids'][0]) if sample_results['ids'] else 0,
                    'titles': [meta.get('title', '') for meta in sample_results['metadatas'][0]] if sample_results['metadatas'] else []
                },
                'group1_count': len(group1_results['ids'][0]) if group1_results['ids'] else 0
            }

            logger.info(f"데이터 검증 결과: 총 {total_count}개 항목")
            logger.info(f"그룹 1 데이터: {verification_result['group1_count']}개")

            return verification_result

        except Exception as e:
            logger.error(f"데이터 검증 실패: {e}")
            raise

def main():
    """메인 실행 함수"""
    try:
        # game_data.txt 파일 경로 확인
        game_data_path = r"C:\Users\SSAFY\Documents\0927\game_data.txt"
        if not os.path.exists(game_data_path):
            logger.error(f"game_data.txt 파일을 찾을 수 없습니다: {game_data_path}")
            return False

        # ChromaDB 초기화
        initializer = ChromaDBInitializer()

        # 1. Collection 초기화
        logger.info("=== ChromaDB Collection 초기화 시작 ===")
        initializer.reset_collection()

        # 2. 데이터 파싱
        logger.info("=== game_data.txt 파싱 시작 ===")
        news_data = initializer.parse_game_data_txt(game_data_path)

        # 3. 데이터 삽입
        logger.info("=== ChromaDB 데이터 삽입 시작 ===")
        initializer.insert_news_data(news_data)

        # 4. 데이터 검증
        logger.info("=== 데이터 검증 시작 ===")
        verification_result = initializer.verify_data()

        logger.info("=== ChromaDB 초기화 및 데이터 삽입 완료 ===")
        logger.info(f"최종 결과: {verification_result}")

        return True

    except Exception as e:
        logger.error(f"실행 중 오류 발생: {e}")
        return False

if __name__ == "__main__":
    success = main()
    if success:
        print("\n[SUCCESS] ChromaDB initialization and data insertion completed successfully!")
    else:
        print("\n[ERROR] Error occurred during ChromaDB initialization.")
        sys.exit(1)