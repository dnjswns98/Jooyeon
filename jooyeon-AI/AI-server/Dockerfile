FROM python:3.11

# 작업 디렉토리 설정
WORKDIR /code

# uv 설치
RUN pip install --no-cache-dir uv

# requirements.txt 복사 및 의존성 설치
COPY ./requirements.txt /code/requirements.txt
RUN uv pip install --system --no-cache -r /code/requirements.txt

# 애플리케이션 코드 복사
COPY ./app /code/app

# 환경 변수 파일 복사
COPY ./.env /code/.env

# 애플리케이션 실행 (모든 값은 환경변수에서 가져옴)
CMD hypercorn app.main:app --bind ${HOST}:${PORT}
