#!/bin/bash
# The compiler for shaders that Crystall Vulkan needs: shaderc.sh <NDK>. Takes some minutes, build.yml keeps the result
set -e
NDK="$1"
VERSION=v2025.3
OUT="$PWD/app_pojavlauncher/src/main/jni/crystallvulkan/shaderc"
[ -f "$OUT/x86_64/libshaderc.a" ] && [ -f "$OUT/include/vk_mem_alloc.h" ] && exit 0
WORK="$(mktemp -d)"
git clone -q --depth 1 -b $VERSION https://github.com/google/shaderc "$WORK/shaderc"
(cd "$WORK/shaderc" && python3 utils/git-sync-deps >/dev/null 2>&1)
mkdir -p "$OUT/include"
cp -R "$WORK/shaderc/libshaderc/include/shaderc" "$OUT/include/"
curl -fsSL --retry 3 https://raw.githubusercontent.com/GPUOpen-LibrariesAndSDKs/VulkanMemoryAllocator/v3.2.1/include/vk_mem_alloc.h -o "$OUT/include/vk_mem_alloc.h"
for abi in arm64-v8a armeabi-v7a x86_64; do
  cmake -S "$WORK/shaderc" -B "$WORK/$abi" -G Ninja -DCMAKE_BUILD_TYPE=MinSizeRel -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=$abi -DANDROID_PLATFORM=android-21 -DANDROID_STL=c++_shared \
    -DSHADERC_SKIP_TESTS=ON -DSHADERC_SKIP_EXAMPLES=ON -DSHADERC_SKIP_COPYRIGHT_CHECK=ON -DENABLE_HLSL=OFF -DSPIRV_SKIP_EXECUTABLES=ON >/dev/null
  cmake --build "$WORK/$abi" --target shaderc_combined | tail -1
  mkdir -p "$OUT/$abi"
  cp "$WORK/$abi/libshaderc/libshaderc_combined.a" "$OUT/$abi/libshaderc.a"
  "$NDK"/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip --strip-debug "$OUT/$abi/libshaderc.a"
done
rm -rf "$WORK"
ls -l "$OUT"/*/libshaderc.a
