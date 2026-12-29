#!/bin/sh
cd "$(dirname "$0")" || exit 1

if [ -f minio.pid ] && kill -0 "$(cat minio.pid)" 2>/dev/null; then
    echo "MinIO already running, pid $(cat minio.pid)"
    exit 1
fi

mkdir -p minio-data
export MINIO_ROOT_USER="${MINIO_ACCESS_KEY:-minioadmin}"
export MINIO_ROOT_PASSWORD="${MINIO_SECRET_KEY:-minioadmin}"
MINIO_BIN="${MINIO_BIN:-./minio}"

nohup "$MINIO_BIN" server ./minio-data --address "${MINIO_ADDRESS:-:9000}" --console-address "${MINIO_CONSOLE_ADDRESS:-:9001}" > minio.log 2>&1 &
echo $! > minio.pid
echo "MinIO started, pid $!, log: $(pwd)/minio.log"
