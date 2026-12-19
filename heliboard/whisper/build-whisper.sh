#!/usr/bin/env bash
# Build libtecladowhisper.so (whisper.cpp, MIT) for both APK ABIs and drop
# them into the prepared HeliBoard tree. Usage:
#   build-whisper.sh <whisper.cpp-checkout> <heli-source>
# Requires ANDROID_NDK_HOME (or ANDROID_HOME with an ndk/ folder) and cmake.
set -euo pipefail
WHISPER_DIR="$(cd "$1" && pwd)"
HELI_SOURCE="$(cd "$2" && pwd)"
HERE="$(cd "$(dirname "$0")" && pwd)"
NDK="${ANDROID_NDK_HOME:-}"
if [ -z "$NDK" ]; then
  NDK="$(ls -d "$ANDROID_HOME"/ndk/* 2>/dev/null | sort -V | tail -1)"
fi
test -n "$NDK" && test -d "$NDK"
for ABI in arm64-v8a x86_64; do
  BUILD="$(mktemp -d)"
  cmake -S "$HERE" -B "$BUILD" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$ABI" \
    -DANDROID_PLATFORM=android-26 \
    -DCMAKE_BUILD_TYPE=Release \
    -DWHISPER_DIR="$WHISPER_DIR" \
    -DWHISPER_BUILD_TESTS=OFF \
    -DWHISPER_BUILD_EXAMPLES=OFF \
    -DWHISPER_BUILD_SERVER=OFF \
    -DBUILD_SHARED_LIBS=OFF \
    -DGGML_OPENMP=OFF
  cmake --build "$BUILD" -j"$(nproc)" --target tecladowhisper
  DEST="$HELI_SOURCE/app/src/main/jniLibs/$ABI"
  mkdir -p "$DEST"
  cp "$BUILD/libtecladowhisper.so" "$DEST/libtecladowhisper.so"
  rm -rf "$BUILD"
  echo "built $ABI"
done
