#!/usr/bin/env bash
set -euo pipefail

mkdir -p /hadoop/dfs/data
chown -R hadoop:hadoop /hadoop/dfs/data
chmod -R 700 /hadoop/dfs/data

# hadoop 유저로 DN 실행
exec su -s /bin/bash -c "/opt/hadoop/bin/hdfs datanode" hadoop
