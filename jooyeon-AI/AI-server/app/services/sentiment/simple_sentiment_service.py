import os
import logging
import torch
from typing import Optional
from transformers import AutoTokenizer, AutoModelForSequenceClassification

class SimpleSentimentService:
    """간소화된 2클래스 감정 분석 서비스 (positive/negative)"""

    def __init__(self, model_path: str = "app/models/sentiment"):
        """
        감정 분석 서비스 초기화

        Args:
            model_path (str): 모델 파일들이 있는 경로
        """
        self.model_path = model_path
        self.device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
        self.model = None
        self.tokenizer = None
        self._load_model()

    def _load_model(self):
        """모델과 토크나이저 로드"""
        try:
            logging.info(f"감정 분석 모델 로딩: {self.model_path}")

            # 토크나이저 로드 (trust_remote_code=True 필수)
            # DistilKoBERT는 사용자 정의 tokenization_kobert.py를 사용하므로
            # trust_remote_code=True 옵션이 반드시 필요합니다.
            self.tokenizer = AutoTokenizer.from_pretrained(
                self.model_path,
                trust_remote_code=True  # KoBERT 사용자 정의 토크나이저 사용을 위해 필수
            )

            # 모델 로드
            self.model = AutoModelForSequenceClassification.from_pretrained(
                self.model_path,
                trust_remote_code=True
            )

            self.model.to(self.device)
            self.model.eval()

            logging.info(f"감정 분석 모델 로딩 완료 (디바이스: {self.device})")

        except Exception as e:
            logging.error(f"감정 분석 모델 로딩 실패: {e}")

            # 일반적인 오류 유형별 안내
            error_msg = str(e)
            if "sentencepiece" in error_msg.lower():
                raise RuntimeError(f"SentencePiece 설치 필요: pip install sentencepiece")
            elif "trust_remote_code" in error_msg.lower():
                raise RuntimeError(f"trust_remote_code=True 옵션 필요")
            elif "tokenizer" in error_msg.lower():
                raise RuntimeError(f"토크나이저 파일 누락: tokenizer_78b3253a26.model 또는 vocab.txt 확인 필요")
            else:
                raise RuntimeError(f"감정 분석 모델 초기화 실패: {e}")

    def analyze_sentiment(self, text: str) -> str:
        """
        텍스트의 감정 분석 (positive/negative만 반환)

        Args:
            text (str): 분석할 텍스트

        Returns:
            str: 감정 결과 ("positive" 또는 "negative")
        """
        if not text or not text.strip():
            return "positive"  # 기본값

        try:
            # 텍스트 토크나이징
            inputs = self.tokenizer(
                text,
                return_tensors="pt",
                max_length=512,
                truncation=True,
                padding=True
            )

            # ⚠️ 중요: DistilKoBERT는 token_type_ids를 지원하지 않음
            inputs.pop("token_type_ids", None)

            # 디바이스로 이동
            inputs = {k: v.to(self.device) for k, v in inputs.items()}

            # 추론
            with torch.no_grad():
                outputs = self.model(**inputs)
                logits = outputs.logits
                probabilities = torch.softmax(logits, dim=-1)

            # 확률 추출 (negative=0, neutral=1, positive=2)
            negative_prob = probabilities[0][0].item()
            neutral_prob = probabilities[0][1].item()
            positive_prob = probabilities[0][2].item()

            # 2클래스 변환: positive vs negative 확률 비교
            # neutral은 positive와 negative 중 더 높은 쪽으로 분류
            total_positive = positive_prob + (neutral_prob * 0.5)
            total_negative = negative_prob + (neutral_prob * 0.5)

            return "positive" if total_positive >= total_negative else "negative"

        except Exception as e:
            logging.error(f"감정 분석 중 오류: {e}")
            return "positive"  # 기본값

    def analyze_news_content(self, title: str, description: str) -> str:
        """
        뉴스 제목과 본문을 조합하여 감정 분석

        Args:
            title (str): 뉴스 제목
            description (str): 뉴스 본문

        Returns:
            str: 감정 결과 ("positive" 또는 "negative")
        """
        # 제목에 가중치를 두어 결합
        combined_text = f"{title} {title} {description}".strip()
        return self.analyze_sentiment(combined_text)


# 싱글톤 인스턴스
_sentiment_service: Optional[SimpleSentimentService] = None

def get_sentiment_service() -> SimpleSentimentService:
    """감정 분석 서비스 싱글톤 인스턴스 반환"""
    global _sentiment_service
    if _sentiment_service is None:
        _sentiment_service = SimpleSentimentService()
    return _sentiment_service