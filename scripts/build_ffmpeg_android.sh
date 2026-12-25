#!/usr/bin/env bash
set -euo pipefail

# Reference Android NDK cross-compilation script for FFmpeg & FFprobe from official source.
# Primary app builds consume io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1;
# use this script when rebuilding FFmpeg/FFprobe with custom flags or strict 16 KB ELF alignment.
#
# Required env:
#   ANDROID_NDK_ROOT=/path/to/android-ndk
#   FFMPEG_SRC=/path/to/FFmpeg-source-checkout (https://github.com/FFmpeg/FFmpeg)
# Optional env:
#   API=26
#   OUT_DIR=app/src/main/jniLibs

API="${API:-26}"
OUT_DIR="${OUT_DIR:-app/src/main/jniLibs}"
HOST_TAG="$(uname -s | tr '[:upper:]' '[:lower:]')-x86_64"

if [[ -z "${ANDROID_NDK_ROOT:-}" || -z "${FFMPEG_SRC:-}" ]]; then
  echo "Usage: ANDROID_NDK_ROOT=/path/to/ndk FFMPEG_SRC=/path/to/FFmpeg $0"
  exit 1
fi

TOOLCHAIN="$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/$HOST_TAG"

build_abi() {
  local ABI="$1"
  local ARCH="$2"
  local TRIPLE="$3"
  local PREFIX="$(pwd)/build-ffmpeg/$ABI"

  echo "=== Building FFmpeg + FFprobe for $ABI (API $API, 16KB aligned) ==="
  pushd "$FFMPEG_SRC" >/dev/null
  make distclean >/dev/null 2>&1 || true

  ./configure \
    --prefix="$PREFIX" \
    --enable-cross-compile \
    --target-os=android \
    --arch="$ARCH" \
    --cc="$TOOLCHAIN/bin/${TRIPLE}${API}-clang" \
    --cxx="$TOOLCHAIN/bin/${TRIPLE}${API}-clang++" \
    --ar="$TOOLCHAIN/bin/llvm-ar" \
    --nm="$TOOLCHAIN/bin/llvm-nm" \
    --ranlib="$TOOLCHAIN/bin/llvm-ranlib" \
    --strip="$TOOLCHAIN/bin/llvm-strip" \
    --sysroot="$TOOLCHAIN/sysroot" \
    --extra-cflags="-O3 -fPIC" \
    --extra-ldflags="-fPIE -pie -Wl,-z,max-page-size=16384" \
    --enable-ffmpeg \
    --enable-ffprobe \
    --disable-ffplay \
    --disable-doc \
    --disable-debug \
    --enable-static \
    --disable-shared \
    --enable-pic \
    --enable-protocol=file,http,https,tcp,tls,pipe \
    --enable-network

  make -j"$(nproc)"
  make install
  popd >/dev/null

  mkdir -p "$OUT_DIR/$ABI"
  cp "$PREFIX/bin/ffmpeg" "$OUT_DIR/$ABI/libffmpeg.so"
  cp "$PREFIX/bin/ffprobe" "$OUT_DIR/$ABI/libffprobe.so"
  echo "Installed $OUT_DIR/$ABI/libffmpeg.so and libffprobe.so"
}

build_abi "arm64-v8a" "aarch64" "aarch64-linux-android"
build_abi "armeabi-v7a" "arm" "armv7a-linux-androideabi"
build_abi "x86_64" "x86_64" "x86_64-linux-android"
