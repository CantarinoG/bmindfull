#!/usr/bin/env bash
# Builds inside Docker; nothing but Docker is needed on the host.
# Usage: ./build.sh [gradle tasks...]   (default: assembleDebug)
set -euo pipefail
cd "$(dirname "$0")"

IMAGE_NAME="bmindfull-android-builder"
TASKS="${*:-assembleDebug}"

docker build -t "$IMAGE_NAME" -f docker/Dockerfile docker

docker run --rm \
  -v "$PWD":/project \
  -v bmindfull-gradle-cache:/root/.gradle \
  -v bmindfull-android-home:/root/.android \
  -v "${BMINDFULL_M2:-bmindfull-m2-cache}":/root/.m2 \
  -w /project \
  "$IMAGE_NAME" \
  bash -c "gradle $TASKS --no-daemon --console=plain; status=\$?; chown -R $(id -u):$(id -g) /project/app/build /project/app/schemas /project/core/build /project/.gradle /project/build /project/.kotlin 2>/dev/null; exit \$status"

echo ""
echo "Done. APK (if built) is under app/build/outputs/apk/"
