# ColorIsland 1.0

Đảo thông báo cho ColorOS 15 (Android 15), cần root (KernelSU) và LSPosed/Vector. Bản fork của Smart Island, giấy phép GNU GPL v3
(xem `NOTICE.md` và `LICENSE`).

## Build

    sh app/src/main/native/build.sh        # chỉ khi sửa ciroot.c, cần clang và lld
    export SIGNING_STORE_FILE=... SIGNING_STORE_PASSWORD=... SIGNING_KEY_ALIAS=... SIGNING_KEY_PASSWORD=...
    bash gradlew :app:assembleRelease

## Các phần chính

- `ui/app`: màn hình thiết lập và 3 thẻ cài đặt
- `util/RootShell.kt`, `RootLauncher.kt`, `RootProbe.kt`, `native/ciroot.c`: tìm quyền root
- `util/IslandGrants.kt`: cấp và kiểm tra quyền
- `xposed/`: phần chạy trong System UI và system_server
- `ui/UnlockLayer.kt`: hiệu ứng khuôn mặt và vân tay
