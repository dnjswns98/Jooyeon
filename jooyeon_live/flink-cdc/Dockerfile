FROM flink:1.20.2-scala_2.12-java17

# 작업 디렉토리 설정
WORKDIR /opt/flink

# MySQL 클라이언트 설치 추가
RUN apt update && apt install -y mysql-client && rm -rf /var/lib/apt/lists/*


RUN wget -O /opt/flink/lib/flink-sql-connector-mysql-cdc-3.2.1.jar \
    https://repo1.maven.org/maven2/org/apache/flink/flink-sql-connector-mysql-cdc/3.2.1/flink-sql-connector-mysql-cdc-3.2.1.jar
    
# MySQL JDBC 드라이버 다운로드
RUN wget -O /opt/flink/lib/mysql-connector-j-8.2.0.jar \
    https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/8.2.0/mysql-connector-j-8.2.0.jar

# Kafka 커넥터 (필요시)
RUN wget -O /opt/flink/lib/flink-sql-connector-kafka-3.0.2-1.18.jar \
    https://repo1.maven.org/maven2/org/apache/flink/flink-sql-connector-kafka/3.0.2-1.18/flink-sql-connector-kafka-3.0.2-1.18.jar

    
# 권한 설정
RUN chmod +r /opt/flink/lib/*.jar

# CDC 시작 스크립트 복사 (추가)
COPY start-cdc.sh /opt/flink/start-cdc.sh
RUN chmod +x /opt/flink/start-cdc.sh


# 환경변수 설정
ENV FLINK_HOME=/opt/flink
ENV PATH=$FLINK_HOME/bin:$PATH

# 컨테이너 실행 시 대기 모드
CMD ["/opt/flink/start-cdc.sh"]