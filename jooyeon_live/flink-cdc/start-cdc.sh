#!/bin/bash

echo "Starting Flink CDC for offers table..."

# Flink 설정 - 체크포인트 비활성화
cat > /opt/flink/conf/flink-conf.yaml << EOF
jobmanager.rpc.address: 0.0.0.0
jobmanager.rpc.port: 6123
jobmanager.memory.process.size: 1024m
taskmanager.memory.process.size: 1024m
taskmanager.numberOfTaskSlots: 4
parallelism.default: 1
rest.address: 0.0.0.0
rest.port: 8081
state.backend: hashmap
EOF

echo "Starting JobManager..."
/opt/flink/bin/jobmanager.sh start

echo "Waiting for JobManager..."
sleep 10

echo "Starting TaskManager..."
/opt/flink/bin/taskmanager.sh start

echo "Waiting for TaskManager registration..."
sleep 20

echo "Creating CDC job..."
/opt/flink/bin/sql-client.sh <<EOF
CREATE TABLE offers_cdc (
  offer_id BINARY(16) PRIMARY KEY NOT ENFORCED,
  status STRING,
  user_id BIGINT,
  stock_code STRING,
  type STRING,
  price BIGINT,
  quantity INT,
  created_at TIMESTAMP(6)
) WITH (
  'connector' = 'mysql-cdc',
  'hostname' = '${MYSQL_HOST}',
  'port' = '${MYSQL_PORT}',
  'username' = '${MYSQL_USERNAME}',
  'password' = '${MYSQL_PASSWORD}',
  'database-name' = '${MYSQL_DATABASE}',
  'table-name' = 'offers',
  'scan.startup.mode' = 'latest-offset'
);

CREATE TABLE new_orders_kafka (
  offer_id BINARY(16),
  user_id BIGINT,
  stock_code STRING,
  type STRING,
  status STRING,
  price BIGINT,
  quantity INT,
  created_at TIMESTAMP(6)
) WITH (
  'connector' = 'kafka',
  'topic' = 'new-orders',
  'properties.bootstrap.servers' = 'kafka:9092',
  'format' = 'debezium-json',
  'properties.allow.auto.create.topics' = 'true'
);

INSERT INTO new_orders_kafka
SELECT offer_id, user_id, stock_code, type, status, price, quantity, created_at
FROM offers_cdc
WHERE status in ('OPEN', 'CANCELED');
EOF

# 로그 파일 대기
sleep 5
if [ -f /opt/flink/log/flink-*-jobmanager-*.log ]; then
    tail -f /opt/flink/log/flink-*-jobmanager-*.log
else
    echo "JobManager started, keeping container alive..."
    tail -f /dev/null
fi
