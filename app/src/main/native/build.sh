#!/bin/sh
# Builds the helper that is packed as lib/arm64-v8a/libciroot.so (an executable; only lib*.so files are unpacked)
cd "$(dirname "$0")" && mkdir -p ../jniLibs/arm64-v8a &&
clang --target=aarch64-linux-gnu -Os -ffreestanding -fno-stack-protector -fno-asynchronous-unwind-tables -nostdlib -static \
    -fuse-ld=lld -Wl,-z,max-page-size=16384 -Wl,--build-id=none -Wl,-s -o ../jniLibs/arm64-v8a/libciroot.so ciroot.c
