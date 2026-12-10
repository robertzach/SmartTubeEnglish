#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/native-whisper"
if [ ! -d whisper.cpp ]; then
  git clone --depth 1 --branch v1.7.6 https://github.com/ggml-org/whisper.cpp.git
fi
NDK="${ANDROID_NDK_HOME:-${ANDROID_HOME}/ndk/27.2.12479018}"
for ABI in arm64-v8a armeabi-v7a; do
  cmake -S . -B "build-$ABI" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-21 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release
  cmake --build "build-$ABI" --target english_whisper -j 2
  mkdir -p "$ROOT/common/src/main/jniLibs/$ABI"
  cp "build-$ABI/libenglish_whisper.so" "$ROOT/common/src/main/jniLibs/$ABI/"
done
mkdir -p "$ROOT/common/src/main/assets"
curl --fail --location --retry 3 https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin -o "$ROOT/common/src/main/assets/ggml-tiny-q5_1.bin"
