#!/usr/bin/env bash
set -euo pipefail

mkdir -p /hadoop/dfs/name
chown -R hadoop:hadoop /hadoop/dfs/name
chmod -R 700 /hadoop/dfs/name

# 아직 포맷 안 되어 있으면 포맷
if [ ! -d /hadoop/dfs/name/current ]; then
  su -s /bin/bash -c "/opt/hadoop/bin/hdfs namenode -format -force -nonInteractive" hadoop
fi

# hadoop 유저로 NN 실행
exec su -s /bin/bash -c "/opt/hadoop/bin/hdfs namenode" hadoop
