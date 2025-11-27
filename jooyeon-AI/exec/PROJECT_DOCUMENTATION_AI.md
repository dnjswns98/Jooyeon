# AI Stock Analysis Server - 프로젝트 문서

## 1. GitLab 소스 코드 빌드 및 배포

### 1-1. 사용한 JVM, 웹서버, WAS 제품 등의 종류와 설정 값, 버전(IDE버전 포함) 기재

#### 개발 환경

- **Python Version**: 3.11
- **웹 프레임워크**: FastAPI 0.104.1
- **웹서버**: Hypercorn 0.17.3 (ASGI 서버)
- **Container Runtime**: Docker
- **IDE**: 별도 명시되지 않음

#### 주요 라이브러리 및 버전

```
FastAPI==0.104.1           # 웹 프레임워크
Hypercorn==0.17.3          # ASGI 웹서버
Pydantic==2.7.4            # 데이터 검증
scikit-learn==1.7.1        # 머신러닝
pandas==2.1.4              # 데이터 처리
numpy==1.26.4              # 수치 연산
torch==2.1.1               # 딥러닝
transformers==4.36.0       # NLP 모델
OpenAI==1.104.2            # OpenAI API
Anthropic>=0.68.0          # Claude API
ChromaDB==1.0.20           # 벡터 데이터베이스
```

### 1-2. 빌드 시 사용되는 환경 변수 등의 내용 상세 기재

#### 환경 변수 설정 (.env)

```bash
# 서버 설정
ENVIRONMENT=development
DEBUG=True
HOST=0.0.0.0
PORT=9000

# AI 모델 경로
PREDICTION_MODEL_PATH=models/prediction
SENTIMENT_MODEL_PATH=models/sentiment
GRU_MODEL_PATH=models/gru/model.pth
GRU_CONFIG_PATH=models/gru/config.json

# 로깅 설정
LOG_LEVEL=DEBUG

# ChromaDB 설정
CHROMA_HOST=chromadb
CHROMA_PORT=9000
CHROMA_PORT_INTERNAL=9000
CHROMA_PORT_EXTERNAL=9222
CHROMA_GAME_NEWS_COLLECTION=game_news

# Naver API 설정
NAVER_CLIENT_ID=your_client_id
NAVER_CLIENT_SECRET=your_client_secret
NAVER_SEARCH_URL=https://openapi.naver.com/v1/search/news.json

# GMS API 설정
GMS_API_KEY=your_gms_api_key
GMS_BASE_URL=your_gms_base_url
GMS_CLAUDE_URL=your_gms_claude_url
CLAUDE_MODEL=claude-sonnet-4-20250514

# 정적 파일 설정
STATIC_FILES_PATH=static
STATIC_URL_PATH=/static
PUBLIC_BASE_URL=http://localhost:9000
```

### 1-3. 배포 시 특이사항 기재

#### Docker 컨테이너 배포

```dockerfile
FROM python:3.11

WORKDIR /code

# uv 패키지 매니저 사용으로 빠른 의존성 설치
RUN pip install --no-cache-dir uv

COPY ./requirements.txt /code/requirements.txt
RUN uv pip install --system --no-cache -r /code/requirements.txt

COPY ./app /code/app
COPY ./.env /code/.env

# Hypercorn을 사용한 ASGI 서버 실행
CMD hypercorn app.main:app --bind ${HOST}:${PORT}
```

#### Docker Compose 서비스 구성

- **ai-server**: FastAPI 애플리케이션
- **chromadb**: 벡터 데이터베이스 (ChromaDB 1.0.20)
- **네트워크**: ai-network (bridge 모드)
- **볼륨**: ChromaDB 데이터 영구 저장

#### 배포 시 주의사항

1. ChromaDB 의존성으로 인한 서비스 시작 순서 관리
2. GPU 사용 시 CUDA_VISIBLE_DEVICES 환경 변수 설정 필요
3. 모델 파일들이 컨테이너 내부에 포함되지 않아 별도 마운트 필요
4. 정적 파일 서빙을 위한 디렉토리 권한 설정

### 1-4. DB 접속 정보 등 프로젝트(ERD)에 활용되는 주요 계정 및 프로퍼티가 정의된 파일 목록

#### 데이터베이스 관련 설정

- **ChromaDB**: 벡터 데이터베이스로 사용
  - 호스트: chromadb (Docker 네트워크 내)
  - 포트: 9000 (내부), 9222 (외부)
  - 컬렉션: game_news

