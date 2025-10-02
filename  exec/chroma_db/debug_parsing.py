#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
game_data.txt 파싱 디버깅 스크립트
"""

import re
import logging

logging.basicConfig(level=logging.INFO, format='%(asctime)s - %(levelname)s - %(message)s')
logger = logging.getLogger(__name__)

def debug_parsing():
    """파싱 문제 디버깅"""
    try:
        # game_data.txt 파일 읽기
        with open(r"C:\Users\SSAFY\Documents\0927\game_data.txt", 'r', encoding='utf-8') as file:
            content = file.read()

        logger.info("파일 읽기 완료")

        # 그룹 1 관련 데이터만 추출해서 확인
        group1_pattern = r'\((\d+),[^)]+group_id[^)]*1[^)]*\)'
        group1_matches = re.findall(group1_pattern, content, re.DOTALL)

        logger.info(f"그룹 1 관련 패턴 매치: {len(group1_matches)}개")
        for match in group1_matches:
            logger.info(f"  - News ID: {match}")

        # 원래 정규표현식 테스트
        original_pattern = r'\((\d+),\s*\'([^\']+)\',\s*\'([^\']+)\',\s*\'([^\']+)\',\s*\'([^\']+)\',\s*(\d+),\s*(\d+),\s*\'([^\']+)\'\)'
        original_matches = re.findall(original_pattern, content, re.DOTALL)

        logger.info(f"원래 정규표현식 매치: {len(original_matches)}개")

        # 그룹 1의 뉴스들만 필터링
        group1_news = [match for match in original_matches if int(match[5]) == 1]
        logger.info(f"그룹 1 뉴스: {len(group1_news)}개")

        for i, news in enumerate(group1_news):
            news_id, title, content_text, review, status, group_id, price, sector = news
            logger.info(f"  {i+1}. News ID: {news_id}, Title: {title[:30]}..., Group: {group_id}")

        # 첫 몇 줄 직접 확인
        lines = content.split('\n')
        for i, line in enumerate(lines[:20]):
            if 'group_id' in line and ', 1,' in line:
                logger.info(f"Line {i+1}: {line[:100]}...")

        # 수정된 정규표현식 시도 (작은따옴표 내부의 작은따옴표 처리)
        improved_pattern = r'\((\d+),\s*\'([^\']*(?:\'\'[^\']*)*)\',\s*\'([^\']*(?:\'\'[^\']*)*)\',\s*\'([^\']*(?:\'\'[^\']*)*)\',\s*\'([^\']+)\',\s*(\d+),\s*(\d+),\s*\'([^\']+)\'\)'
        improved_matches = re.findall(improved_pattern, content, re.DOTALL)

        logger.info(f"개선된 정규표현식 매치: {len(improved_matches)}개")

        # 그룹 1의 뉴스들만 필터링 (개선된 버전)
        group1_news_improved = [match for match in improved_matches if int(match[5]) == 1]
        logger.info(f"그룹 1 뉴스 (개선된 버전): {len(group1_news_improved)}개")

        for i, news in enumerate(group1_news_improved):
            news_id, title, content_text, review, status, group_id, price, sector = news
            logger.info(f"  {i+1}. News ID: {news_id}, Title: {title[:30]}..., Group: {group_id}")

    except Exception as e:
        logger.error(f"디버깅 실패: {e}")

if __name__ == "__main__":
    debug_parsing()