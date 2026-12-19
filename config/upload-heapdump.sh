#!/bin/bash
set -e
# /usr/local/bin/upload-heapdump.sh
DUMP_DIR="/mnt/ebs1/Microservices/DMS_MONITORING/heapdumps"
ARCHIVE_DIR="$DUMP_DIR/uploaded"
TS=$(date +%Y%m%d-%H%M%S)

mkdir -p "$ARCHIVE_DIR"

for dump in "$DUMP_DIR"/*.hprof; do
  [ -e "$dump" ] || exit 0

  echo "Uploading heap dump: $dump"

  # Example: upload (replace as needed)
#  aws s3 cp "$dump" "s3://dms-heapdumps/$(hostname)/$(basename "$dump")-$TS"

  mv "$dump" "$ARCHIVE_DIR/"
done
