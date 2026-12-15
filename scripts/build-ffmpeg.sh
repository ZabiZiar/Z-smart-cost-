#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
: "${NDK:?Set ANDROID_NDK_HOME}"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
git clone --depth 1 --branch n7.1.5 https://github.com/FFmpeg/FFmpeg.git "$WORK/ffmpeg"
for abi in arm64-v8a armeabi-v7a; do
 if [[ $abi == arm64-v8a ]]; then arch=aarch64; triple=aarch64-linux-android; else arch=arm; triple=armv7a-linux-androideabi; fi
 mkdir -p "$WORK/$abi" "$ROOT/app/src/main/jniLibs/$abi"
 cd "$WORK/$abi"
 "$WORK/ffmpeg/configure" --target-os=android --arch="$arch" --enable-cross-compile \
 --cc="$TC/${triple}26-clang" --cxx="$TC/${triple}26-clang++" \
 --ar="$TC/llvm-ar" --nm="$TC/llvm-nm" --ranlib="$TC/llvm-ranlib" --strip="$TC/llvm-strip" \
 --enable-static --disable-shared --enable-pic --disable-doc --disable-debug --disable-ffplay --disable-ffprobe \
 --disable-autodetect --disable-symver --extra-ldflags='-Wl,-z,max-page-size=16384'
 make -j"$(nproc)" ffmpeg
 cp ffmpeg "$ROOT/app/src/main/jniLibs/$abi/libffmpeg_exec.so"
 "$TC/llvm-strip" --strip-unneeded "$ROOT/app/src/main/jniLibs/$abi/libffmpeg_exec.so"
done
mkdir -p "$ROOT/app/src/main/assets"
cp "$WORK/ffmpeg/COPYING.LGPLv2.1" "$ROOT/app/src/main/assets/FFmpeg-LGPL.txt"
