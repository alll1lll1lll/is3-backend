#!/bin/sh
cd "$(dirname "$0")" || exit 1

if [ -f minio.pid ] && kill "$(cat minio.pid)" 2>/dev/null; then
    echo "MinIO stopped"
else
    echo "MinIO not running"
fi
rm -f minio.pid