#### 주요 설정 파일

```
app/core/config.py          # 애플리케이션 설정 관리
.env                        # 환경 변수 정의
docker-compose.yml          # 서비스 구성 및 환경 변수
requirements.txt            # Python 의존성 정의
```

#### 외부 API 연동 정보

- **Naver Search API**: 뉴스 데이터 수집
- **GMS API**: Claude 모델 기반 자연어 처리
- **KIS API**: 주식 데이터 연동

## 2. 프로젝트에서 사용하는 외부 서비스 정보를 정리한 문서

### 소셜 인증, 포트 클라우드, 코드 컴파일 등에 활용된 '외부 서비스'가 외 및 활용에 필요한 정보

#### 2-1. AI/ML 서비스

**GMS API (Generative Model Service)**

- **용도**: Claude 모델 기반 자연어 처리 및 텍스트 분석
- **활용 기능**:
  - 챗봇 대화형 AI (의도 분석, 주식 인사이트)
  - 뉴스 기반 주식 감정 분석
  - 투자 예측값 조정 및 분석
- **필요 정보**:
  - GMS API 키 (GMS_API_KEY)
  - GMS Claude URL (GMS_CLAUDE_URL)
  - Claude 모델명 (CLAUDE_MODEL)
- **연동 파일**:
  - app/services/chatbot/ (의도 분석, 주식 인사이트)
  - app/services/prediction/ (LLM 기반 예측 조정)

#### 2-2. 데이터 수집 서비스

**Naver Search API**

- **용도**: 뉴스 데이터 실시간 수집
- **활용 기능**: 키워드 기반 뉴스 검색 및 수집
- **필요 정보**:
  - Client ID (NAVER_CLIENT_ID)
  - Client Secret (NAVER_CLIENT_SECRET)
- **API 엔드포인트**: https://openapi.naver.com/v1/search/news.json
- **연동 파일**: app/services/news/

**KIS (Korea Investment & Securities) API**

- **용도**: 실시간 주식 데이터 연동
- **활용 기능**: 주식 가격, 거래량 등 시장 데이터 수집
- **필요 정보**: KIS API 토큰 관리
- **연동 파일**: app/services/kis/

#### 2-3. 데이터베이스 서비스

**ChromaDB**

- **용도**: 벡터 데이터베이스, 임베딩 저장 및 검색
- **활용 기능**: 뉴스 벡터화 저장, 유사도 검색
- **배포**: Docker 컨테이너로 로컬 배포
- **설정**:
  - 인증 토큰 (CHROMA_SERVER_AUTHN_CREDENTIALS)
  - 컬렉션 관리 (CHROMA_GAME_NEWS_COLLECTION)

#### 2-4. 컨테이너 및 배포 서비스

**Docker**

- **용도**: 애플리케이션 컨테이너화
- **활용 기능**:
  - 멀티 서비스 오케스트레이션 (Docker Compose)
  - 개발/운영 환경 일관성 보장
- **구성**:
  - AI 서버 컨테이너
  - ChromaDB 컨테이너
  - 공유 네트워크 및 볼륨

#### 2-5. 모니터링 및 로깅

### 외부 서비스 의존성 관리

1. **API 키 관리**: 환경 변수를 통한 민감 정보 보호
2. **비용 관리**: GMS API 사용량 모니터링 및 최적화 필요
3. **보안**: API 키 노출 방지, HTTPS 통신 강제

### 개발 환경 설정 가이드

1. `.env` 파일에 필요한 API 키 설정
   - GMS API 키 및 엔드포인트 설정
   - Naver Search API 클라이언트 정보
   - KIS API 인증 정보
2. Docker 및 Docker Compose 설치
3. `docker-compose up` 명령으로 전체 서비스 실행
4. 각 외부 서비스 계정 생성 및 API 키 발급 필요

### GMS API 특징 및 활용

- **통합 AI 서비스**: Claude 모델을 단일 API로 통합 제공
- **주요 활용 영역**:
  - 챗봇 의도 분석 (app/services/chatbot/intent_analyzer.py)
  - 주식 감정 분석 (app/services/chatbot/stock_insight_service.py)
  - 뉴스 기반 예측 조정 (app/services/prediction/llm_adjustment.py)
- **설정 방식**: Anthropic SDK 사용하여 base_url을 GMS 엔드포인트로 설정
- **모델 지원**: 
  - claude-sonnet-4-20250514
  - gpt-4.1-mini


